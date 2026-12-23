# Release signing policy (in-app OTA compatibility)

Every release APK of `com.aistudio.kurostream.mwxkqt` **must** be signed with the
single canonical upload certificate. Android refuses to install an update whose
signing certificate differs from the installed app
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), which breaks updates started from the
app's built-in updater (`AppUpdateChecker`) as well as `adb install -r`.

## Canonical certificate

| Field | Value |
| --- | --- |
| Certificate DN | `CN=KuroStream, O=KuroStream, C=MX` |
| SHA-256 (apksigner) | `ad73c0ebe4a44576e7ad69c96229e315ff421c839c0426ec51f0bdb684f95f70` |
| SHA-1 / Android signature | `6c7698a414bbdf6cb647875f83640270d76d945d` (`fc46862f`) |
| Keystore alias | `upload` |
| Keystore location (CI) | GitHub repository secret `KEYSTORE_BASE64`, decoded to `app/release.jks` |
| Passwords (CI) | GitHub repository secrets `STORE_PASSWORD`, `KEY_PASSWORD` |

Verified on the installed `0.1.13` (`versionCode=47`) release and in the
`Verify OTA signing compatibility` step of `.github/workflows/release.yml`.

`debug.keystore` in this repository (SHA-256
`FE:52:60:91:04:E8:11:3C:89:EE:1A:C0:76:01:A5:0B:5B:69:A6:89:D8:DE:BB:55:C6:08:56:C3:7C:63:45:C8`)
is **not** the release key. Debug APKs can never update a release install.

## How the signature is protected

1. `.github/workflows/release.yml` decodes `KEYSTORE_BASE64` into `app/release.jks`,
   signs all release APKs with `KEY_ALIAS=upload`, and then checks every
   `artifacts/*-release.apk` with `apksigner verify --print-certs`. The workflow
   fails if the certificate SHA-256 differs from `ad73c0eb…`, so CI cannot
   publish an OTA-incompatible release.
2. `app/build.gradle.kts` registers `verifyReleaseSigningCertificate`, wired into
   every `assemble*Release` / `bundle*Release` task. Before signing, it runs
   `keytool -list -v` against the configured release keystore and fails the build
   unless its SHA-256 fingerprint matches `ad73c0eb…`. A local build with a
   freshly generated or debug keystore cannot silently produce a differently
   signed release APK.
3. `AppUpdateChecker.selectAsset` ignores assets whose names contain `debug` and
   prefers the ABI-specific `-release.apk` (universal release APK as fallback).

## Building and installing a release locally

The private key is **not** in this repository and cannot be extracted from an
installed APK. To sign locally with the same key, read `KEYSTORE_BASE64` from
GitHub (Settings → Secrets and variables → Actions) in a browser, keep it in a
shell variable, and decode it into the gitignored `app/release.jks`:

```powershell
[IO.File]::WriteAllBytes("app\release.jks", [Convert]::FromBase64String($env:KEYSTORE_BASE64))
```

Configure the matching credentials via environment variables (preferred; avoids
`local.properties` BOM issues) or gitignored `local.properties`:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.12.1"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:KEYSTORE_PATH = "$PWD\app\release.jks"
$env:STORE_PASSWORD = "<from GitHub secrets>"
$env:KEY_ALIAS = "upload"
$env:KEY_PASSWORD = "<from GitHub secrets>"
.\gradlew.bat :app:assembleRelease "-PVERSION_CODE=48" --no-configuration-cache
adb -s 192.168.100.30:5555 install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk
```

Equivalent `local.properties` keys: `signing.storeFile=release.jks`,
`signing.storePassword`, `signing.keyAlias=upload`, `signing.keyPassword`.
Environment variables take precedence over `local.properties`.

Never paste secret values into chat, commit them, or store `app/release.jks` in
git (`*.jks`, `local.properties`, `google-services.json`, `.env` are gitignored).

## Checking an APK before shipping it

```powershell
$apksigner = "$env:LOCALAPPDATA\Android\Sdk\build-tools\37.0.0\apksigner.bat"
& $apksigner verify --print-certs <path-to-apk.apk>
# Expect: certificate SHA-256 digest: ad73c0ebe4a44576e7ad69c96229e315ff421c839c0426ec51f0bdb684f95f70
```

On a device: `adb shell dumpsys package com.aistudio.kurostream.mwxkqt | Select-String signatures`
should show `fc46862f` (the v1 signature of the same certificate).

If the fingerprint differs, **do not publish or install it over an existing
release**. Either restore the CI keystore from `KEYSTORE_BASE64`, or deliberately
rotate keys in all three GitHub secrets at once and tell users that a one-time
uninstall/reinstall is required because their existing data cannot be migrated
across signatures.

## Rules of thumb

- Never run `keytool -genkeypair` to create a new release key while `KEYSTORE_BASE64` exists.
- Never mix `-debug.apk` into a GitHub Release for OTA: the updater ignores it,
  and installing it manually breaks updates.
- Never change `KEYSTORE_BASE64`, `STORE_PASSWORD`, or `KEY_PASSWORD` without
  accepting a one-time `INSTALL_FAILED_UPDATE_INCOMPATIBLE` on all installed devices.
- `verifyReleaseSigningCertificate` and the CI apksigner check must stay in place;
  they are the guardrails that keep local and published builds update-compatible.
