package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CATALOG_JSON = """
{"success":true,"data":[
 {"id":"novel-1","title":"First Novel","genres":["Romance","Drama"],"coverUrl":"https://img.kyudenzone.com/covers/a.jpg","status":"En progreso","classification":"Seguro","chapterCount":12},
 {"id":"novel-2","title":"Second Novel","genres":["R-18"],"coverUrl":"/covers/b.jpg","status":"Completada","classification":"Sugestivo","chapterCount":3}
],"pagination":{"page":1,"limit":20,"total":2,"totalPages":1,"hasMore":false}}
"""

private const val RANKING_JSON = """
{"success":true,"data":{"period":"semana","page":2,"items":[
 {"id":"novel-3","title":"Ranked Novel","genres":["Acción"],"coverUrl":"https://img.kyudenzone.com/covers/c.jpg","status":"En progreso","classification":"Seguro","chapterCount":7}
]}}
"""

private const val DETAIL_JSON = """
{"success":true,"data":{"id":"novel-1","title":"First Novel","author":"Some Author","synopsis":"A synopsis","genres":["Romance"],"coverUrl":"https://img.kyudenzone.com/covers/a.jpg","status":"Completada","classification":"Sugestivo","chapterCount":2}}
"""

private const val CHAPTERS_JSON = """
{"success":true,"data":[
 {"id":"chap-uuid-2","novelId":"novel-1","number":2,"label":"Capítulo 2","title":"Second","status":"published"},
 {"id":"chap-uuid-1","novelId":"novel-1","number":1,"label":"Capítulo 1","title":"","status":"published"}
]}
"""

private const val CHAPTER_JSON = """
{"success":true,"data":{"id":"chap-uuid-2","novelId":"novel-1","content":"<p><img src=\"https://img.kyudenzone.com/chapter-images/a.jpg\"></p><img src=\"/chapter-images/b.jpg\"><img src=\"javascript:alert(1)\"><img src=\"https://img.kyudenzone.com/chapter-images/a.jpg\">"}}
"""

private const val SECTIONS_JSON = """
{"success":true,"data":[{"id":"g1","name":"Acción"},{"id":"g2","name":"Romance"}]}
"""

class KyudenzoneClientTest {

    private val prefix = KyudenzoneClient.ID_PREFIX

    @Test
    fun `parseCatalog prefixes ids and maps api fields`() {
        val items = KyudenzoneClient.parseCatalog(CATALOG_JSON)

        assertEquals(2, items.size)
        assertTrue(items.all { it.id.startsWith(prefix) })
        assertEquals("${prefix}novel-1", items[0].id)
        assertEquals("First Novel", items[0].title)
        assertEquals("https://img.kyudenzone.com/covers/a.jpg", items[0].coverUrl)
        assertEquals("ongoing", items[0].status)
        assertEquals("safe", items[0].contentRating)
        assertEquals(listOf("Romance", "Drama"), items[0].tags)
        assertEquals("12", items[0].latestChapter)
        assertEquals("completed", items[1].status)
        assertEquals("erotica", items[1].contentRating)
        assertEquals("https://kyudenzone.com/covers/b.jpg", items[1].coverUrl)
    }

    @Test
    fun `parseCatalog reads ranking items shape`() {
        val items = KyudenzoneClient.parseCatalog(RANKING_JSON)

        assertEquals(1, items.size)
        assertEquals("${prefix}novel-3", items[0].id)
        assertEquals("Ranked Novel", items[0].title)
    }

    @Test
    fun `parseDetail uses synopsis and builds prefixed chapter ids`() {
        val detail = KyudenzoneClient.parseDetail(DETAIL_JSON, CHAPTERS_JSON, "${prefix}novel-1")

        assertEquals("${prefix}novel-1", detail.id)
        assertEquals("First Novel", detail.title)
        assertEquals("Some Author", detail.author)
        assertEquals("A synopsis", detail.synopsis)
        assertEquals("completed", detail.status)
        assertEquals("suggestive", detail.contentRating)
        assertEquals(listOf("Romance"), detail.tags)
        assertEquals(2, detail.chapters.size)
        assertTrue(detail.chapters.all { it.id.startsWith(prefix) })
        assertTrue(detail.chapters.all { it.manhwaId == detail.id })
        assertTrue(detail.chapters.all { it.pageCount >= 1 })
        assertEquals("${prefix}novel-1|chap-uuid-2", detail.chapters[0].id)
        assertEquals("2", detail.chapters[0].chapterNumber)
        assertEquals("Second", detail.chapters[0].title)
        assertEquals("Capítulo 1", detail.chapters[1].title)
    }

    @Test
    fun `parseDetail prefixes a bare id`() {
        val detail = KyudenzoneClient.parseDetail(DETAIL_JSON, CHAPTERS_JSON, "novel-1")

        assertEquals("${prefix}novel-1", detail.id)
        assertTrue(detail.chapters.all { it.manhwaId == "${prefix}novel-1" })
    }

    @Test
    fun `parseChapterPages resolves root relative images and rejects unsafe schemes`() {
        val pages = KyudenzoneClient.parseChapterPages(CHAPTER_JSON)

        assertEquals(
            listOf(
                "https://img.kyudenzone.com/chapter-images/a.jpg",
                "https://kyudenzone.com/chapter-images/b.jpg",
            ),
            pages,
        )
        assertTrue(pages.all { HttpClientProvider.isSafeHttpUrl(it) })
        assertEquals(pages, pages.distinct())
    }

    @Test
    fun `chapterUrl round trips prefixed and bare chapter ids`() {
        val expected = "https://api.kyudenzone.com/api/chapters/chap-uuid-2"
        assertEquals(expected, KyudenzoneClient.chapterUrl("${prefix}novel-1|chap-uuid-2"))
        assertEquals(expected, KyudenzoneClient.chapterUrl("novel-1|chap-uuid-2"))
        assertNull(KyudenzoneClient.chapterUrl("${prefix}novel-1"))
    }

    @Test
    fun `parseSections exposes genres and real filter sections`() {
        val sections = KyudenzoneClient.parseSections(SECTIONS_JSON)

        assertTrue(sections.contains("Acción" to "Acción"))
        assertTrue(sections.contains("Romance" to "Romance"))
        assertTrue(sections.contains("Completadas" to "completed"))
        assertTrue(sections.contains("Recientes" to "new"))
        assertTrue(sections.contains("Ranking" to "ranking"))
    }

    @Test
    fun `categoryUrl encodes exact genre name and page`() {
        val url = KyudenzoneClient.categoryUrl("Acción", 2)

        assertEquals(
            "https://api.kyudenzone.com/api/novels?genres=Acci%C3%B3n&page=2&limit=20&sortBy=popular",
            url,
        )
        assertTrue(KyudenzoneClient.categoryUrl("completed", 3)!!.contains("status=Completada"))
        assertTrue(KyudenzoneClient.categoryUrl("ranking", 1)!!.contains("/novels/ranking"))
        assertNull(KyudenzoneClient.categoryUrl("", 1))
    }
}
