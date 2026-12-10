# Xtream per-device setup and experimental subrelease

Objective: let the user enable Experimental on their TV and phone without putting credentials in the public repo or published APKs.

## Specs

S1. User decision (verbatim): "primero la opcion 2 , y ademas la opcion 1, esta version sera un subrelease, sera una excepcion ya que es algo experimental, ayudame a aterrizar esta idea". Follow-up selection (verbatim): "Pre-release sin secretos (recomendado)".

S4. User report (verbatim): "en experimental , tanto como movies como series no cargan el streaming marcan error y no se ve nada. los de live si cargan bien." Acceptance: movie and series episodes resolve playable stream URLs; live remains unchanged.

S2. Acceptance: phone and TV have a settings screen to enter Xtream URL/user/password; values are encrypted at rest with Android Keystore; the Experimental chip appears when credentials exist locally or when the subrelease flag is on; the subrelease is a GitHub pre-release with no credentials embedded; the local `local.properties` + ADB path keeps working.

## Tasks

T6 [S4] route: inline | status: done | commit: pending | Fix VOD extension and series episode-ID stream URLs.
T1 [S1,S2] route: delegated (worker) | status: done | commit: 488decc | Encrypted config store + XtreamClient credential resolution + BuildConfig flag/dependency.
T2 [S1,S2] route: delegated (worker) | status: done | commit: 488decc | Settings dialog and chip gating on phone and TV.
T3 [S2] route: inline | status: done | commit: 488decc | Subrelease workflow dispatch and pre-release tagging.
T4 [S1,S2] route: inline | status: done | commit: 488decc | Build, tests, device verification, delivery.

## Log

L1. User asked how to promote the app with Experimental enabled to TV and phone; official v0.1.10 hides the chip because CI BuildConfig fields are empty. User chose in-app settings plus local ADB build, then chose a secret-free pre-release.

L10. Delivery (2026-12-10): PR #8 merged; stable `v0.1.12` published, then manual dispatch published pre-release `v0.1.13-exp1` with six APKs (`isPrerelease: true`, API latest stays `v0.1.12`). The fix is in the new pre-release; older exp builds remain available but do not include it.

L9. Device verification (2026-12-09, R52RC08JS2E): 66/66 tests, assembleDebug green. Movie detail opened a movie row and mpv logged `/movie/.../477479.mkv` with `video=playing`. After the series-slug fix, series detail opened S01E01 and mpv logged `/series/.../547728.mkv` with `video=playing`, no 404 and no "Unsupported Xtream episode". Live remains unchanged.

L8. Second series cause: the phone player reconstructs the episode slug as `"<animeId>-<episodeNumber>"`, so series reached the client as `xtream|series|2807-1` instead of an episode slug. Added `splitSeriesSlug` and `resolveSeriesEpisode`, which queries `get_series_info` and maps the number to the real episode id at play time. Movie playback was confirmed in logcat (`/movie/.../477479.mkv`, video playing) before this follow-up.

L7. Root cause and fix (2026-12-09): live streams worked because `/live/...ts` is correct. Movies failed because `get_vod_streams` returned an empty `extension` for the sample VOD and the client defaulted to `.mp4`; the real extension (`.mkv`) lives in `get_vod_info -> movie_data.container_extension`, verified by curl (`.mp4` → 404, `.mkv` → 206 video/x-matroska). Series failed because the client built `/series/{seriesId}/{season}/{episode}.{ext}`, but this provider serves `/series/{episodeId}.{ext}` (verified 206). `fetchEpisodeServers` now resolves the VOD extension at play time and `parseSeriesEpisodes` uses the episode id.

L6. Delivery (2026-12-09): PR #7 merged as `bbe6a67`. The first workflow attempt failed transiently at `:app:packageDebug`; a rerun published stable `v0.1.11`. Manual dispatch with `subrelease=true` then published pre-release `v0.1.12-exp1` with six APKs; `isPrerelease: true` and the API's `latest` remains `v0.1.11`. The pre-release contains no credentials; each device configures its own through Settings.

L5. Native review: `review assess` returned `high` / `review_due: true` because of shell source in `release.yml`. After `gentle-ai sync --agent opencode`, the user granted review consent and lineage `review-66b27055c1bf418c` entered `reviewing` with four lenses. The OpenCode Task relay refused every reviewer slot with `relay_unavailable`, and `review opencode-transport` also returned `relay_unavailable`. No native review verdict exists; this must be reported as unavailable, not PASS.

L4. Verification (2026-12-09, R52RC08JS2E): 65/65 tests and assembleDebug green. Compile fixes: `security-crypto:1.0.0` exposes `MasterKeys` (not `MasterKey`) and `EncryptedSharedPreferences.create(fileName, alias, context, ...)`; `KeyboardOptions` lives in `androidx.compose.foundation.text`. On device, Security Settings shows "Xtream Experimental", the dialog opens, Save persisted credentials (reopened dialog prefilled 21/10/10 characters), and the keyboard had to be dismissed before the Save button was tappable. `XP_SUBRELEASE` generated `true` with env true and `false` by default. No secret text was committed.

L3. Workflow: `release.yml` now accepts manual `workflow_dispatch` with input `subrelease`. When true it computes `${base}-expN`, bumps versionCode as `commitCount*10+N`, sets `XP_SUBRELEASE=true` for the build, and creates a GitHub **pre-release**. Ordinary merged PRs still create normal releases with unchanged version logic. No credentials are passed to the workflow.

L2. Contract: `XtreamConfigStore` exposes `bind(context)`, `load(): XtreamCredentials?`, `hasCredentials(): Boolean`, `save(url,user,password)` and `clear()`. Top-level helpers `hasXtreamCredentials(context: Context)` and `isXtreamVisible(context: Context)` live in the same file. `BuildConfig.XP_SUBRELEASE` defaults false and is set only by the subrelease workflow. `XtreamClient` prefers stored credentials and falls back to `BuildConfig.XTREAM_*`.
