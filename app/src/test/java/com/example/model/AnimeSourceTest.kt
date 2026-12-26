package com.example.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeSourceTest {

    @Test
    fun manhwaSourceListIsSharedByPhoneAndTv() {
        assertEquals(
            listOf(
                AnimeSource.MANGADEX,
                AnimeSource.MANHWAWEB,
                AnimeSource.LECTORMANGAS,
                AnimeSource.KYUDENZONE,
                AnimeSource.MANGAKATANA,
            ),
            AnimeSource.manhwaSources,
        )
    }

    @Test
    fun prefixedManhwaIdsResolveToTheirSource() {
        assertEquals(AnimeSource.MANHWAWEB, AnimeSource.fromManhwaId("MANHWAWEB|abc|1"))
        assertEquals(AnimeSource.LECTORMANGAS, AnimeSource.fromManhwaId("LECTORMANGAS|abc|1"))
        assertEquals(AnimeSource.KYUDENZONE, AnimeSource.fromManhwaId("KYUDENZONE|abc|1"))
        assertEquals(AnimeSource.MANGAKATANA, AnimeSource.fromManhwaId("MANGAKATANA|abc.123|c1"))
        assertEquals(AnimeSource.MANGADEX, AnimeSource.fromManhwaId("plain-mangadex-uuid"))
    }

    @Test
    fun everyManhwaSourceRoundTripsThroughFromRaw() {
        AnimeSource.manhwaSources.forEach { source ->
            assertEquals(source, AnimeSource.fromRaw(source.name))
        }
        assertTrue(AnimeSource.manhwaSources.all { it.name.isNotBlank() && it.label.isNotBlank() })
    }
}
