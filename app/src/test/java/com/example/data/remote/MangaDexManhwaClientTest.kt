package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHAPTER_FEED_JSON = """
{"data":[
 {"id":"en-12","attributes":{"chapter":"12","title":"Twelve EN","translatedLanguage":"en"}},
 {"id":"ja-11","attributes":{"chapter":"11","title":"Eleven JA","translatedLanguage":"ja"}},
 {"id":"en-10","attributes":{"chapter":"10","title":"Ten EN","translatedLanguage":"en"}},
 {"id":"es-10","attributes":{"chapter":"10","title":"Diez ES","translatedLanguage":"es-la"}},
 {"id":"es-9","attributes":{"chapter":"9","title":"Nueve ES","translatedLanguage":"es"}},
 {"id":"en-9","attributes":{"chapter":"9","title":"Nine EN","translatedLanguage":"en"}},
 {"id":"en-extra","attributes":{"chapter":"Extra","title":"Extra EN","translatedLanguage":"en"}},
 {"id":"ja-bonus","attributes":{"chapter":"Bonus","title":"Bonus JA","translatedLanguage":"ja"}},
 {"id":"en-unknown","attributes":{"title":"No number EN","translatedLanguage":"en"}},
 {"id":"external-13","attributes":{"chapter":"13","title":"External","translatedLanguage":"en","externalUrl":"https://publisher.example"}},
 {"id":"empty-14","attributes":{"chapter":"14","title":"No pages","translatedLanguage":"en","pages":0}}
]}
"""

private const val NONNUMERIC_FEED_JSON = """
{"data":[
 {"id":"one","attributes":{"chapter":"one","translatedLanguage":"en"}},
 {"id":"three","attributes":{"chapter":"3","translatedLanguage":"en"}},
 {"id":"missing","attributes":{"translatedLanguage":"en"}},
 {"id":"two","attributes":{"chapter":"two","translatedLanguage":"en"}}
]}
"""

private const val DATA_PAGES_JSON = """
{
  "baseUrl": "https://cdn.example.org",
  "chapter": {
    "hash": "HASH123",
    "data": ["001.webp", "002.jpg"],
    "dataSaver": ["small-001.webp"]
  }
}
"""

private const val DATA_SAVER_PAGES_JSON = """
{
  "baseUrl": "",
  "chapter": {
    "hash": "HASH456",
    "data": [],
    "dataSaver": ["001.png", "002.webp"]
  }
}
"""

private const val UNSAFE_PAGES_JSON = """
{
  "chapter": {
    "hash": "HASH789",
    "data": ["../../etc/passwd", "/etc/passwd", "", "ok.webp"]
  }
}
"""

private const val CHALLENGE_HTML = """
<!doctype html><html><head><title>MangaDex - Browser verification</title></head>
<body><div class="powblock">Checking your browser before accessing</div></body></html>
"""

class MangaDexManhwaClientTest {

    private val client = MangaDexManhwaClient()

    @Test
    fun `chapters are numeric descending with one Spanish preferred translation per number`() {
        val chapters = client.orderChapters(client.parseChapters(CHAPTER_FEED_JSON, "m-1"))

        assertEquals(
            listOf("12", "11", "10", "9", "Extra", "Bonus", ""),
            chapters.map { it.chapterNumber },
        )
        assertEquals(
            listOf("en-12", "ja-11", "es-10", "es-9", "en-extra", "ja-bonus", "en-unknown"),
            chapters.map { it.id },
        )
        assertEquals("ES-LA", chapters[2].language)
        assertEquals("ES", chapters[3].language)
        assertTrue(chapters.all { it.manhwaId == "m-1" })
    }

    @Test
    fun `external and empty chapters are excluded from the readable list`() {
        val ids = client.parseChapters(CHAPTER_FEED_JSON, "m-1").map { it.id }
        assertTrue("external-13" !in ids)
        assertTrue("empty-14" !in ids)
    }

    @Test
    fun `nonnumeric and missing chapter numbers sort last in API order`() {
        val chapters = client.orderChapters(client.parseChapters(NONNUMERIC_FEED_JSON, "m-2"))

        assertEquals(listOf("3", "one", "", "two"), chapters.map { it.chapterNumber })
        assertEquals(listOf("three", "one", "missing", "two"), chapters.map { it.id })
    }

    @Test
    fun `data pages use data path and explicit base url`() {
        assertEquals(
            listOf(
                "https://cdn.example.org/data/HASH123/001.webp",
                "https://cdn.example.org/data/HASH123/002.jpg",
            ),
            client.parseChapterPages(DATA_PAGES_JSON),
        )
    }

    @Test
    fun `dataSaver fallback uses data-saver path and uploads base url`() {
        assertEquals(
            listOf(
                "https://uploads.mangadex.org/data-saver/HASH456/001.png",
                "https://uploads.mangadex.org/data-saver/HASH456/002.webp",
            ),
            client.parseChapterPages(DATA_SAVER_PAGES_JSON),
        )
    }

    @Test
    fun `base url without scheme gets https prefix`() {
        val payload = """
            {"baseUrl":"node.example.org:8443/token","chapter":{"hash":"HASH321","data":["001.jpg"]}}
        """
        assertEquals(
            listOf("https://node.example.org:8443/token/data/HASH321/001.jpg"),
            client.parseChapterPages(payload),
        )
    }

    @Test
    fun `unsafe file names are skipped and remaining pages are returned`() {
        assertEquals(
            listOf("https://uploads.mangadex.org/data/HASH789/ok.webp"),
            client.parseChapterPages(UNSAFE_PAGES_JSON),
        )
    }

    @Test
    fun `challenge html payload throws IllegalStateException`() {
        val error = runCatching { client.parseChapterPages(CHALLENGE_HTML) }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("challenge", ignoreCase = true))
    }

    @Test
    fun `payload with no usable pages throws IllegalStateException`() {
        val raw = """{"baseUrl":"","chapter":{"hash":"HASH","data":["../secret.png"]}}"""
        val error = runCatching { client.parseChapterPages(raw) }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
    }
}
