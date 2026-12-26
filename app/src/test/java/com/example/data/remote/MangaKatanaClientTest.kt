package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaKatanaClientTest {

    private val catalogHtml = """
        <div id="hot_update"><div class="item" data-id="999"><h3 class="title"><a href="https://mangakatana.com/manga/hot.999">Hot</a></h3></div></div>
        <div id="filter_form">
          <div class="genres"><div class="item">
            <input type="checkbox" name="include_genre_chk" id="in-14" data-op="ex-14" value="action"><span class="name">Action</span>
          </div><div class="item">
            <input type="checkbox" name="include_genre_chk" id="in-18" data-op="ex-18" value="adult"><span class="name">Adult</span>
          </div></div>
        </div>
        <div id="book_list">
          <div class="item" data-genre=",14,7," data-id="10797">
            <div class="media"><div class="wrap_img"><a href="https://mangakatana.com/manga/aishiteru-uso-dakedo.10797"><picture>
              <source srcset="https://mangakatana.com/imgs/cover/04e/36/39bbc.webp" type="image/webp">
              <img src="https://mangakatana.com/imgs/cover/04e/36/39bbc.jpg" alt="[Cover]"></picture></a></div>
              <div class="status ongoing"><i></i> Ongoing</div>
            </div>
            <div class="text"><h3 class="title"><a href="https://mangakatana.com/manga/aishiteru-uso-dakedo.10797">"Aishiteru", Uso Dakedo.</a><span> - Update chapter 2</span></h3>
              <div class="chapter"><a href="https://mangakatana.com/manga/aishiteru-uso-dakedo.10797/c2">Chapter 2</a></div>
            </div>
          </div>
          <div class="item" data-genre=",18," data-id="27428">
            <div class="media"><div class="wrap_img"><a href="https://mangakatana.com/manga/doing-secret-things.27428"><img lazy-src="https://mangakatana.com/imgs/cover/09c/26/0e11d.webp" alt="[Cover]"></a></div></div>
            <div class="text"><h3 class="title"><a href="https://mangakatana.com/manga/doing-secret-things.27428">Doing Secret Things</a></h3>
              <div class="status completed">Completed</div>
              <div class="chapter"><a href="https://mangakatana.com/manga/doing-secret-things.27428/c119">Chapter 119</a></div>
            </div>
          </div>
        </div>
    """.trimIndent()

    private val detailHtml = """
        <h1 class="heading">Renge to Naruto!</h1>
        <div class="cover"><picture><source srcset="https://mangakatana.com/imgs/cover/09c/24/21706.avif" type="image/avif">
          <source srcset="https://mangakatana.com/imgs/cover/09c/24/21706.webp" type="image/webp">
          <img src="https://mangakatana.com/imgs/cover/09c/24/21706.jpg" alt="[Cover]"></picture></div>
        <ul class="meta d-table">
          <li><div class="label">Author(s) / Artist(s):</div><div class="d-cell-small value authors"><a class="author" href="https://mangakatana.com/author/nicolai.16647">Nicolai</a></div></li>
          <li><div class="label">Genres:</div><div class="d-cell-small value"><div class="genres">
            <a href="https://mangakatana.com/genre/seinen" class="text_0">Seinen</a><a href="https://mangakatana.com/genre/romance" class="text_0">Romance</a>
          </div></div></li>
          <li><div class="label">Status:</div><div class="d-cell-small value status ongoing">Ongoing</div></li>
        </ul>
        <div class="summary"><div class="label">Description</div><p>A neighborhood restaurant story.</p></div>
        <div class="chapters"><table class="uk-table uk-table-striped"><tbody>
          <tr data-jump="0"><td><div class="chapter"><a href="https://mangakatana.com/manga/renge-to-naruto.27120/c67">Chapter 67: Fried Shrimp!</a></div></td></tr>
          <tr data-jump="1"><td><div class="chapter"><a href="https://mangakatana.com/manga/renge-to-naruto.27120/c50.5">Chapter 50.5</a></div></td></tr>
          <tr data-jump="2"><td><div class="chapter"><a href="https://mangakatana.com/manga/renge-to-naruto.27120/c8-v2">Chapter 8 v2</a></div></td></tr>
        </tbody></table></div>
    """.trimIndent()

    private val readerHtml = """
        var ytaw=['https://i1.mangakatana.com/token/aaa/0.jpg',];
        var thzq=['https://i1.mangakatana.com/token/aaa/0.jpg','https://i1.mangakatana.com/token/bbb/1.jpg','https://i2.mangakatana.com/token/ccc/2.jpg',];
        function kxatz(){for(i=thzq.length-1;i>=0;i--){}}
    """.trimIndent()

    @Test
    fun parseCatalogExtractsOnlyBookListItems() {
        val items = MangaKatanaClient.parseCatalog(catalogHtml)
        assertEquals(2, items.size)
        assertEquals("MANGAKATANA|aishiteru-uso-dakedo.10797", items[0].id)
        assertEquals("\"Aishiteru\", Uso Dakedo.", items[0].title)
        assertEquals("https://mangakatana.com/imgs/cover/04e/36/39bbc.jpg", items[0].coverUrl)
        assertEquals("ongoing", items[0].status)
        assertEquals("Chapter 2", items[0].latestChapter)
        assertFalse(items[0].adultRated)
        assertEquals("MANGAKATANA|doing-secret-things.27428", items[1].id)
        assertEquals("https://mangakatana.com/imgs/cover/09c/26/0e11d.webp", items[1].coverUrl)
        assertEquals("completed", items[1].status)
        assertTrue(items[1].adultRated)
    }

    @Test
    fun parseSectionsReturnsRealGenres() {
        assertEquals(
            listOf("Action" to "action", "Adult" to "adult"),
            MangaKatanaClient.parseSections(catalogHtml),
        )
    }

    @Test
    fun parseDetailReturnsAllChaptersAndMetadata() {
        val detail = MangaKatanaClient.parseDetail(
            detailHtml,
            "MANGAKATANA|renge-to-naruto.27120",
        )
        assertEquals("MANGAKATANA|renge-to-naruto.27120", detail.id)
        assertEquals("Renge to Naruto!", detail.title)
        assertEquals("https://mangakatana.com/imgs/cover/09c/24/21706.webp", detail.coverUrl)
        assertEquals("Nicolai", detail.author)
        assertEquals("A neighborhood restaurant story.", detail.synopsis)
        assertEquals("ongoing", detail.status)
        assertEquals(listOf("Seinen", "Romance"), detail.tags)
        assertFalse(detail.adultRated)
        assertEquals(3, detail.chapters.size)
        assertEquals("MANGAKATANA|renge-to-naruto.27120|c67", detail.chapters[0].id)
        assertEquals("67", detail.chapters[0].chapterNumber)
        assertEquals("Chapter 67: Fried Shrimp!", detail.chapters[0].title)
        assertEquals("50.5", detail.chapters[1].chapterNumber)
        assertEquals("8-v2", detail.chapters[2].chapterNumber)
    }

    @Test
    fun parseChapterPagesPicksLargestImageArrayInOrder() {
        assertEquals(
            listOf(
                "https://i1.mangakatana.com/token/aaa/0.jpg",
                "https://i1.mangakatana.com/token/bbb/1.jpg",
                "https://i2.mangakatana.com/token/ccc/2.jpg",
            ),
            MangaKatanaClient.parseChapterPages(readerHtml),
        )
    }

    @Test
    fun urlsAreBuiltFromRealEndpoints() {
        assertEquals("https://mangakatana.com/manga/page/3", MangaKatanaClient.catalogUrl(3, null))
        assertEquals(
            "https://mangakatana.com/genre/action/page/2",
            MangaKatanaClient.catalogUrl(2, "action"),
        )
        assertEquals(
            "https://mangakatana.com/manga/renge-to-naruto.27120/c67",
            MangaKatanaClient.chapterPageUrl("MANGAKATANA|renge-to-naruto.27120|c67"),
        )
        assertEquals(
            "https://mangakatana.com/?search=one%20piece",
            MangaKatanaClient.searchUrl("one piece"),
        )
    }
}
