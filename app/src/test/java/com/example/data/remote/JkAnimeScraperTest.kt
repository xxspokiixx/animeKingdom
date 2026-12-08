package com.example.data.remote

import com.example.model.AnimeFilterOption
import com.example.model.AnimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JkAnimeScraperTest {

    private val homeHtml = """
        <html><body>
        <div class="hero__items set-bg" data-setbg="https://cdn.jkdesa.com/hero.jpg">
          <div class="hero__text"><h2>Hero Anime</h2></div>
          <div class="slider-btns">
            <a class="slider-show" href="https://jkanime.net/hero-anime/">Detalles</a>
            <a class="slider-show" href="https://jkanime.net/hero-anime/12">Ver ahora</a>
          </div>
        </div>
        <div class="mb-4 d-flex align-items-stretch mb-3 dir1"><div class="card ml-2 mr-2">
          <a href="https://jkanime.net/test-anime/7/">
            <div class="d-thumb"><img class="card-img-top" src="https://cdn.jkdesa.com/thumb.jpg" data-animepic="https://cdn.jkdesa.com/poster.jpg" alt="Test Anime - 7">
              <div class="badges badges-top"><span class="badge badge-primary">Ep 7</span></div>
            </div>
            <div class="card-body d-flex flex-column"><h5 class="strlimit card-title">Test Anime</h5></div>
          </a>
        </div></div>
        <div class="mb-4 d-flex align-items-stretch mb-3 dir1"><div class="card ml-2 mr-2">
          <a href="https://jkanime.net/test-anime/6/">
            <div class="d-thumb"><img class="card-img-top" src="https://cdn.jkdesa.com/thumb6.jpg">
              <div class="badges badges-top"><span class="badge badge-primary">Ep 6</span></div>
            </div>
            <div class="card-body d-flex flex-column"><h5 class="strlimit card-title">Test Anime</h5></div>
          </a>
        </div></div>
        </body></html>
    """.trimIndent()

    @Test
    fun homeCatalogParsesCurrentCardsAndHeroWithoutDuplicates() {
        val items = parseJkHomeCatalog(homeHtml)

        assertEquals(2, items.size)
        assertEquals("test-anime", items[0].id)
        assertEquals("Test Anime", items[0].title)
        assertEquals("https://cdn.jkdesa.com/poster.jpg", items[0].coverUrl)
        assertEquals(AnimeSource.JKANIME.name, items[0].source)
        assertEquals(7, items[0].latestEpisode)
        assertEquals("New Ep 7", items[0].typeLabel)
        assertEquals("hero-anime", items[1].id)
        assertEquals("Hero Anime", items[1].title)
        assertEquals(12, items[1].latestEpisode)
        assertTrue(items.none { it.id == "test-anime" && it.latestEpisode == 6 })
    }

    @Test
    fun homeCatalogStillParsesLegacyAnimeItemCards() {
        val html = """
            <div class="anime__item">
              <a href="https://jkanime.net/legacy-anime/">
                <div class="anime__item__pic set-bg" data-setbg="https://cdn.jkdesa.com/legacy.jpg"></div>
              </a>
              <div class="anime__item__text"><ul><li>Concluido</li><li class="anime">Serie</li></ul>
                <h5><a href="https://jkanime.net/legacy-anime/">Legacy Anime</a></h5>
              </div>
            </div>
        """.trimIndent()

        val item = parseJkHomeCatalog(html).single()

        assertEquals("legacy-anime", item.id)
        assertEquals("Legacy Anime", item.title)
        assertEquals("https://cdn.jkdesa.com/legacy.jpg", item.coverUrl)
        assertEquals(AnimeSource.JKANIME.name, item.source)
        assertEquals(0, item.latestEpisode)
        assertEquals("JKAnime", item.typeLabel)
    }

    @Test
    fun searchResultsKeepSlugCoverAndTypeLabel() {
        val html = """
            <div class="col-lg-2"><div class="anime__item">
              <a href="https://jkanime.net/naruto/"><div class="g-0 anime__item__pic set-bg" data-setbg="https://cdn.jkdesa.com/naruto.jpg"></div></a>
              <div class="anime__item__text"><ul><li>Concluido</li><li class="anime">Serie</li></ul>
                <h5><a href="https://jkanime.net/naruto/">Naruto</a></h5>
              </div>
            </div></div>
        """.trimIndent()

        val item = parseJkSearchHtml(html).single()

        assertEquals("naruto", item.id)
        assertEquals("Naruto", item.title)
        assertEquals("https://cdn.jkdesa.com/naruto.jpg", item.coverUrl)
        assertEquals(AnimeSource.JKANIME.name, item.source)
        assertEquals("Serie", item.typeLabel)
    }

    @Test
    fun directoryJsonPayloadFeedsEmptySearchResults() {
        val html = """
            <script>
            var animes = {"current_page":1,"data":[{"id":5156,"title":"Fool Night","image":"https:\/\/cdn.jkdesa.com\/fool-night.jpg","slug":"fool-night","url":"https:\/\/jkanime.net\/fool-night\/","tipo":"ONA","estado":"Concluido"}]};
            var mode = leer_cookie('dir_mode') ? leer_cookie('dir_mode') : 1;
            </script>
        """.trimIndent()

        val item = parseJkDirectoryHtml(html).single()

        assertEquals("fool-night", item.id)
        assertEquals("Fool Night", item.title)
        assertEquals("https://cdn.jkdesa.com/fool-night.jpg", item.coverUrl)
        assertEquals(AnimeSource.JKANIME.name, item.source)
        assertEquals("ONA", item.typeLabel)
        assertTrue(parseJkDirectoryHtml("<html></html>").isEmpty())
    }

    private val filtersHtml = """
        <html><body><form action="https://jkanime.net/directorio" method="get">
          <select name="filtro">
            <option value="">Por fecha</option><option value="nombre">Por nombre</option>
            <option value="popularidad">Por popularidad</option>
          </select>
          <select name="genero">
            <option value="">Sin genero</option><option value="accion">Accion</option>
            <option value="hentai">Hentai</option><option value="yaoi">Yaoi</option>
          </select>
          <select name="categoria">
            <option value="">Sin categoria</option><option value="donghua">Donghua</option>
            <option value="latino">Latino</option>
          </select>
          <select name="tipo">
            <option value="">Sin tipo</option><option value="animes">Animes</option>
            <option value="ovas">Ovas</option><option value="peliculas">Peliculas</option>
          </select>
          <select name="estado">
            <option value="">Ninguno</option><option value="emision">En emision</option>
            <option value="finalizados">Finalizado</option><option value="estrenos">Por Estrenar</option>
          </select>
        </form></body></html>
    """.trimIndent()

    @Test
    fun filterOptionsMapOnlySupportedSiteValuesToCanonicalTokens() {
        val filters = parseJkFilterOptions(filtersHtml)

        assertEquals(
            listOf(
                AnimeFilterOption("anime", "Animes"),
                AnimeFilterOption("donghua", "Donghuas"),
                AnimeFilterOption("ova", "OVAs"),
                AnimeFilterOption("hentai", "Hentai"),
            ),
            filters.categories,
        )
        assertEquals(
            listOf(
                AnimeFilterOption("ongoing", "En emisión"),
                AnimeFilterOption("completed", "Finalizado"),
                AnimeFilterOption("upcoming", "Por estrenar"),
            ),
            filters.statuses,
        )
        assertEquals(
            listOf(AnimeFilterOption("recent", "Reciente"), AnimeFilterOption("popular", "Popular")),
            filters.sorts,
        )
        assertEquals(
            listOf(
                AnimeFilterOption("accion", "Accion"),
                AnimeFilterOption("hentai", "Hentai"),
                AnimeFilterOption("yaoi", "Yaoi"),
            ),
            filters.genres,
        )
    }

    @Test
    fun filterOptionsSkipUnsupportedGroupsAndValues() {
        val html = """
            <select name="categoria"><option value="latino">Latino</option></select>
            <select name="tipo"><option value="peliculas">Peliculas</option></select>
        """.trimIndent()

        val filters = parseJkFilterOptions(html)

        assertTrue(filters.categories.isEmpty())
        assertTrue(filters.genres.isEmpty())
        assertTrue(filters.statuses.isEmpty())
        assertTrue(filters.sorts.isEmpty())
        assertTrue(parseJkFilterOptions("<html></html>").categories.isEmpty())
    }

    @Test
    fun catalogUrlUsesRealDirectoryParamsAndServerSidePage() {
        assertEquals(
            "https://jkanime.net/directorio?p=1",
            buildJkCatalogUrl(1, null, null, null, null),
        )
        assertEquals(
            "https://jkanime.net/directorio?p=3&tipo=ovas&genero=accion&estado=emision&filtro=popularidad",
            buildJkCatalogUrl(3, "ova", "accion", "ongoing", "popular"),
        )
        assertEquals(
            "https://jkanime.net/directorio?p=2&tipo=animes",
            buildJkCatalogUrl(2, "anime", null, null, "recent"),
        )
    }

    @Test
    fun catalogUrlMapsHentaiCategoryToGenreAndIgnoresUnknownTokens() {
        assertEquals(
            "https://jkanime.net/directorio?p=2&genero=hentai&estado=estrenos",
            buildJkCatalogUrl(2, "hentai", "accion", "upcoming", "recent"),
        )
        assertEquals(
            "https://jkanime.net/directorio?p=1",
            buildJkCatalogUrl(0, "movie", null, "airing", "newest"),
        )
    }

    @Test
    fun paginatedDirectoryPayloadKeepsPageTwoCards() {
        val html = """
            <script>
            var animes = {"current_page":2,"data":[
              {"title":"Biao Ren","image":"\/assets\/images\/animes\/image\/biao-ren.jpg","slug":"biao-ren","tipo":"Donghua","status":"finished"},
              {"title":"Solo Leveling","image":"https:\/\/cdn.jkdesa.com\/solo.jpg","slug":"solo-leveling","tipo":"Serie","status":"currently"}
            ],"next_page_url":"https:\/\/jkanime.net\/directorio?p=3"};
            var mode = 1;
            </script>
        """.trimIndent()

        val items = parseJkDirectoryHtml(html)

        assertEquals(2, items.size)
        assertEquals("biao-ren", items[0].id)
        assertEquals("Biao Ren", items[0].title)
        assertEquals("https://jkanime.net/assets/images/animes/image/biao-ren.jpg", items[0].coverUrl)
        assertEquals("Donghua", items[0].typeLabel)
        assertEquals("solo-leveling", items[1].id)
        assertEquals("https://cdn.jkdesa.com/solo.jpg", items[1].coverUrl)
    }
}
