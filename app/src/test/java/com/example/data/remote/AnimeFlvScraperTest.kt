package com.example.data.remote

import com.example.model.AnimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeFlvScraperTest {

    private val catalogPage = """
        <html><body>
        <div class="List-Episodes listCats">
          <div class="ht_grid_1_4 237 post type-post status-publish hentry category-anime genre-accion">
            <a class="thumbnail-link" href="https://animeflv.or.at/anime/chii-fuyo/">
              <div class="thumbnail-wrap"><img class="anime-image" src="https://animeflv.or.at/wp-content/uploads/2026/11/4500.jpg" alt="Chii Fuyo"></div>
              <h2 class="entry-title">Chii Fuyo</h2>
            </a>
          </div>
          <div class="ht_grid_1_4 post type-post status-publish hentry category-anime genre-ecchi genre-romance">
            <a class="thumbnail-link" href="https://animeflv.or.at/anime/adult-title/">
              <img class="anime-image" src="/wp-content/uploads/2026/11/adult.jpg" alt="Adult Title">
              <h2 class="entry-title">Adult Title</h2>
            </a>
          </div>
          <div class="ht_grid_1_4 post type-post status-publish hentry category-anime">
            <a class="thumbnail-link" href="https://animeflv.or.at/anime/chii-fuyo/">
              <img src="https://animeflv.or.at/wp-content/uploads/2026/11/duplicate.jpg" alt="Duplicate">
              <h2 class="entry-title">Duplicate</h2>
            </a>
          </div>
          <div class="ht_grid_1_5 post type-post status-publish">
            <a class="thumbnail-link" href="https://animeflv.or.at/2026/12/08/episodio-10/">
              <h2 class="entry-title">Not A Catalog Card</h2>
            </a>
          </div>
        </div>
        </body></html>
    """.trimIndent()

    @Test
    fun catalogPageParsesCardsWithIdTitleCoverAndAdultFlag() {
        val items = parseAnimeFlvCatalogHtml(catalogPage)

        assertEquals(2, items.size)
        assertEquals("chii-fuyo", items[0].id)
        assertEquals("Chii Fuyo", items[0].title)
        assertEquals("https://animeflv.or.at/wp-content/uploads/2026/11/4500.jpg", items[0].coverUrl)
        assertEquals(AnimeSource.ANIMEFLV.name, items[0].source)
        assertEquals(0, items[0].latestEpisode)
        assertEquals("Anime", items[0].typeLabel)
        assertFalse(items[0].adultRated)
        assertEquals("adult-title", items[1].id)
        assertEquals("https://animeflv.or.at/wp-content/uploads/2026/11/adult.jpg", items[1].coverUrl)
        assertTrue(items[1].adultRated)
        assertTrue(items.none { it.id.contains("2026") })
        assertTrue(parseAnimeFlvCatalogHtml(catalogPage, genre = "ecchi").all { it.adultRated })
    }

    @Test
    fun catalogUrlsUseRealAnimeAndGenrePagination() {
        assertEquals("https://animeflv.or.at/anime/", buildAnimeFlvCatalogUrl(page = 1))
        assertEquals("https://animeflv.or.at/anime/page/2/", buildAnimeFlvCatalogUrl(page = 2))
        assertEquals("https://animeflv.or.at/anime/page/3/", buildAnimeFlvCatalogUrl(page = 3, category = "anime"))
        assertEquals(
            "https://animeflv.or.at/genre/accion/",
            buildAnimeFlvCatalogUrl(page = 1, genre = "accion", category = "anime"),
        )
        assertEquals(
            "https://animeflv.or.at/genre/accion/page/2/",
            buildAnimeFlvCatalogUrl(page = 2, genre = "accion"),
        )
    }

    @Test
    fun unsupportedCategoryStatusAndSortFallBackToAnimeArchive() {
        val url = buildAnimeFlvCatalogUrl(
            page = 1,
            category = "donghua",
            status = "ongoing",
            sort = "popular",
        )
        assertEquals("https://animeflv.or.at/anime/", url)
    }

    @Test
    fun filterOptionsMapRealGenreTaxonomyAndUnsupportedGroups() {
        val json = """[
            {"count":599,"name":"Acción","slug":"accion"},
            {"count":37,"name":"Ecchi","slug":"ecchi"},
            {"count":0,"name":"Empty Genre","slug":"empty"},
            {"count":423,"name":"Comedia","slug":"comedia"}
        ]"""

        val filters = parseAnimeFlvFilters(json)

        assertEquals(listOf("anime"), filters.categories.map { it.value })
        assertEquals("Anime", filters.categories.single().label)
        assertEquals(listOf("accion", "comedia", "ecchi"), filters.genres.map { it.value })
        assertEquals(listOf("Acción", "Comedia", "Ecchi"), filters.genres.map { it.label })
        assertTrue(filters.statuses.isEmpty())
        assertEquals(listOf("recent"), filters.sorts.map { it.value })
        assertEquals("Más recientes", filters.sorts.single().label)
    }

    @Test
    fun malformedFilterJsonDoesNotThrow() {
        val filters = parseAnimeFlvFilters("not json")

        assertTrue(filters.genres.isEmpty())
        assertEquals(listOf("anime"), filters.categories.map { it.value })
        assertEquals(listOf("recent"), filters.sorts.map { it.value })
    }
}
