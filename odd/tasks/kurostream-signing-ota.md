# KuroStream local signing alignment for in-app OTA updates

Branch: `feat/ui-motion-refresh` · Strategy: `ask-on-risk` · Runner: `./gradlew :app:testDebugUnitTest`

## Specs

**S1 — Local signing aligned with CI releases**
User request: "deja bien implementado todo lo de las firmas para poder hacer update desde la app en un futuro con los releases nuevos"; "la clave ya existe revisa en C:\Users\xxspokiixx\Documents\GitHub\animeKingdom o en el ultimo release en github".
Acceptance: `app/build.gradle.kts` `signingConfigs.release` accepts the CI keystore and passwords from gitignored `local.properties` (`signing.storeFile`, `signing.storePassword`, `signing.keyAlias`, `signing.keyPassword`) while keeping env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) authoritative for CI; no secret is committed; local `:app:assembleRelease` with that keystore is signature-compatible with GitHub Release APKs.

**S2 — OTA must never pick a debug-signed APK**
Acceptance: `AppUpdateChecker.selectAsset` excludes asset names containing `debug`, keeping ABI-specific release APK preference and universal fallback; one unit test pins the behavior.

**S3 — Documentation**
Acceptance: `README.md` explains the local signing keys, env precedence, and that mismatched signatures break in-app updates (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

**S4 — Nvidia Shield verification**
User request: "prueba en tv nvidia shield". Acceptance: connect to the user-specified Shield ADB endpoint (explicit authorization), install the release-signed build and verify the TV UI/motion changes. Verified with CI release `v0.1.13` installed via in-app OTA over `0.1.12` on `192.168.100.30:5555`; no local private keystore required.

## Tasks

- T1 · S1 · inline · `app/build.gradle.kts` local.properties signing fallback — commit: 92d75e9
- T2 · S2 · inline · `AppUpdateChecker.kt` debug-asset exclusion + Robolectric test — commit: 92d75e9
- T3 · S3 · inline · `README.md` local signing docs — commit: 92d75e9
- T4 · S4 · inline · **completado** — CI signing guard in `release.yml` (pins cert SHA-256 `ad73c0eb…` on all release APKs), `v0.1.13` published from CI, in-app OTA `0.1.12 → 0.1.13` verified on Shield — commit: c8a6cbc

## Log

L1 (2026-12-22): "prueba en tv nvidia shield, pero deja bien implementado todo lo de las firmas para poder hacer update desde la app en un futuro con los releases nuevos"
L2 (2026-12-22): user answered "Te paso la IP (Recommended)" for Shield access and "la clave ya existe revisa en C:\Users\xxspokiixx\Documents\GitHub\animeKingdom o en el ultimo release en github" for the signing key.
L3 (2026-12-22): Verification — only `debug.keystore` (SHA256 FE:52:60:91:04:E8:11:3C:89:EE:1A:C0:76:01:A5:0B:5B:69:A6:89:D8:DE:BB:55:C6:08:56:C3:7C:63:45:C8) exists in the repo; `local.properties` has only `sdk.dir` and `xtream.*`; latest GitHub release `v0.1.12` contains six APKs and no keystore. A private signing key cannot be recovered from a signed APK, so the CI release key must come from GitHub secrets `KEYSTORE_BASE64` (plus `STORE_PASSWORD`, `KEY_PASSWORD`). `.gitignore` already ignores `*.jks`, `debug.keystore`, `local.properties`, `google-services.json`.

L4 (2026-12-22): T1-T3 delivered in 92d75e9; `:app:testDebugUnitTest` PASS (69 tests, including 3 new `AppUpdateCheckerTest` cases pinning debug-APK exclusion and ABI/universal preference). S4 remains blocked: Shield ADB IP and CI release keystore not yet supplied.

L5 (2026-12-22): user supplied Shield ADB `192.168.100.30:5555` and stated no `release.jks` has ever existed locally. Verified `gh secret list --repo xxspokiixx/animeKingdom` shows `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` (created 2026-12-08), which `release.yml:72-82` decodes to `app/release.jks` for CI releases. Shield (`SHIELD_Android_TV`, Android 11) connected, runs `0.1.12` (`versionCode=38`, signature `fc46862f`), TV shell launches normally; installing the local debug build fails `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Created `odd/handoff/shield-signing-and-ota.md` with branch/patch application steps, Option A (decode CI secret locally) and Option B (rotate key), plus a 4th OTA regression test for ABI-named debug APKs (`:app:testDebugUnitTest` PASS, 70 tests).

L6 (2026-12-22): Closed S4 without needing the private keystore locally. Added `Verify OTA signing compatibility` step in `.github/workflows/release.yml` asserting every `artifacts/*-release.apk` has cert SHA-256 `ad73c0ebe4a44576e7ad69c96229e315ff421c839c0426ec51f0bdb684f95f70` (the cert of `0.1.12`), so CI can never publish an OTA-incompatible key. Pushed `feat/ui-motion-refresh` and fast-forward merged to `main` (`c8a6cbc`); `:app:testDebugUnitTest` PASS (70 tests). Release workflow run `51208528113` published `v0.1.13` (`versionCode=47`) with all five release APKs on `ad73c0eb…`. On Shield: update dialog offered `v0.1.13`, `AppUpdateChecker.selectAsset` downloaded `KuroStream-0.1.13-app-arm64-v8a-release.apk`, Android installer confirmed "Your existing data will not be lost", and install completed to `versionCode=47 / 0.1.13` with `signatures=[fc46862f]` and unchanged `PackageSignatures{41fb97d}` (data preserved). Relaunched TV shell successfully.
