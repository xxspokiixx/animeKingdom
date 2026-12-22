# Handoff: Shield TV verification and OTA-compatible signing

Date: 2026-12-22 · Repo: `xxspokiixx/animeKingdom` · Branch: `feat/ui-motion-refresh` (base `078fada`)

## Status

- UI motion refresh (5 interaction points) and signing/OTA infrastructure are implemented and committed on `feat/ui-motion-refresh`.
- Nvidia Shield `192.168.100.30:5555` (`SHIELD_Android_TV`, Android 11) is reachable over ADB. It currently runs KuroStream `0.1.12` (`versionCode=38`, signature `fc46862f`), which launches normally.
- The Shield build of the **new** UI cannot be installed over `0.1.12` yet because the local workspace only has `debug.keystore` (SHA-256 `FE:52:60:91:04:E8:11:3C:89:EE:1A:C0:76:01:A5:0B:5B:69:A6:89:D8:DE:BB:55:C6:08:56:C3:7C:63:45:C8`), whose certificate differs from the installed release (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

## Evidence that the release signing key exists in CI

`gh secret list --repo xxspokiixx/animeKingdom` shows `KEYSTORE_BASE64` (created 2026-12-08T19:32:25Z), `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_SERVICES_BASE64`. `.github/workflows/release.yml:72-82` fails when `KEYSTORE_BASE64` is empty and writes it to `app/release.jks` (alias `upload`, env `KEY_ALIAS=upload`), then builds release APKs with it. `v0.1.12` was published from that workflow, so its private key is in the GitHub secret — not in this repo and not recoverable from the APK. No `release.jks` file exists on this machine.

## Changes to apply

If you work in this checkout, switch to the branch:

```powershell
git fetch origin
git checkout feat/ui-motion-refresh
```

If you work in a different local copy of the project, create a patch from this repo and apply it there:

```powershell
# from C:\Users\xxspokiixx\Documents\GitHub\animeKingdom
git diff 078fada..feat/ui-motion-refresh > kurstream-ui-signing.patch
# in your working copy
git apply kurstream-ui-signing.patch
```

Commits on the branch:

| Commit | Scope |
| --- | --- |
| `5e94461` | S1-S5 UI motion refresh (tags, filters, player overlays, Xtream validation) |
| `af6a950`, `e309f79` | ODD delivery logs |
| `f1bb9cb` | Verifier corrections (TV scrim fade-out, TV filter collapse D-pad focus, live reduced motion) |
| `92d75e9` | Local signing fallback in `app/build.gradle.kts`, OTA debug-APK exclusion in `AppUpdateChecker.kt`, 3 Robolectric tests, README docs |
| `1eb463c` | ODD signing doc + evidence |
| `(pending)` | 4th OTA test for ABI-named debug APKs (already passing locally) |

Key files: `app/build.gradle.kts` (`signingConfigs.release`), `app/src/main/java/com/example/update/AppUpdateChecker.kt` (`selectAsset`), `README.md` ("Local signing for update-compatible builds"), `odd/tasks/kurstream-ui-motion-refresh.md`, `odd/tasks/kurostream-signing-ota.md`.

## Option A (recommended): use the existing CI release key

1. GitHub CLI and API cannot read secret values (`gh secret list` only shows names/dates). Open **Settings → Secrets and variables → Actions → `KEYSTORE_BASE64`** in the GitHub web UI, copy its value into a local PowerShell variable, and decode it into a gitignored file (do NOT paste the secret into chat or commit it):

```powershell
$out = "C:\Users\xxspokiixx\Documents\GitHub\animeKingdom\app\release.jks"
[IO.File]::WriteAllBytes($out, [Convert]::FromBase64String($env:KEYSTORE_BASE64))
```

   Alternatively save the base64 text to a temporary file outside the repo and run `base64 -d keystore.b64 > app/release.jks`. `*.jks` is already gitignored.

2. Add the matching credentials to gitignored `local.properties` (without spaces around `=`, ASCII):

```properties
signing.storeFile=release.jks
signing.storePassword=<STORE_PASSWORD secret>
signing.keyAlias=upload
signing.keyPassword=<KEY_PASSWORD secret>
```

   `signing.storeFile=release.jks` resolves relative to `app/`, matching `release.yml:81,129`. Environment variables still take precedence, so CI is unchanged.

3. Build and install on the Shield (versionCode must be higher than 38):

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.12.1"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleRelease "-PVERSION_CODE=39" "-PVERSION_NAME=0.1.13-ui-refresh"
adb -s 192.168.100.30:5555 install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk
adb -s 192.168.100.30:5555 shell monkey -p com.aistudio.kurostream.mwxkqt -c android.intent.category.LAUNCHER 1
```

   Shield (`darcy`) is `arm64-v8a`. Installing with `-r` preserves app data because the signing certificate matches `0.1.12`.

4. Verify future OTA: publish a newer GitHub Release from CI (same `KEYSTORE_BASE64`), then open the app on Shield and confirm the update dialog offers the ABI-specific `-release.apk` (never `-debug.apk`) and installs over the current build.

## Option B: rotate to a new canonical keystore

Generate a new `.jks`, store it locally, and replace `KEYSTORE_BASE64` / `STORE_PASSWORD` / `KEY_PASSWORD` in GitHub Secrets before publishing the next release. Devices currently on `0.1.12` will show `INSTALL_FAILED_UPDATE_INCOMPATIBLE` once and must uninstall/reinstall; after that, local and CI builds share the new key.

## Already verified

- `:app:compileDebugKotlin`, `:app:testDebugUnitTest` (70 tests, all passing including OTA asset-selection cases), `:app:assembleDebug` PASS.
- ADB install + UI smoke on SM-P610 tablet (tag → `Filters (1)` + `Clear`, dropdowns, player, no crash).
- Independent verification of TV focus/scrim/filter-collapse and signing/OTA diffs: PASS with no blockers.
- Shield reachable at `192.168.100.30:5555` and baseline `0.1.12` TV shell launches.

## Remaining

- Install the new build on Shield (Option A or B) and check TV D-pad motion, tag chips, filter collapse and player Back hint on hardware.
- Open the Xtream credentials dialog (hidden without `BuildConfig` credentials in this build).
