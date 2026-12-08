# Namao Codebase Audit Report

## Scope & Runtime Notes
This repository is a native **Android Kotlin + Jetpack Compose** Gradle project (`com.example` / `applicationId = com.aistudio.namao.dlmgrx`). There is no Flutter (`lib/`) or Rust (`rust/`) module; the multi-connection segmented download engine, media extractor, and MediaMuxer pipeline live in Kotlin under `app/src/main/java/com/example/service/`.

---

## 1. Why Public Links Incorrectly Triggered Cookie Prompts & Failed Extraction

1. **`MediaExtractorService.kt:445-454` (False login detection on public pages)**
   - `extractGenericHtml` checked `html.contains("login", ignoreCase = true) && (html.contains("password") || html.contains("Sign in"))` whenever no `<video>`/`og:video` tag was found. Almost all public websites (TikTok, Instagram, YouTube, X) include "Log in" or "Sign in" links in their page header, causing public links to fail with `"This page appears to require login"` (`suggestsCookies = true`).
2. **`MediaExtractorService.kt:647-652` (HTTP 403 blindly mapped to cookie prompt)**
   - `fetchText()` treated every `401` and `403` as `suggestsCookies = true`, even when a public CDN or site blocked bare OkHttp headers (`Accept`, `Accept-Language`, `Referer`) or rate-limited a bot check.
3. **`MediaExtractorService.kt:89-98` (Missing TikTok, Instagram, and Profile/Playlist Extractors)**
   - There was no dedicated extractor for TikTok videos or TikTok user profiles (e.g., `https://www.tiktok.com/@lv_adnar`), Instagram public reels/posts, or playlist/profile `entries[]`.
   - Profile URLs and playlist URLs returned zero `formats[]`, throwing an error instead of displaying a **Profile / Playlist Videos Picker**.
4. **`MediaExtractorService.kt:122-225` (YouTube public extraction reliability)**
   - `extractYouTube` only scraped HTML `ytInitialPlayerResponse` (which often omits direct `url` fields in favor of `signatureCipher` or bot-check challenges) and immediately threw `suggestsCookies = true` instead of querying YouTube's public InnerTube Android/iOS player clients first without cookies.
5. **Strict Public-First Policy missing (`MediaExtractorService.kt:36-38`, `CookieRepository.kt`)**
   - Cookies were always attached whenever any signed-in entry matched the domain, without a "Public-first, cookies only if enabled or verified auth failure" rule or a **View Raw Error** toggle.

---

## 2. Why Downloads Failed to Start or Stalled

1. **`DownloadForegroundService.kt:52-75` + `DownloadCoordinator.kt:130-137` (Race condition stopping ForegroundService immediately)**
   - `scheduleQueue()` launched `startItemJob()` asynchronously while `queuedItems` still had `state = "queued"`.
   - `DownloadForegroundService.onStartCommand()` immediately collected `downloadsFlow`, checked `running = list.filter { DownloadState.fromKey(it.state).isRunning }` (which excluded `QUEUED`), saw `running.isEmpty() == true`, and called `stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()` before the coroutine even switched the item to `DOWNLOADING`.
2. **`SegmentedDownloadEngine.kt:233-260` (403/416 failures on segmented Range requests)**
   - If a CDN returned HTTP `403` or `416` on `Range: bytes=start-end` (or rejected `HEAD` / changed `Content-Length`), `downloadSegmented()` threw directly without falling back to 1-connection `downloadSingleStream()`.
3. **`DownloadCoordinator.kt:108-109` (Missing `Referer` / mobile headers on downloaded streams)**
   - Video CDNs (TikTok, Vimeo, Reddit, YouTube) often require `User-Agent` + `Referer` headers when fetching the stream bytes, not only during metadata extraction.

---

## 3. UI & Motion Defects Found

1. **Floating Bottom Tab Bar Overlapping Content (`HomeScreen.kt`, `DownloadsScreen.kt`, `SettingsScreen.kt`, `InfoScreen.kt`, `MainActivity.kt`)**
   - Screens hardcoded `bottom = 112.dp` without accounting for `WindowInsets.navigationBars`, causing the floating pill bar to cover the bottom items (`Speed limit`, `Developer Info`, `Contact`) on devices with gesture/3-button navigation bars.
   - Scroll direction detection used per-screen `snapshotFlow` on `LazyListState` instead of a reliable `NestedScrollConnection` at the `MainActivity` shell, and had no protective bottom gradient scrim.
2. **Broken/Dated Sliders (`SettingsScreen.kt:200-237`)**
   - Standard `Slider` with `steps = 14` rendered cramped tick dots across the whole track and a thin line thumb. Needs an expressive Material 3 pill slider (`16.dp` capsule track, `4.dp x 28.dp` vertical pill thumb with gap, step dots on inactive track only, and haptic ticks).
3. **Wrong Icons, Cramped Segmented Buttons, and Harsh Card Borders**
   - `SettingsScreen.kt:336`: `Replay welcome guide` used `Icons.Outlined.Palette` instead of `Icons.Outlined.Explore` / `Icons.Outlined.AutoAwesome`.
   - `SingleChoiceSegmentedButtonRow` in `SettingsScreen` & `DownloadsScreen` clipped/crowded labels like `Active (0)` against borders; needs a borderless spring-animated M3 tonal pill switcher.
   - Cards across `HomeScreen`, `DownloadsScreen`, `SettingsScreen`, `InfoScreen`, `AccountsScreen`, `TelegramScreen` used `BorderStroke(1.dp, ...)` boxes instead of clean borderless M3 tonal surface elevation (`surfaceContainerLow` / `surfaceContainer`).
4. **Home Screen Giant Empty Box, Plain "AA" Info Avatar, and Stiff Animations**
   - `HomeScreen.kt:299-325` rendered a giant empty placeholder card even as the primary landing view.
   - `InfoScreen.kt:142` rendered a plain `"AA"` circle instead of a bundled portrait asset, and displayed all 19 skill chips in a flat ungrouped wall.
   - Missing reusable spring physics (`NamaoMotion.kt`), `bounceClick` micro-interactions with haptics, staggered list entrance animations, and animated tab indicator stretch/badge bounce.
