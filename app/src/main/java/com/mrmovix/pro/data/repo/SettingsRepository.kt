package com.mrmovix.pro.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mrmovix.pro.data.model.SourceConfig
import com.mrmovix.pro.data.model.SourceType
import com.mrmovix.pro.data.model.ViewingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.settingsStore by preferencesDataStore("settings")

sealed interface PinResult {
    data object Ok : PinResult
    data object NotSet : PinResult
    data class Wrong(val attemptsLeft: Int) : PinResult
    data class LockedOut(val seconds: Long) : PinResult
    data class Invalid(val reason: String) : PinResult

    val message: String?
        get() = when (this) {
            Ok -> null
            NotSet -> "Create a PIN first."
            is Wrong -> "Wrong PIN. $attemptsLeft attempt(s) left before a lockout."
            is LockedOut -> "Too many wrong attempts. Try again in $seconds s."
            is Invalid -> reason
        }
}

/**
 * Viewing-mode state and the parental PIN. Every state change that loosens restrictions
 * (leaving Kids mode, enabling adult content, raising the kids age limit, editing sources
 * while in Kids mode) goes through [verifyPin].
 */
class SettingsRepository(private val context: Context, private val json: Json) {
    private val store = context.settingsStore

    private object K {
        val KIDS = booleanPreferencesKey("kids_mode")
        val KIDS_MAX_AGE = intPreferencesKey("kids_max_age")
        val ADULT = booleanPreferencesKey("adult_enabled")
        val HIDE_UNRATED = booleanPreferencesKey("hide_unrated")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val FAILED = intPreferencesKey("pin_failed")
        val LOCK_UNTIL = longPreferencesKey("pin_lock_until")
        val SOURCES = stringPreferencesKey("sources")
        val TMDB = stringPreferencesKey("tmdb_key")
    }

    val mode: Flow<ViewingMode> = store.data.map { p ->
        val kids = p[K.KIDS] ?: false
        ViewingMode(
            kidsMode = kids,
            kidsMaxAge = p[K.KIDS_MAX_AGE] ?: 12,
            // Adult content can never be active while Kids mode is on.
            adultEnabled = !kids && (p[K.ADULT] ?: false),
            hideUnrated = p[K.HIDE_UNRATED] ?: false,
        )
    }

    val hasPin: Flow<Boolean> = store.data.map { !it[K.PIN_HASH].isNullOrEmpty() }

    val sources: Flow<List<SourceConfig>> = store.data.map { p ->
        p[K.SOURCES]?.let { runCatching { json.decodeFromString(ListSerializer(SourceConfig.serializer()), it) }.getOrNull() }
            ?: listOf(DEFAULT_SAMPLE)
    }

    val tmdbKey: Flow<String> = store.data.map { it[K.TMDB] ?: "" }

    // ---- PIN ----

    suspend fun createPin(pin: String): PinResult {
        validate(pin)?.let { return it }
        if (hasPin.first()) return PinResult.Invalid("A PIN already exists. Use Change PIN.")
        writePin(pin)
        return PinResult.Ok
    }

    suspend fun changePin(oldPin: String, newPin: String): PinResult {
        val check = verifyPin(oldPin)
        if (check != PinResult.Ok) return check
        validate(newPin)?.let { return it }
        writePin(newPin)
        return PinResult.Ok
    }

    suspend fun verifyPin(pin: String): PinResult {
        val p = store.data.first()
        val hash = p[K.PIN_HASH]
        val salt = p[K.PIN_SALT]
        if (hash.isNullOrEmpty() || salt.isNullOrEmpty()) return PinResult.NotSet
        val now = System.currentTimeMillis()
        val lockUntil = p[K.LOCK_UNTIL] ?: 0L
        if (lockUntil > now) return PinResult.LockedOut((lockUntil - now + 999) / 1000)
        return if (MessageDigest.isEqual(hash(salt, pin).toByteArray(), hash.toByteArray())) {
            store.edit { it[K.FAILED] = 0; it[K.LOCK_UNTIL] = 0L }
            PinResult.Ok
        } else {
            val failed = (p[K.FAILED] ?: 0) + 1
            if (failed >= MAX_ATTEMPTS) {
                store.edit { it[K.FAILED] = 0; it[K.LOCK_UNTIL] = now + LOCKOUT_MS }
                PinResult.LockedOut(LOCKOUT_MS / 1000)
            } else {
                store.edit { it[K.FAILED] = failed }
                PinResult.Wrong(MAX_ATTEMPTS - failed)
            }
        }
    }

    private suspend fun writePin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        store.edit {
            it[K.PIN_SALT] = salt
            it[K.PIN_HASH] = hash(salt, pin)
            it[K.FAILED] = 0
            it[K.LOCK_UNTIL] = 0L
        }
    }

    private fun validate(pin: String): PinResult? =
        if (pin.length !in 4..8 || !pin.all { it.isDigit() }) PinResult.Invalid("PIN must be 4 to 8 digits.") else null

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    // ---- Modes ----

    /** Turning Kids mode ON never needs the PIN, but a PIN must exist so it can't be turned off freely. */
    suspend fun enableKidsMode(): PinResult {
        if (!hasPin.first()) return PinResult.NotSet
        store.edit { it[K.KIDS] = true; it[K.ADULT] = false }
        return PinResult.Ok
    }

    suspend fun disableKidsMode(pin: String): PinResult {
        val r = verifyPin(pin)
        if (r == PinResult.Ok) store.edit { it[K.KIDS] = false }
        return r
    }

    suspend fun enableAdult(pin: String): PinResult {
        if (mode.first().kidsMode) return PinResult.Invalid("Exit Kids mode first.")
        val r = verifyPin(pin)
        if (r == PinResult.Ok) store.edit { it[K.ADULT] = true }
        return r
    }

    suspend fun disableAdult() { store.edit { it[K.ADULT] = false } }

    suspend fun setKidsMaxAge(age: Int, pin: String?): PinResult {
        val current = mode.first()
        if (current.kidsMode) return PinResult.Invalid("Exit Kids mode to change the age limit.")
        if (hasPin.first()) {
            val r = verifyPin(pin ?: "")
            if (r != PinResult.Ok) return r
        }
        store.edit { it[K.KIDS_MAX_AGE] = age.coerceIn(0, 17) }
        return PinResult.Ok
    }

    suspend fun setHideUnrated(hide: Boolean) { store.edit { it[K.HIDE_UNRATED] = hide } }

    suspend fun saveSources(list: List<SourceConfig>) {
        store.edit { it[K.SOURCES] = json.encodeToString(ListSerializer(SourceConfig.serializer()), list) }
    }

    suspend fun setTmdbKey(key: String) { store.edit { it[K.TMDB] = key.trim() } }

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_MS = 60_000L
        val DEFAULT_SAMPLE = SourceConfig(id = "sample", type = SourceType.SAMPLE, name = "Open Movies (sample)")
    }
}
