package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManhwaWebClientTest {

    @Test
    fun chapterIdTriesModernCdnVersionBeforeLegacy() {
        assertEquals(
            listOf("book1-3_01", "book1-3", "book1-3_1"),
            seeNewIdCandidates("book1|3"),
        )
        assertEquals(emptyList<String>(), seeNewIdCandidates("book1"))
        assertEquals(emptyList<String>(), seeNewIdCandidates("book1|"))
    }

    @Test
    fun catalog_parsesIdsStatusRatingAndTitle() {
        val items = parseCatalog(CATALOG_JSON)
        assertEquals(2, items.size)

        val first = items[0]
        assertTrue(first.id.startsWith(ManhwaWebClient.ID_PREFIX))
        assertEquals("MANHWAWEB|book1", first.id)
        assertEquals("Libro Uno", first.title)
        assertEquals("https://img2mw.xyz/cover1.webp", first.coverUrl)
        assertEquals("completed", first.status)
        assertEquals("erotica", first.contentRating)
        assertTrue(first.adultRated)
        assertEquals("50", first.latestChapter)

        val second = items[1]
        assertTrue(second.id.startsWith(ManhwaWebClient.ID_PREFIX))
        assertEquals("ongoing", second.status)
        assertEquals("safe", second.contentRating)
        assertFalse(second.adultRated)
        assertEquals("Book Two", second.title) // name_esp absent -> the_real_name fallback
        assertEquals("12", second.latestChapter)
    }

    @Test
    fun detail_buildsPrefixedChaptersTagsAndSynopsis() {
        val detail = parseDetail(DETAIL_JSON)
        assertTrue(detail.id.startsWith(ManhwaWebClient.ID_PREFIX))
        assertEquals("MANHWAWEB|book1", detail.id)
        assertEquals("A story.", detail.synopsis)
        assertEquals("Akira Amano", detail.author)
        assertEquals("ongoing", detail.status)
        assertEquals("safe", detail.contentRating)
        assertEquals(listOf("Romance", "Accion"), detail.tags)
        assertEquals(3, detail.chapters.size)

        val chapter = detail.chapters[0]
        assertTrue(chapter.id.startsWith(ManhwaWebClient.ID_PREFIX))
        assertEquals("MANHWAWEB|book1|1", chapter.id) // ID_PREFIX + manhwaId + "|" + chapterNumber
        assertEquals(detail.id, chapter.manhwaId)
        assertEquals("1", chapter.chapterNumber)
        assertTrue(chapter.pageCount >= 1)
    }

    @Test
    fun chapterPages_keepsOnlyAbsoluteHttpUrls() {
        val pages = parseChapterPages(CHAPTER_JSON)
        assertEquals(
            listOf("https://img2mw.xyz/001.webp", "http://img1mw.xyz/002.webp"),
            pages,
        )
    }

    @Test
    fun chapterPages_acceptsDataWrappedImg() {
        assertEquals(
            listOf("https://img2mw.xyz/a.webp"),
            parseChapterPages(CHAPTER_DATA_WRAPPER_JSON),
        )
    }

    @Test
    fun chapterPages_returnsEmptyWhenNoImages() {
        assertTrue(parseChapterPages("""{"name":"x","chapter":1}""").isEmpty())
    }

    companion object {
        const val CATALOG_JSON = """
            {"data":[
              {"real_id":"book1","_id":"fallback1","_imagen":"https://img2mw.xyz/cover1.webp",
               "_status":"finalizado","_erotico":"si","_numero_cap":50,
               "name_esp":"Libro Uno","the_real_name":"Book One","_categoris":[2,3]},
              {"real_id":"book2","_imagen":"https://img2mw.xyz/cover2.webp",
               "_status":"publicandose","_erotico":"no","_numero_cap":12,
               "the_real_name":"Book Two"}
            ],"next":true}
        """

        const val DETAIL_JSON = """
            {"_id":"book1","real_id":"book1","_chapters":[],
             "_imagen":"https://img2mw.xyz/cover1.webp","_status":"publicandose",
             "_categoris":[{"2":"Romance"},{"3":"Accion"}],"_sinopsis":"A story.",
             "_numero_cap":3,"_extras":{"autores":["Akira Amano"]},"_erotico":"no",
             "name_esp":"Libro Uno"}
        """

        const val CHAPTER_JSON = """
            {"name":"Libro Uno","chapter":1,"version":1,
             "img":["https://img2mw.xyz/001.webp","http://img1mw.xyz/002.webp",
                    "/relative.webp","//proto-relative.webp","ftp://bad/003.webp"]}
        """

        const val CHAPTER_DATA_WRAPPER_JSON = """
            {"data":{"img":["https://img2mw.xyz/a.webp"]}}
        """
    }
}
