package com.example.ui.player

import com.example.model.AnimeDetail
import com.example.model.EpisodeSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextEpisodeSupportTest {

    private fun detail(vararg numbers: Int): AnimeDetail = AnimeDetail(
        id = "show",
        title = "Show",
        coverUrl = "",
        synopsis = "",
        status = "Ongoing",
        genres = emptyList(),
        source = "ANIMEFLV",
        adultRated = false,
        episodes = numbers.map { number ->
            EpisodeSummary(
                episodeNumber = number,
                episodeSlug = "show-$number",
                animeId = "show",
            )
        },
    )

    @Test
    fun findsImmediateNextEpisodeAscendingOrDescending() {
        assertEquals(3, NextEpisodeSupport.nextEpisodeNumber(detail(1, 2, 3, 4), 2))
        assertEquals(3, NextEpisodeSupport.nextEpisodeNumber(detail(4, 3, 2, 1), 2))
    }

    @Test
    fun handlesEpisodeGapsAndLastEpisode() {
        assertEquals(3, NextEpisodeSupport.nextEpisodeNumber(detail(1, 3, 7), 1))
        assertNull(NextEpisodeSupport.nextEpisodeNumber(detail(4, 3, 2, 1), 4))
    }

    @Test
    fun returnsNullWithoutDetail() {
        assertNull(NextEpisodeSupport.nextEpisodeNumber(null, 1))
        assertNull(NextEpisodeSupport.nextEpisodeNumber(detail(), 1))
    }
}
