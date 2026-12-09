# Xtream Experimental source

Objective: add an optional "Experimental" anime source backed by the user's Xtream Codes account; credentials exist only in the user's local build.

## Specs

S1. User request (verbatim): "tengo un xtream code (user, pass, url) y contiene canales en vivo, peliculas y series, en los 3 hay cosas de anime, podriamos extraerlos en una categoria 'experimental'?" Acceptance: an EXPERIMENTAL source lists anime-looking live channels, movies and series from the Xtream account, opens their detail, and plays their direct stream URLs.

S3. User requests (verbatim): "en experimental separalo en 3 subcategorias, live, movies y series"; then "en vez de filtros, ponlos como tabs, y que abra por default live, para que no carguen tantos elementos de golpe". Acceptance: Live/Movies/Series are tabs (not filter-panel options), Live is selected by default, only the selected section is fetched, and the same tabs exist on phone and TV.

S2. User decision (verbatim answer to the credentials question): "Solo en mi build local". Acceptance: URL/user/password are read from `local.properties` into `BuildConfig` fields with empty defaults; the published CI release contains no credentials; nothing secret is committed. The Experimental chip is shown only when all three values are present.

## Tasks

T5 [S3] route: inline | status: done | commit: pending | Live/Movies/Series subcategories through the existing category filter panel.
T1 [S1,S2] route: inline | status: done | commit: e686754 | Enum entry, BuildConfig fields, credential gating in phone and TV source chips.
T2 [S1] route: inline | status: done | commit: e686754 | `XtreamClient` with catalog/detail/server mapping and anime heuristics.
T3 [S1] route: inline | status: done | commit: e686754 | `MediaRepository` dispatch for the new source.
T4 [S1,S2] route: inline | status: done | commit: e686754 | Local JUnit tests, README note, build and verification.

## Log

L1. User request (verbatim): "tengo un xtream code (user, pass, url) y contiene canales en vivo, peliculas y series, en los 3 hay cosas de anime, podriamos extraerlos en una categoria 'experimental'?"

L2. User chose "Solo en mi build local" for credential handling. Decision: `local.properties` keys `xtream.url`, `xtream.user`, `xtream.password` become `BuildConfig.XTREAM_URL/USER/PASSWORD`, defaulting to empty strings so CI releases ship no credentials. `local.properties` is already gitignored.

L3. Integration map from exploration: add `AnimeSource.EXPERIMENTAL`; phone chips in `DiscoverAnimeScreen.kt:232-247` and TV chips in `TvCatalogScreens.kt:116-127`; five `when` blocks in `MediaRepository.kt:68-121` currently fall back to AnimeFLV and need explicit branches; `VideoServerOption.directStreamUrl` is sufficient for MPVRX/ExoPlayer playback; `android:usesCleartextTraffic="true"` already permits http Xtream URLs.

L14. Delivery: PR #6 merged as `c09cf52`. The first workflow attempt failed transiently at `:app:packageDebug`; a rerun published `v0.1.10` with six APKs and the API reports that tag. Verified no credentials in the pushed diff.

L13. Tab verification (2026-12-09, R52RC08JS2E): 65/65 tests, assembleDebug green, APK reinstalled. On selecting EXPERIMENTAL the Live/Movies/Series tabs appear, the filter panel is gone, and only Live cards load by default. The Movies tab loaded movie cards; the Series tab loaded series cards. Live playback was already confirmed in L10.

L12. Tab redesign: the Category filter options were removed for Xtream; `selectAnimeSource` now sets `Live` as the default category for EXPERIMENTAL, and phone/TV catalogs render Live/Movies/Series tabs wired to `selectAnimeCategory`. Only the selected kind is fetched, so the first load no longer requests all three sections.

L11. Subcategory verification (2026-12-09, R52RC08JS2E): 65/65 tests, assembleDebug green, APK reinstalled. The Filters panel exposes Category = All/Live/Movies/Series. Selecting Movies showed only Movie cards (Xana y el secreto del tiempo, Mi vecino Totoro, etc.); selecting Series showed only Series cards and a series detail with three named episodes. Combined with L10, live playback is confirmed working.

L10. Retest after the live-id fix (2026-12-09, R52RC08JS2E): 64/64 tests and assembleDebug green; APK reinstalled. The Experimental chip, catalog, detail and episode all loaded, and mpv logged `playback restart complete ... audio=playing, video=playing` with no HTTP 404. A screenshot shows live video on screen. Credentials remain only in the local gitignored `local.properties`.

L9. Device verification (2026-12-09, R52RC08JS2E): local debug build with credentials installed successfully. The EXPERIMENTAL chip appeared, the catalog loaded live/movie/series entries, detail rendered tags and the episode, and the player opened. mpv then failed with HTTP 404 on `.../203934-1.ts`; curl confirmed the base id `203934.ts` returns 200 `video/mp2t`. Fixed `buildStreamUrl` to strip a trailing `-\d+` from numeric live ids and added a regression test.

L8. Delivery: PR #5 merged as `2264a4b`; workflow `48381940145` published `v0.1.9` with six APKs. Verified `git diff 61994eb..HEAD` contains zero occurrences of the supplied credentials and `local.properties` is untracked/ignored. Published APKs have empty Xtream BuildConfig fields, so the EXPERIMENTAL chip only appears in a local build whose `local.properties` carries the three keys.

L7. Live account verification (2026-12-09): the user supplied credentials for a temporary local `local.properties` (gitignored, never committed). A temporary JUnit smoke test called the real `XtreamClient` and found 328 anime-filtered entries: 17 live, 109 movies, 202 series; the first detail resolved to a real episode and a stream URL on the provider host. A direct curl request to that live stream returned HTTP 200 `video/mp2t` after one redirect. The temporary test file was deleted; only the six offline tests remain. Credentials remain only in the local gitignored file; CI builds still compile empty `BuildConfig` fields.

L5. Implementation: `XtreamClient` reads `BuildConfig.XTREAM_*`, calls `player_api.php` for live/VOD/series categories and streams, filters by anime keywords in title or category, maps each entry to an `AnimeItem` whose id is an `xtream|kind|...` slug, resolves series episodes into numbered slugs, and returns a `VideoServerOption` with a direct `http(s)://.../{live|movie|series}/...` URL. The EXPERIMENTAL chip is added to phone and TV catalog only when all three fields are nonblank. README documents the three `local.properties` keys. No ADB or live Xtream call was made because no credentials were provided.

L6. Verification (2026-12-09, JDK 21): `:app:testDebugUnitTest :app:assembleDebug` = BUILD SUCCESSFUL, 64/64 tests (6 new `XtreamClientTest` cases), 0 failures. Generated `BuildConfig.java` contains `XTREAM_URL = ""`, `XTREAM_USER = ""`, `XTREAM_PASSWORD = ""`, confirming no credentials are compiled into this build. Compile fixes: nullable `title` extension call and a test fixture that put a non-anime title inside an Anime category.

L4. Assumption: because Xtream has no reliable anime tag, the source includes live/movie/series entries whose category name or title matches an anime-related keyword list (anime, manga, donghua, japon/japanese, animado/animation). This is a heuristic, not authoritative metadata.
