package com.mrmovix.pro

import com.mrmovix.pro.data.model.CatalogItem
import com.mrmovix.pro.data.model.ContentRating
import com.mrmovix.pro.data.model.MediaType
import com.mrmovix.pro.data.model.ViewingMode
import com.mrmovix.pro.data.source.M3uSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterTest {
    private fun item(rating: String?, adult: Boolean = false) = CatalogItem(id = rating ?: "none", title = "t", rating = rating, adult = adult)

    @Test fun ratingNormalisation() {
        assertEquals(0, ContentRating.minAge("G"))
        assertEquals(0, ContentRating.minAge("tv-y"))
        assertEquals(8, ContentRating.minAge("PG"))
        assertEquals(13, ContentRating.minAge("PG-13"))
        assertEquals(17, ContentRating.minAge("R"))
        assertEquals(17, ContentRating.minAge("TV-MA"))
        assertEquals(18, ContentRating.minAge("NC-17"))
        assertEquals(18, ContentRating.minAge("A"))
        assertEquals(12, ContentRating.minAge("U/A"))
        assertEquals(16, ContentRating.minAge("FSK 16"))
        assertEquals(7, ContentRating.minAge("U/A 7+"))
        assertEquals(15, ContentRating.minAge("MA15+"))
        assertEquals(18, ContentRating.minAge("18"))
        assertNull(ContentRating.minAge("NR"))
        assertNull(ContentRating.minAge("Not Rated"))
        assertNull(ContentRating.minAge(null))
        assertEquals(18, item(null, adult = true).minAge)
    }

    @Test fun kidsModeHidesUnratedAndAboveLimit() {
        val kids = ViewingMode(kidsMode = true, kidsMaxAge = 12)
        assertTrue(kids.allows(item("G")))
        assertTrue(kids.allows(item("PG")))
        assertTrue(kids.allows(item("U/A")))
        assertFalse(kids.allows(item("PG-13")))
        assertFalse(kids.allows(item("R")))
        assertFalse(kids.allows(item(null)))
        assertFalse(kids.allows(item("NR")))
        assertFalse(kids.allows(item("G", adult = true)))
    }

    @Test fun kidsModeOverridesAdultFlag() {
        val m = ViewingMode(kidsMode = true, kidsMaxAge = 7, adultEnabled = true)
        assertFalse(m.allows(item("18")))
        assertFalse(m.allows(item("PG")))
        assertTrue(m.allows(item("TV-Y7")))
    }

    @Test fun standardModeHidesAdultOnly() {
        val std = ViewingMode()
        assertTrue(std.allows(item("R")))
        assertTrue(std.allows(item(null)))
        assertFalse(std.allows(item("NC-17")))
        assertFalse(std.allows(item("18")))
        assertFalse(ViewingMode(hideUnrated = true).allows(item(null)))
    }

    @Test fun adultModeShowsEverything() {
        val adult = ViewingMode(adultEnabled = true)
        assertTrue(adult.allows(item("NC-17")))
        assertTrue(adult.allows(item("X")))
        assertTrue(adult.allows(item(null)))
    }

    @Test fun m3uParsing() {
        val text = """
            #EXTM3U
            #EXTINF:5400 tvg-id="m1" tvg-logo="http://x/p.jpg" group-title="Drama;Classic" rating="PG-13" year="1950",Old Film, The
            http://example.com/a.mp4
            #EXTINF:-1 group-title="News",Channel One
            http://example.com/live.m3u8
            #EXTINF:60 type="short" rating="G",Clip
            http://example.com/c.mp4
        """.trimIndent()
        val items = M3uSource.parse(text)
        assertEquals(3, items.size)
        assertEquals("Old Film, The", items[0].title)
        assertEquals(listOf("Drama", "Classic"), items[0].genres)
        assertEquals(13, items[0].minAge)
        assertEquals(90, items[0].durationMinutes)
        assertEquals(MediaType.LIVE, items[1].type)
        assertNull(items[1].minAge)
        assertEquals(MediaType.SHORT, items[2].type)
    }
}
