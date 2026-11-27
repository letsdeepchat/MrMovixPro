package com.mrmovix.pro.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrmovix.pro.data.repo.PinResult
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.components.PinDialog

private enum class Pending { NONE, CREATE_PIN_FOR_KIDS, EXIT_KIDS, ADULT_CONFIRM, ADULT_PIN, CREATE_PIN_FOR_ADULT, CHANGE_PIN_OLD, CHANGE_PIN_NEW, AGE_PIN, CREATE_PIN }

@Composable
fun ProfileScreen(vm: MainViewModel, nav: Nav) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCount.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf(Pending.NONE) }
    var oldPin by remember { mutableStateOf("") }
    var pendingAge by remember { mutableStateOf(12) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopAppBar(title = { Text("Profile & settings") })
        Card(Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Viewing mode: ${mode.label}", fontWeight = FontWeight.Bold)
                Text("$hidden title(s) currently hidden", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    icon = { Icon(Icons.Default.ChildCare, null) },
                    title = "Kids mode",
                    subtitle = if (mode.kidsMode) "Locked. PIN needed to exit." else "Shows only titles rated for age ${mode.kidsMaxAge} and under. Unrated titles are hidden.",
                    checked = mode.kidsMode,
                    onChange = { on ->
                        pending = if (on) { if (hasPin) { scope.launch { vm.enableKids() }; Pending.NONE } else Pending.CREATE_PIN_FOR_KIDS } else Pending.EXIT_KIDS
                    },
                )
                ToggleRow(
                    icon = { Icon(Icons.Default.Warning, null) },
                    title = "Adult content (18+)",
                    subtitle = if (mode.kidsMode) "Unavailable in Kids mode." else "Shows titles rated 18+ (NC-17, X, A, R18, TV-MA 18...). Needs PIN.",
                    checked = mode.adultEnabled,
                    enabled = !mode.kidsMode,
                    onChange = { on -> if (on) pending = Pending.ADULT_CONFIRM else vm.disableAdult() },
                )
                ToggleRow(
                    icon = { Icon(Icons.Default.VisibilityOff, null) },
                    title = "Hide unrated titles",
                    subtitle = if (mode.kidsMode) "Always on in Kids mode." else "Also hide titles with no rating outside Kids mode.",
                    checked = mode.hideUnrated || mode.kidsMode,
                    enabled = !mode.kidsMode,
                    onChange = vm::setHideUnrated,
                )
                if (!mode.kidsMode) {
                    Text("Kids mode age limit", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Under 7 (G / TV-Y)", 7 to "7+", 12 to "12+", 13 to "13+").forEach { (age, label) ->
                            FilterChip(selected = mode.kidsMaxAge == age, onClick = {
                                if (mode.kidsMaxAge != age) { pendingAge = age; if (hasPin) pending = Pending.AGE_PIN else scope.launch { vm.setKidsMaxAge(age, null) } }
                            }, label = { Text(label) })
                        }
                    }
                }
            }
        }
        if (mode.kidsMode) {
            ListItem(
                headlineContent = { Text("Parental PIN") },
                supportingContent = { Text("Exit Kids mode to change the PIN") },
                leadingContent = { Icon(Icons.Default.Password, null) },
            )
        } else {
            ListItem(
                headlineContent = { Text(if (hasPin) "Change parental PIN" else "Create parental PIN") },
                leadingContent = { Icon(Icons.Default.Password, null) },
                modifier = Modifier.clickable { pending = if (hasPin) Pending.CHANGE_PIN_OLD else Pending.CREATE_PIN },
            )
        }
        NavRow("Favorites", { Icon(Icons.Default.Favorite, null) }) { nav.route("favorites") }
        NavRow("Watch history", { Icon(Icons.Default.History, null) }) { nav.route("history") }
        if (mode.kidsMode) {
            ListItem(
                headlineContent = { Text("Content sources") },
                supportingContent = { Text("Locked in Kids mode") },
                leadingContent = { Icon(Icons.Default.Lock, null) },
            )
        } else {
            NavRow("Content sources & TMDB", { Icon(Icons.Default.Source, null) }) { nav.route("sources") }
        }
        Text(
            "MrMovixPro shows no ads and collects no analytics. Content comes only from the sources you add.",
            Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall,
        )
    }

    // ---- dialogs ----
    when (pending) {
        Pending.CREATE_PIN_FOR_KIDS, Pending.CREATE_PIN_FOR_ADULT, Pending.CREATE_PIN -> {
            val next = pending
            PinDialog(
                title = "Create parental PIN",
                message = "This PIN is needed to leave Kids mode, enable adult content and change parental settings.",
                create = true, onDismiss = { if (pending == next) pending = Pending.NONE },
                onSubmit = { pin ->
                    val r = vm.createPin(pin)
                    if (r == PinResult.Ok) {
                        when (next) {
                            Pending.CREATE_PIN_FOR_KIDS -> vm.enableKids()
                            Pending.CREATE_PIN_FOR_ADULT -> vm.enableAdult(pin)
                            else -> Unit
                        }
                    }
                    r.message
                },
            )
        }
        Pending.EXIT_KIDS -> PinDialog("Exit Kids mode", "Enter the parental PIN.", onDismiss = { pending = Pending.NONE }) { vm.disableKids(it).message }
        Pending.ADULT_CONFIRM -> {
            var confirmed by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { pending = Pending.NONE },
                title = { Text("Enable adult content?") },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(confirmed, { confirmed = it })
                        Text("I confirm I am 18 or older and want 18+ titles from my sources to be shown.")
                    }
                },
                confirmButton = { TextButton(enabled = confirmed, onClick = { pending = if (hasPin) Pending.ADULT_PIN else Pending.CREATE_PIN_FOR_ADULT }) { Text("Continue") } },
                dismissButton = { TextButton(onClick = { pending = Pending.NONE }) { Text("Cancel") } },
            )
        }
        Pending.ADULT_PIN -> PinDialog("Enable adult content", "Enter the parental PIN.", onDismiss = { pending = Pending.NONE }) { vm.enableAdult(it).message }
        Pending.CHANGE_PIN_OLD -> PinDialog("Change PIN", "Enter your current PIN.", onDismiss = { if (pending == Pending.CHANGE_PIN_OLD) pending = Pending.NONE }) { pin ->
            val r = vm.verifyPin(pin)
            if (r == PinResult.Ok) { oldPin = pin; pending = Pending.CHANGE_PIN_NEW }
            r.message
        }
        Pending.CHANGE_PIN_NEW -> PinDialog("New PIN", create = true, onDismiss = { pending = Pending.NONE; oldPin = "" }) { vm.changePin(oldPin, it).message }
        Pending.AGE_PIN -> PinDialog("Change age limit", "Enter the parental PIN.", onDismiss = { pending = Pending.NONE }) { vm.setKidsMaxAge(pendingAge, it).message }
        Pending.NONE -> Unit
    }
}

@Composable
private fun ToggleRow(icon: @Composable () -> Unit, title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun NavRow(title: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) }, leadingContent = icon,
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
