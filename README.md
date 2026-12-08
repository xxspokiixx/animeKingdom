# KuroStream

Dark-mode anime and manhwa hub for **Android and Android TV** (Jetpack Compose, Kotlin, API 24+).

[![Built with Gentle-AI](https://raw.githubusercontent.com/Gentleman-Programming/gentle-ai/main/docs/assets/brand/built-with-gentle-ai.png)](https://github.com/Gentleman-Programming/gentle-ai)

## Features

### Catalogs

| Media | Sources |
| --- | --- |
| Anime | AnimeFLV · TioAnime · JKAnime |
| Manhwa | MangaDex · ManhwaWeb · LectorMangas · Kyudenzone |

- Server-side **pagination** ("Load more") on every catalog.
- **Collapsible filter panel**: category, genre, status and sort as dropdowns (phone) or grouped pills (TV). Only the groups a source actually supports are shown.
- Source-aware search with server-side filtering and a clear-search control.
- Detail pages with synopsis, genres, episode/chapter lists and cover art.

### Playback

- **Three engines**: `mpvRx` (libmpv), `ExoPlayer` (Media3) and `Web Embed` (sandboxed WebView), with automatic fallback.
- **Anime4K GLSL filters** on mpvRx: 8 modes, 3 quality levels, darken/thin/deblur toggles, 23 bundled shaders.
- **Fullscreen toggle** on all three engines, on phone and TV, restoring orientation and system bars on exit.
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

### Google sign-in setup

Google Identity Services requires the signing certificate fingerprint to be registered in the
Firebase project. These **SHA-1** fingerprints are already registered for
`com.aistudio.kurostream.mwxkqt`:

- Release APKs built by CI: `6C:76:98:A4:14:BB:DF:6C:B6:47:87:5F:83:64:02:70:D7:6D:94:5D`
- Local debug builds: `57:C9:D7:2F:1B:F1:02:FD:C4:3C:6D:37:0C:E7:5B:43:BC:31:58:F9`

Without a matching fingerprint, selecting a Google account fails with `Account reauth failed`.
If the signing key is ever rotated, add the new fingerprint under *Firebase console → Project
settings → Your apps → Android → SHA certificate fingerprints → Add fingerprint*. Provide the real
config through the `GOOGLE_SERVICES_BASE64` repository secret so CI builds use it; the file is
gitignored and must never be committed.

Release builds use R8 minification, resource shrinking, English/Spanish-only resources and ABI-split
APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, plus universal):

```powershell
$env:KEYSTORE_PATH = "...\release.jks"
$env:STORE_PASSWORD = "..."
$env:KEY_PASSWORD = "..."
$env:KEY_ALIAS = "upload"
.\gradlew.bat :app:assembleRelease
```

## Tests and device verification

`:app:testDebugUnitTest` runs 49 JVM tests covering source parsers, pagination URLs, filter mapping,
challenge detection and the shared source contract. Functional verification is performed on a
connected ADB device with `uiautomator dump` and screenshots.

## Releases

A release is created only when a pull request is **merged into `main`** (ordinary commits do not
produce APKs). `.github/workflows/release.yml` computes the next version from the latest `v*` tag
(first release: **v0.1**, later ones bump the patch), builds signed APKs, and uploads them as assets
on a new GitHub Release. Required repository secrets: `KEYSTORE_BASE64`, `STORE_PASSWORD`,
`KEY_PASSWORD` and `GOOGLE_SERVICES_BASE64`.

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

## Notes

Third-party catalog endpoints can change without notice; scrapers are isolated per source in
`app/src/main/java/com/example/data/remote/`. The development feature log lives in
`odd/tasks/manhwa-sources.md`.
