package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManhwaImageHeadersTest {

    @Test
    fun manhwaWebImageHostsRequireReferer() {
        assertTrue(needsManhwaWebReferer("img1mw.xyz"))
        assertTrue(needsManhwaWebReferer("img2mw.xyz"))
        assertTrue(needsManhwaWebReferer("IMG2MW.XYZ"))
        assertEquals("https://manhwaweb.com/", MANHWAWEB_REFERER)
    }

    @Test
    fun otherHostsMustNotReceiveTheReferer() {
        assertFalse(needsManhwaWebReferer("media.lector-mangas.lat"))
        assertFalse(needsManhwaWebReferer("manhwa.mx"))
        assertFalse(needsManhwaWebReferer("uploads.mangadex.org"))
        assertFalse(needsManhwaWebReferer(""))
    }

    @Test
    fun browserUserAgentIsNotTheOkHttpDefault() {
        assertTrue(BROWSER_USER_AGENT.startsWith("Mozilla/5.0"))
        assertFalse(BROWSER_USER_AGENT.contains("okhttp", ignoreCase = true))
    }
}
