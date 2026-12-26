# Feature: MangaKatana source and anime auto-next / Play Next

Objective: Add `https://mangakatana.com/` as a full manhwa source (catalog by genres, pagination, all chapters, reader navigation) on phone and TV, plus automatic next-episode playback and a "Play Next" button to skip credits for anime, then commit, push and publish a release compatible with in-app OTA updates.
Branch: main | Delivery strategy: ask-on-risk | Test runner: `$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.12.1"; .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain`

## Specs

S1. Original request (verbatim): "agrega este source a los manwhas https://mangakatana.com/, igual que las otras opciones , requisitopara marcar como listo , carga todo el catalogo por categorias, carga todos los episodios, se pueden leer y navegar. al tenerlo 100% commit, push y release. acuerdate lo del update in app.  ademas , para el anime agrega el play next episode automatico y agregar el boton de play next para saltar creditos"

S2. MangaKatana appears in `AnimeSource.manhwaSources` (shared phone/TV selector), `fromManhwaId()` resolves its prefixed ids, `firestore.rules` allows its watchlist source, and `MediaRepository` dispatches catalog, sections, search, detail and chapter pages to `MangaKatanaClient`.

S3. "carga todo el catalogo por categorias" ΓÇö the source exposes its real genres as categories (collapsible filter panel on phone and TV) and loads paginated catalogs for `/manga/page/{page}` and `/genre/{slug}/page/{page}` with "Load more".

S4. "carga todos los episodios" ΓÇö detail parsing returns every chapter listed on the manga page (verified against a 495-chapter title), with deterministic order and working chapter ids.

S5. "se pueden leer y navegar" ΓÇö reader page URLs produce absolute `https://i*.mangakatana.com/token/...` page images, and chapter navigation works through the shared reader on phone and TV.

S6. "para el anime agrega el play next episode automatico" ΓÇö when a native player (mpvRx or ExoPlayer) reaches the natural end of an episode and a next episode exists, playback automatically advances to it on phone and TV.

S7. "agregar el boton de play next para saltar creditos" ΓÇö an explicit "Play Next" action is available in the player controls on phone and TV to jump to the next episode immediately, enabled only when a next episode exists.

S8. "al tenerlo 100% commit, push y release. acuerdate lo del update in app." ΓÇö merge to main, verify the GitHub release workflow publishes a new version with the canonical release signing certificate (`ad73c0ebΓÇª`) so the in-app update checker offers and can install the new APK.

## Tasks

T1 [S2,S3,S4,S5] route: inline | status: done | commit: pending | Add MangaKatanaClient + JVM parsing tests, wire enum/rules/repository/tests/docs.
T2 [S6,S7] route: inline | status: done | commit: pending | Add next-episode derivation, player EOF callbacks, ExoPlayer ended handling, Play Next button on phone and TV, tests.
T3 [S1-S8] route: inline | status: done | commit: pending | Build + unit tests + ADB verification on `R52RC08JS2E`.
T4 [S8] route: inline | status: done | commit: 19ed13ce | Commit, push, merge PR, verify release and in-app update compatibility.

## Log

L1. User request verbatim: "agrega este source a los manwhas https://mangakatana.com/, igual que las otras opciones , requisitopara marcar como listo , carga todo el catalogo por categorias, carga todos los episodios, se pueden leer y navegar. al tenerlo 100% commit, push y release. acuerdate lo del update in app.  ademas , para el anime agrega el play next episode automatico y agregar el boton de play next para saltar creditos"

L2. Site reconnaissance (observed): static HTML. Catalog `/manga/page/N` (1400 pages), genre `/genre/{slug}/page/N` (54 real genres from `#filter_form input[name=include_genre_chk]`), search `/?search=<q>`, detail `/manga/{slug}.{id}` carries every chapter in `.chapters tbody tr` (verified 495 rows on "Mairimashita! Iruma-kun"), reader `/manga/{slug}.{id}/c{code}` embeds page URLs in a JS array `var thzq=['https://i1.mangakatana.com/token/.../0.jpg',...];`. Both covers (`mangakatana.com/imgs/cover/...`) and page images (`i1.mangakatana.com`) load without Referer; `i1.mangakatana.com` serves JPEG as `application/octet-stream` but Coil renders it. Adult genre ids are 18 (adult) and 34 (erotica), mapped to `contentRating="erotica"` for parental filtering. `manhwaSections` contract is `Pair(label, value)`, so `fetchSections()` returns `label to slug`.

L3. Implementation: `MangaKatanaClient` + `MangaKatanaClientTest` (5 tests), enum/manhwaSources, `MediaRepository` dispatch (catalog/sections/search/detail/pages), `firestore.rules` allow-list, `firestore.test.js`, `AnimeSourceTest`, README. Anime auto-next: `NextEpisodeSupport.nextEpisodeNumber()` (3 tests), `MpvPlayerController.onPlaybackEnded` on `MPV_EVENT_END_FILE` reason `eof`, ExoPlayer `STATE_ENDED`, `selectedAnimeDetail`-based next episode lookup in phone and TV players, `Play Next` overlay + below-video button (phone) and `TvActionSurface` (TV), `Key.MediaNext` shortcut, shared `AppStrings.playNext` (EN/ES), typed-route replacement navigation in `KuroNavGraph` and `KuroTvShell`.

L5. Delivery (2026-12-26): committed as `3b38a10` on `feat/mangakatana-auto-next`, pushed, PR #9 merged into main as `19ed13ce`. `gentle-ai review assess --base-ref ebac057 --committed-only --untracked-scope=exclude ...` reported `risk: medium` (`executable_change` in `MangaKatanaClient.kt`), `review_due: false` (`under_budget`); no native review lifecycle started. The user-owned RDD switch is on.

L6. Release verified (2026-12-26): workflow `51924207345` completed successfully, including `Verify OTA signing compatibility` (certificate `ad73c0ebΓÇª`). GitHub release `v0.1.16` published with 5 signed ABI APKs + debug APK. Device `R52RC08JS2E` was restored to signed `v0.1.15` and the in-app updater offered `v0.1.16` with PR #9 release notes, confirming the OTA update path end-to-end.

L4. Verification (JDK 21, `:app:testDebugUnitTest :app:assembleDebug` = BUILD SUCCESSFUL, 80/80 tests, 0 failures). ADB on `R52RC08JS2E` (debug build installed in place of signed v0.1.15 after backing it up and later restoring it): MangaKatana chip in shared selector, catalog covers rendered, Filters -> Category dropdown listed real genres, selecting "Action" loaded Action titles, "Load more" grew visible cards 13 -> 21, detail of "Cheating Men Must Die" showed "523 Chapters" and tags, opening Chapter 522 rendered `Ch. 522 ┬╖ 1/38` real page images and vertical scrolling worked. Anime "Grotesqqque" Episode 1 played in mpvRx with Anime4K; "Play Next" overlay and "Play Next ┬╖ Ep. 2" button appeared and tapping the latter navigated to Episode 2. In-app update dialog appeared on debug build offering v0.1.15, confirming `AppUpdateChecker` works. EOF auto-next is wired on both native engines but was NOT exercised end-to-end on hardware because the upstream anime stream started returning a CAPTCHA challenge during the test; Android TV UI remains code-level only (no TV device connected).
