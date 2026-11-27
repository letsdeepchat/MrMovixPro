package com.mrmovix.pro

import com.mrmovix.pro.data.model.CatalogFile
import com.mrmovix.pro.data.model.ViewingMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SampleCatalogTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

    private fun load(): CatalogFile {
        val f = listOf("src/main/assets/sample_catalog.json", "app/src/main/assets/sample_catalog.json").map(::File).first { it.exists() }
        return json.decodeFromString(CatalogFile.serializer(), f.readText())
    }

    @Test fun sampleCatalogFiltersPerMode() {
        val items = load().items
        assertEquals(9, items.size)
        assertTrue(items.all { it.streams.isNotEmpty() })
        val kids = items.filter(ViewingMode(kidsMode = true, kidsMaxAge = 12)::allows).map { it.id }
        val std = items.filter(ViewingMode()::allows).map { it.id }
        val adult = items.filter(ViewingMode(adultEnabled = true)::allows).map { it.id }
        // Kids: G/PG only, no PG-13, no 18, no unrated
        assertEquals(listOf("big-buck-bunny", "elephants-dream", "plan-9", "short-android-10s", "short-android-25s"), kids)
        // Standard: everything except the 18-rated title
        assertEquals(8, std.size)
        assertTrue("night-of-the-living-dead" !in std)
        // Adult on: everything
        assertEquals(9, adult.size)
    }
}
