# KuroStream UI motion refresh — 5 interaction points from Open UI

Branch: `feat/ui-motion-refresh` (from `main`) · Strategy: `ask-on-risk` · Runner: `./gradlew :app:testDebugUnitTest` (plus ADB check when a device is available)

## Specs

**S1 — Player controls overlay motion**
User request: "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?" — point 1: "Overlay / controls reveal: `AnimePlayerScreen.kt` / `TvAnimePlayerScreen.kt`: overlays ligados a `showControls`/`showOverlay` ... `guides/shots/1942/DESIGN.md` (Apple Music Player Controls Collapse), `guides/shots/2166/DESIGN.md` (Card Details Show/Hide) ... Umbral de drag, spring de cierre y cómo se desvanece el scrim sin romper el foco del video".
Acceptance: controls visibility changes animate (fade/slide + scrim alpha) instead of a hard cut; auto-hide after inactivity during playback; two-step Back and TV focus anchor (`tv_player_video_focus`, `LaunchedEffect(episodeSlug, showOverlay)`) keep working; reduced motion swaps visibility without travel; no regressions to MPVRX/Exo/WEB_EMBED engines or `testTag`s.

**S2 — Back / dismiss transition**
User request: "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?" — point 2: "Back de dos pasos (primero oculta controles, después sale del episodio) ... `guides/shots/1811/DESIGN.md` y `guides/shots/1443/DESIGN.md` (Pull Down to Close) ... Estado intermedio explícito, cancelación y animación de retorno"; agreed priority: "Cosmético, prioridad baja: el comportamiento ya está bien".
Acceptance: existing two-step Back in `AnimePlayerScreen.kt`, `TvDetailAndPlaybackScreens.kt` and `ManhwaReaderScreen.kt` is preserved; the controls-out transition uses the shared animated visibility from S1 and exposes a non-blocking hint on the intermediate step; reduced motion stays instant.

**S3 — Collapsible catalog filter panel**
User request: "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?" — point 3: "Panel de `Filters` colapsable (reemplazó 40+ chips) en catálogos anime/manhwa ... `guides/shots/1911/DESIGN.md` (JioHotstar Bottom Filter Tab), `guides/shots/2074/DESIGN.md` (Moods Pills Morph Expand) ... Pill que se expande con spring al activar filtros y se contrae al limpiar; crossfade del grid".
Acceptance: `CatalogFilterPanel.kt` phone and TV panels animate expansion/collapse; active-filter count and a Clear action are visible without opening the panel; all existing `testTag`s (`catalog_filters_toggle`, `catalog_filter_*`, `tv_catalog_filters_toggle`, `tv_catalog_filter_*`) stay; selection callbacks and `AnimeCatalogFilters` values are unchanged.

**S4 — Xtream credentials dialog feedback**
User request: "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?" — point 4: "`XtreamCredentialsDialog` (EncryptedSharedPreferences, validación de credenciales) ... `guides/shots/2186/DESIGN.md` (Plasma Referral Code Input), `guides/shots/2187/DESIGN.md` (error state animado) ... Feedback por carácter y estado de error sin bloquear el teclado"; constraint: "no loguear valores, no romper el `bind()` previo a load/save/clear".
Acceptance: per-field validation feedback appears only after the field is touched or Save is pressed; Save shows an animated error cue on invalid submit; `XtreamConfigStore.bind(context)` still runs before load/save/clear; credentials are never logged; existing `testTag`s and Save/Clear semantics are preserved.

**S5 — Functional Tags / chips on detail screens**
User request: "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?" — point 5: "Fila de `Tags` (hasta 8 chips) en detalle de anime ... `guides/shots/2202/DESIGN.md` (Bevel Personality Picker), `guides/shots/2129/DESIGN.md` (carousel de swipe) ... Comportamiento del carrusel: qué queda anclado, resistencia en el borde y settle"; agreed gap: "El único gap de producto real: hoy los chips son decorativos, no hacen nada en teléfono ni TV".
Acceptance: tags on `AnimeDetailScreen` (phone) and TV detail are actionable (select/filter action wired through existing navigation or ViewModel, no no-op `onClick = {}`); horizontal scroll with spring resistance and clear selected state; reduced motion disables lateral travel; existing `testTag`s and the 8-tag cap stay.

**Shared constraints**: no new Gradle dependencies, no telemetry or analytics, no copying of Open UI media/assets (repo has no license), reduced-motion and D-pad/keyboard paths for every changed interaction, preserve existing `testTag`s and ViewModel/scraper contracts.

## Tasks

- T1 · S1-S2 · inline · Player overlay animated visibility, auto-hide and back hint — commit: 5e94461
- T2 · S3 · inline · Animated collapsible filter panel + active/collapse action — commit: 5e94461
- T3 · S4 · inline · Progressive validation and animated error cue in XtreamCredentialsDialog — commit: 5e94461
- T4 · S5 · inline · Actionable Tags row (phone + TV) — commit: 5e94461
- T5 · S1-S5 · inline · Full unit suite + ADB smoke on tablet — commit: 5e94461 (verification only, no new test files)

Forecast: ~350-450 authored changed lines (code + tests), matching the default `ask-on-risk` strategy; no publish/push/PR without explicit user decision.

## Log

L1 (2026-12-22): "podemos aplicar los 5 puntos mencionados y lo que se puede aprovechar para una version nueva de kurstream?"
L2 (2026-12-22): user chose "Implementar en rama nueva (Recommended)" — create `feat/ui-motion-refresh` from `main` and apply the 5 points in priority order: Tags funcionales → filtros animados + limpiar → overlay fade/auto-hide → validación progresiva de Xtream → back animado.

L3 (2026-12-22): Delivery evidence for 5e94461 — `:app:compileDebugKotlin` PASS, `:app:testDebugUnitTest` PASS, `:app:assembleDebug` PASS (`-PVERSION_CODE=39`), ADB install + launch on SM-P610 tablet PASS with no app crash. Live UI verified: tapping "Acción" tag on `AnimeDetailScreen` navigated back to feed with `Filters (1)` + `Clear`; `Clear` restored `Filters`; expanding `Filters` showed Category/Genre/Sort dropdowns; opening `AnimePlayerScreen` showed `Fullscreen` control with no crash. Not verified on Android TV: installed release APK (versionCode 38) has a different signing key than the local debug build (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), so uninstall would be required; TV focus/scrim/Back hint remain unverified on hardware. S4 Xtream dialog could not be opened because Experimental is hidden without local BuildConfig credentials. Touch Back on tablet exits player immediately (pre-existing behavior: the two-step Back handler is attached to the focused video viewport, used by TV/D-pad).

L4 (2026-12-22): Independent verifier (item 6 TV focus) PASS on player focus/Back hint and no telemetry/deps; reported S1 scrim fade-out unobservable (Box removed by `if (showOverlay)`), TV catalog `AnimatedOverlay` keeping focusable `TvPillButton`s composed for 220 ms on collapse, and `rememberReducedMotion` caching the system flag. Correction batch `f1bb9cb`: TV scrim is now its own non-focusable `AnimatedOverlay` with fade-in/out; TV catalog panel uses `AnimatedVisibility` with instant fade-out so collapsed chips leave composition immediately; `rememberReducedMotion` reads `Settings.Global` live. Re-verified `:app:testDebugUnitTest` PASS and `:app:assembleDebug` PASS + tablet install/launch with no app crash; S5 tag row uses platform overscroll spring and user-driven scrolling (no animation to disable for reduced motion).
