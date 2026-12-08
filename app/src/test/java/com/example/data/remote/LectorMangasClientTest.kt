package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CATALOG_JSON = """
{"data":[
 {"id":13909,"slug":"double-leash","titulo":"Double Leash","titulo_alternativo":null,"sinopsis":"A story","portada":"https://api.zerocomics.net/storage/series/portadas/abc.webp","tipo":"Comics","estado":"Finalizado","generos":["Boys Love","Horror"],"capitulos_total":4,"adulto":false,"ultimo_capitulo":{"numero":4}},
 {"id":14000,"slug":"jinx","titulo":"Jinx","titulo_alternativo":"Jinx Alt","sinopsis":"Another","portada":"https://api.zerocomics.net/storage/series/portadas/def.webp","estado":"En curso","generos":["Drama"],"capitulos_total":10,"adulto":true,"ultimo_capitulo":{"numero":10}}
]}
"""

private const val DETAIL_JSON = """
{"data":{
 "id":13909,"slug":"double-leash","titulo":"Double Leash","titulo_alternativo":null,
 "sinopsis":"A story about dogs","portada":"https://api.zerocomics.net/storage/series/portadas/abc.webp",
 "estado":"Finalizado","generos":["Boys Love","Horror"],"adulto":false,
 "capitulos":[
   {"id":690815,"numero":4,"titulo":null,"publicado_en":"2026-09-17"},
   {"id":690812,"numero":1,"titulo":null,"publicado_en":"2026-09-17"}
 ]
}}
"""

private const val CHAPTER_HTML = """
<html><body>
  <img src="/logo.png">
  <img src="https://media.lector-mangas.lat/capitulos/14455/HASH/page_001.webp">
  <img src="https://media.lector-mangas.lat/capitulos/14455/HASH/page_002.webp">
  <img src="https://media.lector-mangas.lat/capitulos/14455/HASH/page_001.webp">
  <img src="https://media.lector-mangas.lat/capitulos/14455/HASH/page_003.jpg">
  <img data-src="https://media.lector-mangas.lat/capitulos/14455/HASH/page_009.webp">
  <img src="https://cdn.example.com/banner.png">
  <img src="http://media.lector-mangas.lat/capitulos/14455/HASH/page_004.png">
</body></html>
"""

class LectorMangasClientTest {

    private val prefix = LectorMangasClient.ID_PREFIX

    @Test
    fun `parseCatalog prefixes ids and maps catalog fields`() {
        val items = LectorMangasClient.parseCatalog(CATALOG_JSON)

        assertEquals(2, items.size)
        assertTrue(items.all { it.id.startsWith(prefix) })

        val first = items[0]
        assertEquals("${prefix}double-leash", first.id)
        assertEquals("Double Leash", first.title)
        assertEquals("https://api.zerocomics.net/storage/series/portadas/abc.webp", first.coverUrl)
        assertEquals("completed", first.status)
        assertEquals("safe", first.contentRating)
        assertEquals(listOf("Boys Love", "Horror"), first.tags)
        assertEquals("4", first.latestChapter)

        val second = items[1]
        assertEquals("${prefix}jinx", second.id)
        assertEquals("ongoing", second.status)
        assertEquals("erotica", second.contentRating)
        assertEquals("10", second.latestChapter)
    }

    @Test
    fun `parseDetail builds prefixed chapters from slug id`() {
        val detail = LectorMangasClient.parseDetail(DETAIL_JSON, "${prefix}double-leash")

        assertEquals("${prefix}double-leash", detail.id)
        assertEquals("Double Leash", detail.title)
        assertEquals("A story about dogs", detail.synopsis)
        assertEquals("Unknown", detail.author)
        assertEquals("completed", detail.status)
        assertEquals("safe", detail.contentRating)
        assertEquals(listOf("Boys Love", "Horror"), detail.tags)
        assertEquals(2, detail.chapters.size)

        val chapters = detail.chapters
        assertTrue(chapters.all { it.id.startsWith(prefix) })
        assertTrue(chapters.all { it.manhwaId == detail.id })
        assertTrue(chapters.all { it.pageCount >= 1 })
        assertEquals("${prefix}double-leash|4", chapters[0].id)
        assertEquals("4", chapters[0].chapterNumber)
        assertEquals("${prefix}double-leash|1", chapters[1].id)
        assertEquals("1", chapters[1].chapterNumber)
    }

    @Test
    fun `parseDetail still prefixes a bare slug id`() {
        val detail = LectorMangasClient.parseDetail(DETAIL_JSON, "double-leash")

        assertEquals("${prefix}double-leash", detail.id)
        assertTrue(detail.chapters.all { it.manhwaId == "${prefix}double-leash" })
    }

    @Test
    fun `parseChapterPages keeps absolute ordered unique capitulos images`() {
        val pages = LectorMangasClient.parseChapterPages(CHAPTER_HTML)

        assertEquals(4, pages.size)
        assertEquals("https://media.lector-mangas.lat/capitulos/14455/HASH/page_001.webp", pages[0])
        assertEquals("https://media.lector-mangas.lat/capitulos/14455/HASH/page_002.webp", pages[1])
        assertEquals("https://media.lector-mangas.lat/capitulos/14455/HASH/page_003.jpg", pages[2])
        assertEquals("http://media.lector-mangas.lat/capitulos/14455/HASH/page_004.png", pages[3])
        assertTrue(pages.all { it.startsWith("https://") || it.startsWith("http://") })
        assertEquals(pages, pages.distinct())
        assertTrue(pages.none { it.contains("/logo.png") || it.contains("banner.png") })
    }

    @Test
    fun `chapterPageUrl splits prefixed and bare chapter ids`() {
        assertEquals(
            "https://lector-mangas.lat/comics/double-leash/capitulo-4",
            LectorMangasClient.chapterPageUrl("${prefix}double-leash|4"),
        )
        assertEquals(
            "https://lector-mangas.lat/comics/double-leash/capitulo-4",
            LectorMangasClient.chapterPageUrl("double-leash|4"),
        )
        assertNull(LectorMangasClient.chapterPageUrl("${prefix}double-leash"))
    }
}
