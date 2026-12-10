package com.example.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamClientTest {

    private val client = XtreamClient()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val categories = mapOf("1" to "Anime", "2" to "Documentales")

    @Test
    fun `categories are parsed from Xtream arrays`() {
        val raw = json.parseToJsonElement(
            """[{"category_id":"1","category_name":"Anime"},{"category_id":"2","category_name":"Documentales"}]""",
        ).jsonArray
        assertEquals(listOf("1" to "Anime", "2" to "Documentales"), client.parseCategories(raw))
    }

    @Test
    fun `only anime live channels and movies are mapped`() {
        val live = json.parseToJsonElement(
            """[{"stream_id":"10","name":"Naruto","stream_icon":"http://img/10.jpg","category_id":"1"},
               {"stream_id":"11","name":"Naturaleza","category_id":"2"}]""",
        ).jsonArray
        val items = client.parseStreamItems(live, categories, XtreamClient.STREAM_LIVE)
        assertEquals(listOf("xtream|live|10"), items.map { it.id })
        assertEquals("http://img/10.jpg", items.first().coverUrl)
        assertEquals("Live", items.first().typeLabel)
    }

    @Test
    fun `vod slugs keep the container extension`() {
        val vod = json.parseToJsonElement(
            """[{"stream_id":"20","name":"Anime Movie","category_id":"1","extension":"mkv"}]""",
        ).jsonArray
        val items = client.parseStreamItems(vod, categories, XtreamClient.STREAM_VOD)
        assertEquals(listOf("xtream|vod|20|mkv"), items.map { it.id })
        assertEquals("Movie", items.first().typeLabel)
    }

    @Test
    fun `category filter and anime heuristic exclude unrelated titles`() {
        val vod = json.parseToJsonElement(
            """[{"stream_id":"20","name":"Anime Movie","category_id":"1","extension":"mp4"},
               {"stream_id":"21","name":"Cocina","category_id":"2","extension":"mp4"}]""",
        ).jsonArray
        assertTrue(client.parseStreamItems(vod, categories, XtreamClient.STREAM_VOD).size == 1)
        assertTrue(client.parseStreamItems(vod, categories, XtreamClient.STREAM_VOD, "Anime").size == 1)
        assertTrue(client.parseStreamItems(vod, categories, XtreamClient.STREAM_VOD, "Series").isEmpty())
        assertTrue(client.isAnime("Donghua", "Asian"))
        assertFalse(client.isAnime("Fútbol", "Deportes"))
    }

    @Test
    fun `series episodes use their own stream ids in slugs`() {
        val info = json.parseToJsonElement(
            """{"episodes":{"1":[{"id":612001,"episode_num":1,"season":1,"title":"Pilot","container_extension":"mp4"},
               {"id":612002,"episode_num":2,"season":1,"container_extension":"mkv"}]}}""",
        ).jsonObject
        val episodes = client.parseSeriesEpisodes(info, "77")
        assertEquals(listOf(1, 2), episodes.map { it.episodeNumber })
        assertEquals(
            listOf("xtream|series|612001|mp4", "xtream|series|612002|mkv"),
            episodes.map { it.episodeSlug },
        )
        assertEquals("Pilot", episodes.first().title)
        assertEquals("Episode 2", episodes[1].title)
    }

    @Test
    fun `subcategories map to stream kinds without filter options`() {
        assertEquals(XtreamClient.STREAM_LIVE, client.kindForCategory("Live"))
        assertEquals(XtreamClient.STREAM_VOD, client.kindForCategory("Movies"))
        assertEquals(XtreamClient.STREAM_SERIES, client.kindForCategory("series"))
        assertNull(client.kindForCategory(null))
        assertTrue(client.fetchFilters().categories.isEmpty())
    }

    @Test
    fun `player series slug is split into series id and episode number`() {
        assertEquals("2807" to 1, client.splitSeriesSlug("2807-1"))
        assertEquals("2807" to null, client.splitSeriesSlug("2807-x"))
        assertNull(client.splitSeriesSlug("2807"))
    }

    @Test
    fun `direct stream urls are built for live vod and series`() {
        val base = "http://provider.example:8080"
        assertEquals(
            "http://provider.example:8080/live/user/pass/10.ts",
            client.buildStreamUrl(base, "user", "pass", "xtream|live|10"),
        )
        assertEquals(
            "http://provider.example:8080/movie/user/pass/20.mkv",
            client.buildStreamUrl(base, "user", "pass", "xtream|vod|20|mkv"),
        )
        assertEquals(
            "http://provider.example:8080/series/user/pass/612002.mkv",
            client.buildStreamUrl(base, "user", "pass", "xtream|series|612002|mkv"),
        )
        assertEquals(
            "http://provider.example:8080/live/user/pass/203934.ts",
            client.buildStreamUrl(base, "user", "pass", "xtream|live|203934-1"),
        )
        assertNull(client.buildStreamUrl(base, "user", "pass", "animeflv|episode|1"))
    }
}
