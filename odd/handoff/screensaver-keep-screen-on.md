# Handoff: Prevent OS screensaver during video playback

Date: 2026-12-22 · Repo: `xxspokiixx/animeKingdom` · Branch: `main` at `9a16ff6` (changes uncommitted in working tree)

## Problem and root cause

While playing an episode on Android TV (Nvidia Shield) and on phone, the OS screensaver / screen lock appeared after the inactivity timeout, even with video playing.

Android does not suppress Daydream/Ambient or screen timeout by inspecting ExoPlayer or mpv playback state. It relies on `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` on the window. `app/src/main` had no `keepScreenOn` or `FLAG_KEEP_SCREEN_ON` anywhere:

- `MpvPlayerView.kt:412` — MPVRX `SurfaceView` had no `keepScreenOn`.
- `TvDetailAndPlaybackScreens.kt:755` — TV ExoPlayer `PlayerView` had no `keepScreenOn`.
- `AnimePlayerScreen.kt` — phone `PlayerView` had no `keepScreenOn`.
- `PlayerFullscreenEffect` (`AnimePlayerScreen.kt:123`) only changed orientation and system bars, and on TV `isFullscreen` starts `false`, so it could not carry the wake flag.

## Changes implemented

| File | Change |
| --- | --- |
| `app/src/main/java/com/example/ui/player/AnimePlayerScreen.kt` | Added `internal fun Activity.setPlayerKeepScreenOn(enabled: Boolean)` (line 153) adding/clearing `FLAG_KEEP_SCREEN_ON` on the activity window, and `@Composable internal fun PlayerKeepScreenOnEffect()` (line 159) resolving the owning `Activity` from `LocalContext` and applying the flag in a `DisposableEffect`, clearing it on dispose. Called at line 476 in `AnimePlayerScreen` (phone). |
| `app/src/main/java/com/example/ui/tv/TvDetailAndPlaybackScreens.kt` | Called `com.example.ui.player.PlayerKeepScreenOnEffect()` at line 661 in `TvAnimePlayerScreen` (TV). |
| `app/src/test/java/com/example/ui/player/PlayerKeepScreenOnEffectTest.kt` | New Robolectric test (`@Config(sdk = [36])`) asserting the flag is added by `setPlayerKeepScreenOn(true)` and removed by `setPlayerKeepScreenOn(false)`. |

Design note: the flag is held for the whole lifetime of the player composable rather than tied to `isPlaying`, so it covers MPVRX, ExoPlayer, WEB_EMBED, and buffering without needing playback-state recomposition wiring on the phone screen. Tradeoff: the screen stays on while paused on the player screen.

## Verification

- RED → GREEN: targeted unit test first failed to compile (`Unresolved reference 'PlayerKeepScreenOnEffect'`), then passed after implementation.
- Full checks: `./gradlew testDebugUnitTest assembleDebug --console=plain --no-configuration-cache` → BUILD SUCCESSFUL.
- Build environment: `JAVA_HOME=C:\Program Files\Java\jdk-21.0.12.1` and `ANDROID_HOME=C:\Users\xxspokiixx\AppData\Local\Android\Sdk` must be set explicitly. JDK 27 fails `JdkImageTransform` on `android-36.1/core-for-system-modules.jar`; `local.properties` starts with a UTF-8 BOM, so Gradle does not read its `sdk.dir`.
- Native review assess (RDD on, untracked test declared): `risk: medium`, `review_due: false` (`under_budget`).

### Shield TV verification (`192.168.100.30:5555`, `SHIELD_Android_TV`, `darcy`)

The debug APK has signature `debug.keystore`, which does **not** match the installed release `com.aistudio.kurostream.mwxkqt` (`versionCode=47`, `0.1.13`), so `adb install -r` failed `INSTALL_FAILED_UPDATE_INCOMPATIBLE` / `INSTALL_FAILED_VERSION_DOWNGRADE`. To test without deleting the installed app or its data, a temporary debug build used `applicationIdSuffix = ".waketest"` plus matching temporary `package_name` entries in `app/google-services.json`. Both were reverted afterwards.

A local 12 s H.264 `test.mp4` was seeded into the test package's `files/` and a `downloaded_episodes` row was inserted into `kurostream_offline.db` so the TV player could be opened offline without depending on external sources.

Observed with the fixed build playing in `TvAnimePlayerScreen`:

- `adb shell dumpsys window windows | grep KEEP_SCREEN_ON` → `fl=KEEP_SCREEN_ON LAYOUT_IN_SCREEN ...` on the `MainActivity` window.
- With `settings put system screen_off_timeout 30000` and `settings put secure screensaver_enabled 1`, after 45 s with no input the screen stayed ON and no Backdrop screensaver appeared.
- The unfixed installed release (`0.1.13`) showed no `KEEP_SCREEN_ON` and `mUserActivitySummary=0x4` (dream) while playing, but the exact screensaver-during-playback symptom could not be reproduced on this Shield at a 30 s timeout (it did appear on the detail screen). The flag remains the standard OS mechanism for suppressing screen-off/dream regardless of how media sessions are detected.

Cleanup performed: `screen_off_timeout=600000` and `screensaver_enabled=0` restored; `.waketest` package uninstalled; `/data/local/tmp` test artifacts removed; `applicationIdSuffix` and `google-services.json` reverted. Final `git status` shows only the two player files modified plus the new test file.

## Signing situation (important correction)

There is **no** release signing key inside the `animeKingdom` folder. A recursive search found only `debug.keystore` (SHA-256 `FE:52:60:91:04:E8:11:3C:89:EE:1A:C0:76:01:A5:0B:5B:69:A6:89:D8:DE:BB:55:C6:08:56:C3:7C:63:45:C8`) and the docs `odd/handoff/shield-signing-and-ota.md` / `odd/tasks/kurostream-signing-ota.md`. `local.properties` contains only `sdk.dir` and `xtream.*`; no `*.jks`, `*.b64`, or `signing.*` entry is present.

The release key used by `0.1.13` exists only in GitHub repository secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`), decoded by `.github/workflows/release.yml:72-82` into `app/release.jks` (alias `upload`). A private key cannot be recovered from the installed APK. Consequently this change is **not yet installed over the signed release app on the Shield**.

To install it over the existing release with data preserved, see Option A in `odd/handoff/shield-signing-and-ota.md`: copy `KEYSTORE_BASE64` from the GitHub web UI (Settings → Secrets and variables → Actions) into a local PowerShell variable, decode to `app/release.jks` (gitignored), configure `signing.storeFile=release.jks`, `signing.keyAlias=upload`, and the two passwords in gitignored `local.properties` (or pass `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` as env vars), then:

```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-21.0.12.1"
$env:ANDROID_HOME="C:\Users\xxspokiixx\AppData\Local\Android\Sdk"
./gradlew assembleRelease --no-configuration-cache
adb -s 192.168.100.30:5555 install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk
```

Avoid `local.properties` BOM issues by using environment variables for signing credentials. Do not put secret values in chat or commit them.

## Next steps

1. Commit the three files on a feature branch (not done; user has not requested a commit).
2. Provide the release keystore locally via the GitHub secret to build a signature-compatible release APK and install `-r` over `0.1.13` on the Shield.
3. Confirm in the app where the user originally saw the screensaver (normal timeout, e.g. 10 min) that it no longer appears during playback, including after pausing and resuming.
