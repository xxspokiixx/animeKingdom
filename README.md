# KuroStream

Dark-mode anime and manhwa hub for **Android and Android TV** (Jetpack Compose, Kotlin, API 24+).

## Features

### Catalogs

| Media | Sources |
| --- | --- |
| Anime | AnimeFLV · TioAnime · JKAnime |
| Manhwa | MangaDex · ManhwaWeb · LectorMangas · Kyudenzone · MangaKatana |

- Server-side **pagination** ("Load more") on every catalog.
- **Collapsible filter panel**: category, genre, status and sort as dropdowns (phone) or grouped pills (TV). Only the groups a source actually supports are shown.
- Source-aware search with server-side filtering and a clear-search control.
- Detail pages with synopsis, genres, episode/chapter lists and cover art.

### Playback

- **Three engines**: `mpvRx` (libmpv), `ExoPlayer` (Media3) and `Web Embed` (sandboxed WebView), with automatic fallback.
- **Anime4K GLSL filters** on mpvRx: 8 modes, 3 quality levels, darken/thin/deblur toggles, 23 bundled shaders.
- **Fullscreen toggle** on all three engines, on phone and TV, restoring orientation and system bars on exit.
- **Auto-play next episode** on mpvRx and ExoPlayer when an episode ends, plus an explicit **Play Next** control to skip credits on phone and TV.
- Playback speed, subtitle language/size and embedded-caption styling.

### Reading

- Vertical and paged manhwa reader with zoom, chapter navigation and offline downloads.
- Host-aware image headers: the app sends a Referer only to the hosts that require it, so other CDNs keep working.

### Library, sync and security

- Cross-device watchlist, preferences and notifications through Firebase Auth/Firestore.
- Offline vault with downloaded episodes/chapters and network-aware fallback to cached catalogs.
- Biometric unlock, parental controls with PIN, mature-content filtering and account-activity notifications.
- English and Spanish UI; phone navigation bar/rail and Android TV Leanback navigation drawer share routes.

## Build

Use **JDK 21** (Gradle 9.3.1, AGP 9.1.1):

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.12.1"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

A local `google-services.json` and `debug.keystore` are required to build. Debug builds include a
`BuildConfig.DEBUG`-gated guest session so catalogs and players can be exercised without a Google
sign-in; release builds keep the normal sign-in gate.

## Releases

A release is created only when a pull request is **merged into `main`** (ordinary commits do not
produce APKs). `.github/workflows/release.yml` computes the next version from the latest `v*` tag
(first release: **v0.1**, later ones bump the patch), builds signed APKs, and uploads them as assets
on a new GitHub Release. Required repository secrets: `KEYSTORE_BASE64`, `STORE_PASSWORD`,
`KEY_PASSWORD` and `GOOGLE_SERVICES_BASE64`.

### Local signing for update-compatible builds

Android only allows an update when the new APK has the **same signing certificate** as the installed
one; otherwise the install fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, including updates
started from inside the app. CI signs releases with the keystore decoded from `KEYSTORE_BASE64`
(alias `upload`, passwords in `STORE_PASSWORD` / `KEY_PASSWORD`). To build locally with that same
key, decode the secret into a gitignored file and add the matching keys to `local.properties`:

```properties
signing.storeFile=release.jks
signing.storePassword=...
signing.keyAlias=upload
signing.keyPassword=...
```

Environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) take
precedence over `local.properties`, so the CI workflow is unchanged. Then build
`./gradlew.bat :app:assembleRelease -PVERSION_CODE=39` and install with `adb install -r`; the
result can be upgraded by future GitHub Release APKs and by the in-app updater. Never commit the
keystore, its passwords, or `local.properties`. The canonical certificate fingerprint
(`ad73c0eb…`), local setup steps, and the release-signing guard are documented in
[docs/release-signing.md](docs/release-signing.md).

## Ownership and code protection

All source, assets and releases are **copyright (c) 2026 xxspokiixx — all rights reserved**
(see [LICENSE](LICENSE)). A public repository can be viewed, cloned or forked by anyone; that is a
GitHub property, not a license to reuse the code. Practical protections in place:

- Release APKs are minified and obfuscated with R8, and resource-shrunk.
- `google-services.json`, keystores, `local.properties` and `.env` are gitignored; secret scanning
  and push protection are enabled on the repository.
- Releases are published only from this repository's own workflow, so the signed APKs come from
  reviewed merges.

If you find unauthorized copies or derivative products, use GitHub's copyright/DMCA takedown
process. Keeping critical logic server-side is the only reliable way to prevent extraction; the
client scrapers in this project are necessarily distributable with the app.

## Experimental Xtream source (local builds only)

The `Experimental` source reads an Xtream Codes account and shows anime-looking live channels,
movies and series. It is hidden unless all three keys are present in the gitignored
`local.properties`:

```properties
xtream.url=http://provider.example:8080
xtream.user=your-user
xtream.password=your-password
```

Those values become `BuildConfig` fields with empty defaults, so CI release APKs contain no
credentials and the source stays hidden. Do not commit them. Xtream does not label anime
reliably; the source filters by category/title keywords.

## Notes

Third-party catalog endpoints can change without notice; scrapers are isolated per source in
`app/src/main/java/com/example/data/remote/`. The development feature log lives in
`odd/tasks/manhwa-sources.md`.
