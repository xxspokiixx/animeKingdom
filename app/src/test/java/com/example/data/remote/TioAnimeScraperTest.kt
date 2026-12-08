package com.example.data.remote

import com.example.model.AnimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TioAnimeScraperTest {

    private val catalogHtml = """
        <ul class="animes list-unstyled row">
          <li class="col-6 col-sm-4 col-md-3 col-xl-2"><article class="anime">
            <a href="/anime/demons-crest">
              <div class="thumb"><figure class="fa-play-circle"><img src="/uploads/portadas/4552.jpg" alt="img"></figure></div>
              <h3 class="title">Demons' Crest</h3>
            </a>
          </article></li>
          <li class="col-6 col-sm-4 col-md-3 col-xl-2"><article class="anime">
            <a href="https://tioanime.com/anime/cyberpunk-edgerunners-2">
              <div class="thumb"><figure><img src="//cdn.tioanime.com/4551.jpg"></figure></div>
              <h3 class="title">Cyberpunk: Edgerunners 2</h3>
            </a>
          </article></li>
          <li><article class="anime"><a href="/anime/no-title"></a></article></li>
        </ul>
    """.trimIndent()

    private val filtersHtml = """
        <form action="/directorio" method="GET">
          <select id="type" name="type[]" multiple>
            <option value="0">TV</option>
            <option value="2">OVA</option>
          </select>
          <select id="genero" name="genero[]" multiple>
            <option value="accion">Acci&oacute;n</option>
            <option value="ecchi">Ecchi</option>
            <option value="">&nbsp;</option>
          </select>
          <select id="status" name="status">
            <option value="3">Pr&oacute;ximamente</option>
            <option value="2">Finalizado</option>
            <option value="1">En emisi&oacute;n</option>
            <option value="9">Desconocido</option>
          </select>
          <select id="sort" name="sort">
            <option value="recent">Mas Reciente</option>
            <option value="-recent">Menos Reciente</option>
            <option value="popular">Popular</option>
          </select>
        </form>
    """.trimIndent()

    @Test
    fun catalogPageParsesCardsWithoutInventingEpisodeData() {
        val items = parseTioCatalogHtml(catalogHtml)

        assertEquals(2, items.size)
        assertEquals("demons-crest", items[0].id)
        assertEquals("Demons' Crest", items[0].title)
        assertEquals("https://tioanime.com/uploads/portadas/4552.jpg", items[0].coverUrl)
        assertEquals(AnimeSource.TIOANIME.name, items[0].source)
        assertEquals(0, items[0].latestEpisode)
        assertEquals("Anime", items[0].typeLabel)
        assertTrue(items.none { it.adultRated })
        assertEquals("cyberpunk-edgerunners-2", items[1].id)
        assertEquals("https://cdn.tioanime.com/4551.jpg", items[1].coverUrl)
    }

    @Test
    fun catalogLabelsFollowAppliedCategoryAndGenre() {
        val items = parseTioCatalogHtml(catalogHtml, category = "ova", genre = "ecchi")

        assertEquals("OVA", items[0].typeLabel)
        assertTrue(items.all { it.adultRated })
        assertEquals("Anime", parseTioCatalogHtml(catalogHtml, category = "donghua")[0].typeLabel)
        assertTrue(parseTioCatalogHtml(catalogHtml, category = "anime").none { it.adultRated })
    }

    @Test
    fun catalogParserIgnoresEpisodeCardsAndEmptyMarkup() {
        val html = """<ul class="episodes"><li><article class="episode"><a href="/ver/x-1"><h3>X 1</h3></a></article></li></ul>"""

        assertTrue(parseTioCatalogHtml(html).isEmpty())
        assertTrue(parseTioCatalogHtml("").isEmpty())
    }

    @Test
    fun filterParserMapsRealSelectsToCanonicalTokens() {
        val filters = parseTioFiltersHtml(filtersHtml)

        assertEquals(listOf("anime", "ova"), filters.categories.map { it.value })
        assertEquals("OVA", filters.categories[1].label)
        assertEquals(listOf("accion", "ecchi"), filters.genres.map { it.value })
        assertEquals("Acción", filters.genres[0].label)
        assertEquals(listOf("ongoing", "completed", "upcoming"), filters.statuses.map { it.value })
        assertEquals("En emisión", filters.statuses[0].label)
        assertEquals("Finalizado", filters.statuses[1].label)
        assertEquals("Próximamente", filters.statuses[2].label)
        assertEquals(listOf("recent"), filters.sorts.map { it.value })
        assertEquals("Mas Reciente", filters.sorts[0].label)
    }

    @Test
    fun filterParserReturnsEmptyGroupsWithoutRealSelects() {
        val filters = parseTioFiltersHtml("<html><body></body></html>")

        assertTrue(filters.categories.isEmpty())
        assertTrue(filters.genres.isEmpty())
        assertTrue(filters.statuses.isEmpty())
        assertTrue(filters.sorts.isEmpty())
    }

    @Test
    fun catalogQueryUsesRealParamsAndIgnoresUnsupportedFilters() {
        assertEquals(
            "p=1",
            buildTioCatalogQuery(1, category = "anime", status = null, sort = null, genre = null),
        )
        assertEquals(
            "genero%5B%5D=accion&status=1&sort=recent&p=3",
            buildTioCatalogQuery(3, category = null, genre = "accion", status = "ongoing", sort = "recent"),
        )
        assertEquals(
            "type%5B%5D=2&status=2&p=2",
            buildTioCatalogQuery(2, category = "ova", genre = null, status = "completed", sort = "popular"),
        )
        assertEquals(
            "status=3&p=1",
            buildTioCatalogQuery(0, category = "donghua", status = "upcoming", sort = null, genre = null),
        )
        assertEquals(
            "p=1",
            buildTioCatalogQuery(-5, category = "hentai", genre = null, status = "bogus", sort = "bogus"),
        )
    }
}
