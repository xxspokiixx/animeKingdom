package com.example.ui.player

import com.example.model.AnimeDetail

object NextEpisodeSupport {
    /** Returns the immediate next episode number, independent of the detail's sort order. */
    fun nextEpisodeNumber(detail: AnimeDetail?, currentEpisode: Int): Int? =
        detail?.episodes
            ?.asSequence()
            ?.map { it.episodeNumber }
            ?.filter { it > currentEpisode }
            ?.minOrNull()
}
