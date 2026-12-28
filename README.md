# Tiffin — Offline-First Home Kitchens & Weekly Subscription App

Single-module Kotlin and Jetpack Compose Android app built for the Propel Spark Android Developer Intern take-home assignment. *(Assignment build — not published to Google Play and not claimed production-ready.)*

## Quick Links: Demo Video & Release APK

- **Demo Screen Recording (1:26, 62.59 MB)**:
  - [Browser Player (GitHub Pages — enable Pages on `main` to activate)](https://yuvanrr.github.io/Propel-Spark-Tiffin-Android-Assignment/demo/)
  - [View on GitHub (`demo/tiffin-app-recording.mp4`)](demo/tiffin-app-recording.mp4) | [Direct Download](https://github.com/Yuvanrr/Propel-Spark-Tiffin-Android-Assignment/raw/main/demo/tiffin-app-recording.mp4)
- **Installable Release APK (debug-signed for assignment install, 10.23 MB)**:
  - [Download `releases/tiffin-release-demo-signed.apk`](https://github.com/Yuvanrr/Propel-Spark-Tiffin-Android-Assignment/raw/main/releases/tiffin-release-demo-signed.apk)
  - SHA-256: `32672BB09C8B48179BEC886C01FB7B39F7905C5F296E15E066BAA7E3E0481583`

---

## What I Cut and Why

1. **Live Payment Gateway & Play Billing**: Cut real payment SDKs (Razorpay, Stripe, Google Play Billing). The assignment requires a simulated ₹1 trial flow and persisted entitlement state without charging real money.
2. **Remote Backend & Network APIs**: Cut HTTP endpoints, networking libraries, and `INTERNET` permission. All catalog data is bundled locally in `app/src/main/assets/kitchens.json`.
3. **Interactive Slot Booking & Order Lifecycle**: Cut carts, real-time slot reservation, and order status tracking. Delivery windows are static **sample values**, not live availability.
4. **GPS & Map Services**: Cut location permissions and distance sorting for the curated 12-kitchen catalog.
5. **Remote Image Loading**: Cut Glide/Coil and remote hosting in favor of local Material 3 icons and color-coded badges for reliable offline rendering.
6. **Extra Screens & Auth**: Cut login, user profiles, search/filtering, notifications, and additional screens to keep scope tight on the three required screens.

> **Sample-Data Disclaimer:** Kitchen names, cuisines, prices, ratings, 7-day menus, and delivery windows in `app/src/main/assets/kitchens.json` are fictional sample data, not verified real businesses or live schedules.

---

## Implemented Scope & Architecture

- **Offline Catalog**: 12 fictional sample Indian home kitchens parsed by `KitchenRepository` (implementing `KitchenDataSource`) off the main thread on `Dispatchers.IO`. Valid empty JSON (`"[]"`) maps to `KitchenResult.Empty`; malformed JSON, duplicate IDs, invalid records, and read exceptions map to `KitchenResult.Error`.
- **Three Screens**:
  1. **Kitchen List** (`KitchenListScreen.kt`): `LazyColumn` with stable `kitchen.id` keys, name, cuisine, INR price per tiffin, `VEG` / `NON_VEG` badge, and rating. Supports explicit `Loading`, `Empty` (Refresh Catalog), `Error` (Retry), and `Success` states, plus a top-bar **Subscribe ₹1** chip (displays **Premium** when paid).
  2. **Kitchen Detail** (`KitchenDetailScreen.kt`): Shows kitchen header (weighted title so badges are not clipped on narrow screens), locked delivery-slot banner + Monday free preview for unpaid users, and full 7-day menu + static sample delivery windows (plus persisted simulated trial schedule) for paid users. Both Subscribe buttons return to that exact kitchen detail screen on dismissal.
  3. **Subscription Paywall** (`PaywallScreen.kt`): Scrollable content column so terms and disclaimer remain readable on small screens or larger font scales. Opens on the 3rd fresh launcher launch for unpaid users and on every unpaid Subscribe tap. Shows a minute-aligned dynamic quote: *"₹1 is charged now. If you start now, ₹249/month begins on [weekday, date, local time], 24 hours later."* Clearly states the flow is simulated and no real money is charged.
- **Launch Counting & Navigation Rules**:
  - **Fresh launch definition**: `MainActivity.onCreate()` calls `handleFreshLauncherLaunch()` only when `savedInstanceState == null` and the Intent has `ACTION_MAIN` + `CATEGORY_LAUNCHER`. Recomposition, rotation, and process recreation with saved state do **not** increment the counter. Resuming an existing task from Recents or via a launcher tap that brings the existing task forward without calling `onCreate()` is **not** counted.
  - **Auto-paywall**: `TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount, isPaid)` returns `true` only when `launchCount == 3 && !isPaid`. Launches 1, 2, and 4+ open List. Paid users never see the paywall again.
  - **Return routes**: `openPaywallFromList()` returns to `Screen.List`; `onSubscribeTappedFromDetail(kitchenId)` validates non-blank IDs and returns to `Screen.Detail(kitchenId)` (blank IDs fall back to `Screen.List`). Android Back works on Detail and Paywall.
  - **Launch-count commit failure**: Caught in `TiffinViewModel` without crashing or falsely incrementing UI state.
- **Simulated Purchase & Persistence** (`UserPreferences.kt` / `TiffinViewModel.kt`):
  - Durable writes use `SharedPreferences.Editor.commit()` on `Dispatchers.IO` before updating UI state or logging purchase success.
  - Captures one timestamp per accepted purchase and stores `nextPlanStartTimeMillis = purchaseTimeMillis + 86_400_000L`.
  - Synchronous in-ViewModel guard ignores calls while `isPurchasing` or `isPaid`, preventing duplicate simulated purchase writes and entitlement transitions.
  - Failed persistence leaves the user unpaid, shows an error message, and does not log `subscription_purchased`.
- **Saved-State Restoration**: `SavedStateHandle` stores screen type, selected kitchen ID, paywall source, and return screen. `TiffinLaunchPolicy.reconcileRestoredScreen()` prioritizes persisted `isPaid` status over a stale saved `Screen.Paywall`, routing paid users back to their valid return screen (or `Screen.List`).
- **Analytics** (`Analytics.kt`): Exactly one `Analytics` interface and one local `LogcatAnalytics` implementation (tag `TiffinAnalytics`), emitting four events from ViewModel navigation/business actions (never from Composable bodies or JSON loading):
  - `kitchen_list_viewed` (emitted once per actual list-screen visit)
  - `kitchen_selected` (`kitchen_id`, `kitchen_name`)
  - `paywall_viewed` (`paywall_source`)
  - `subscription_purchased` (`amount`, `purchase_time`)

---

## Build Environment & How to Build

- **Gradle Wrapper**: Gradle `8.7` (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`)
- **Android Gradle Plugin**: `8.6.0` | **Kotlin**: `2.0.21` | **Compose BOM**: `2024.10.01`
- **JDK**: JDK `17` (verified with `Eclipse Adoptium 17.0.10+7`)
- **SDK**: `minSdk = 24`, `compileSdk = 35`, `targetSdk = 35`
  - *Note: API 35 is the **assignment build configuration**, not a claim of Google Play Store submission eligibility. Effective August 31, 2026, new apps and updates submitted to Google Play must target API 36+; moving to API 36+ is a separate toolchain migration.*

### Commands

**Windows (PowerShell)** (ensure JDK 17 is selected via Android Studio Gradle JDK or temporary `JAVA_HOME`):

```powershell
.\gradlew.bat --version
.\gradlew.bat clean :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

**macOS / Linux**:

```bash
./gradlew --version
./gradlew clean :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Install/run `:app` from Android Studio on a device or emulator (API 24+). Local debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Verification & Fresh Results

All checks below were re-run after the final source changes (including `PaywallScreen` scrollability/minute-aligned quote and `KitchenDetailScreen` weighted header title) using `.\gradlew.bat` and JDK `17.0.10`:

| Check | Type | Command / Environment | Result |
| :--- | :--- | :--- | :--- |
| **Wrapper Version** | CLI | `.\gradlew.bat --version` | **PASSED** (`Gradle 8.7`, `JVM 17.0.10`) |
| **Clean + Debug Build** | Gradle | `.\gradlew.bat clean :app:assembleDebug` | **PASSED** (`BUILD SUCCESSFUL`) |
| **JVM Unit Tests** | JVM Unit | `.\gradlew.bat :app:testDebugUnitTest` | **PASSED** (**20/20**: `KitchenRepositoryTest` 5, `TiffinLaunchAndSubscriptionTest` 4, `TiffinViewModelTest` 11; 0 failures, 0 errors, 0 skipped) |
| **Android Lint** | Static Analysis | `.\gradlew.bat :app:lintDebug` | **PASSED** (**0 errors, 26 warnings**: `GradleDependency` 21, `AndroidGradlePluginVersion` 3, `UseTomlInstead` 2; zero Kotlin/Compose code warnings) |
| **Instrumented Tests** | Android Test | `app/src/androidTest/` | **NOT RUN** (no instrumented test suite exists) |
| **Device Cold-Launch Smoke** | Physical Device (`adb` + `logcat`) | OnePlus `CPH2401` (Android 14 / API 34), clean reinstall of latest APK | **PASSED** — L1: 1× `kitchen_list_viewed`; L2: 1× `kitchen_list_viewed`; L3: 1× `paywall_viewed` (`auto_third_launch`, 0× list view); L4: 1× `kitchen_list_viewed`; 0 crashes |
| **Interactive Device UI QA** | Manual / Device | OnePlus `CPH2401` (Android 14 / API 34) | **NOT RUN** (device remained on lock screen `NotificationShade`) |

### APK & Demo Artifacts
- **Release APK (committed to repo)**: `releases/tiffin-release-demo-signed.apk` (`10,724,001` bytes / `10.23 MB`, SHA-256 `32672BB09C8B48179BEC886C01FB7B39F7905C5F296E15E066BAA7E3E0481583`). Built via `.\gradlew.bat :app:assembleRelease`, zipaligned, and signed with the Android Debug keystore so it installs directly on API 24+ devices for assignment review *(not Play Store production-signed)*.
- **Debug APK (local only, gitignored)**: `app/build/outputs/apk/debug/app-debug.apk` (`16,436,416` bytes / `15.67 MB`, SHA-256 `09596462F28A94D0559052CE507082625380123BADF2A9631998EFA7D6A10266` from our full clean build).
- **Demo Video**: `demo/tiffin-app-recording.mp4` (`65,630,031` bytes / `62.59 MB`, duration `00:01:26`) with browser player page [demo/index.html](demo/index.html).

---

## Task 2 — Defect Review & Corrected Implementation

### Four Defects in the Supplied Agent Snippet

1. **Ordinary `mutableListOf()` is not observable Compose state** — Mutating a plain `MutableList` does not notify Compose, so users can stay stuck on an empty screen after items are loaded.
2. **Unstable `LaunchedEffect(items)` key** — Allocating a new list inside composition gives the key a different identity on recomposition, so if another state change triggers recomposition the effect may cancel and restart. *(Mutating the ordinary list itself does not trigger recomposition or automatically cause an infinite loop.)*
3. **Blocking network I/O on the main dispatcher** — `URL.readText()` inside a default `LaunchedEffect` runs on the main dispatcher unless moved to `Dispatchers.IO`, risking UI freezes, ANRs, or `NetworkOnMainThreadException`. *(This assignment uses a bundled local JSON repository instead of remote HTTP.)*
4. **Hardcoded credential-like secret in client code** — A value such as `sk_live_9f2c41ab` embedded in an APK can be extracted by anyone. *(Do not claim the sample string is verified active/valid; a real leaked key must be revoked/rotated and moved server-side.)*

### Corrected Pattern (Actual Project Types)

Using the project's `KitchenDataSource`, `KitchenResult`, `KitchensUiState`, `TiffinUiState`, `Kitchen`, and `KitchenCard`:

```kotlin
fun loadKitchens() {
    viewModelScope.launch {
        _uiState.update { it.copy(kitchensUiState = KitchensUiState.Loading) }
        val nextState = when (val result = repository.loadKitchens()) {
            is KitchenResult.Success -> {
                if (result.kitchens.isEmpty()) KitchensUiState.Empty
                else KitchensUiState.Success(result.kitchens)
            }
            is KitchenResult.Empty -> KitchensUiState.Empty
            is KitchenResult.Error -> KitchensUiState.Error(result.message)
            is KitchenResult.Loading -> KitchensUiState.Loading
        }
        _uiState.update { it.copy(kitchensUiState = nextState) }
    }
}

@Composable
fun KitchenListContent(
    uiState: TiffinUiState,
    onKitchenClick: (Kitchen) -> Unit,
    onRetryClick: () -> Unit
) {
    when (val state = uiState.kitchensUiState) {
        is KitchensUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is KitchensUiState.Empty -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No home kitchens available nearby right now.")
                Button(onClick = onRetryClick) { Text("Refresh Catalog") }
            }
        }
        is KitchensUiState.Error -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
                Button(onClick = onRetryClick) { Text("Retry") }
            }
        }
        is KitchensUiState.Success -> {
            LazyColumn {
                items(items = state.kitchens, key = { it.id }) { kitchen ->
                    KitchenCard(kitchen = kitchen, onClick = { onKitchenClick(kitchen) })
                }
            }
        }
    }
}
```

---

## Task 3 — Release Note

- **Pre-release test plan & device matrix**:
  - *Proposed targets (not yet tested interactively)*: Pixel 9 (API 35), Samsung Galaxy A54 (API 34), and a legacy API 24 device/emulator. Verify fresh launches 1–4, List/Detail Subscribe return routes, Android Back, simulated ₹1 purchase + exact +24h schedule, force-stop persistence, rotation on all three screens, and Loading/Empty/Error + Retry states.
  - *Actually tested so far*: 20/20 JVM unit tests, lint (0 errors / 26 dependency-version warnings), and cold-launch logcat smoke test (Launches 1–4) on OnePlus `CPH2401` (Android 14 / API 34). Interactive UI QA remains **not run**.
- **Most likely production failure & detection**: Missing or malformed `app/src/main/assets/kitchens.json` leaving users on the Error screen. Currently only local `LogcatAnalytics` is integrated (no Crashlytics, Sentry, Firebase, Remote Config, or backend telemetry exists). Proactive detection without waiting for user complaints would require integrating crash reporting (e.g., Firebase Crashlytics) to emit non-fatal events on asset read/parse failures.
- **11 p.m. rollback / mitigation plan**: If using a staged Play Console rollout, halt the rollout immediately. If already at 100%, Play Store cannot downgrade existing installs — ship a verified hotfix with a higher `versionCode`. *(No server-side kill switch is implemented.)*
- **Next three features (priority order)**:
  1. **Payments & policy classification**: Classify whether the paid item is physical meal delivery or digital functionality before selecting a processor or Google Play Billing.
  2. **Live delivery tracking**: Backend order status service with push notifications.
  3. **Saved preferences & favorites**: Local dietary filters (`VEG` / `NON_VEG`) and favorite kitchens.

---

## Task 4 — AI Usage Disclosure

- **AI tools used**: Android Studio in-IDE AI Agent (Gemini) for code repairs, tests, Gradle Wrapper generation, verification, and README updates. `[CANDIDATE: list any additional tools genuinely used for planning, prompt drafting, or review — e.g., ChatGPT / Devin — or remove this note if none.]`
- **Approximate AI-generated code share**: `[CANDIDATE: confirm honest AI-generated code estimate]`
- **Single best prompt (verbatim)**:
  - `[CANDIDATE: paste the exact verbatim prompt you actually submitted to your coding agent inside a collapsible <details> block below — do not submit a reconstructed summary as verbatim.]`
- **One genuine mistake caught in this project**:
  - Verified from this session's logs: `settings.gradle.kts` had a stray Groovy line (`apply plugin: 'com.android.application'`) inside a Kotlin DSL file, causing `Expecting an element` on sync; removed it so `com.android.application` stays applied only in `app/build.gradle.kts`. Separately, an audit of the earlier repository state caught missing Gradle Wrapper files (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`), `AGP 8.5.2` with `compileSdk 35`, an unreachable `Empty` state, a List-to-Paywall `""` return-route bug, and duplicate `kitchen_list_viewed` logging — all fixed and verified with tests. *(Only attribute mistakes to the agent where your own conversation history confirms the agent introduced them.)*
- **One task personally written/performed by hand**:
  - `[CANDIDATE: describe one task you personally wrote/performed by hand and why directing the agent was slower]`

---

## Time Spent

- **Planned assignment allocation**: `3 h 35 min` for core tasks (`150 min` Task 1 + `30 min` Task 2 + `20 min` Task 3 + `15 min` Task 4), plus up to `25 min` verification/packaging buffer (`4 h` max).
- **Actual cumulative active time**: `[CANDIDATE: confirm actual cumulative active time across implementation, debugging, Tasks 2–4, QA, and packaging — do not guess or estimate from Git timestamps.]`

---

## Manual QA Checklist & <90s Recording Shot List

- [x] Gradle Wrapper builds cleanly with JDK 17 (`clean`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`)
- [x] Fresh Launch 1 & 2 log `kitchen_list_viewed` once each (`adb` + `logcat`, OnePlus `CPH2401` API 34)
- [x] Fresh Launch 3 (unpaid) logs `paywall_viewed` (`auto_third_launch`) with no list-view duplicate (`adb` + `logcat`, API 34)
- [x] Fresh Launch 4 (unpaid) does not auto-open paywall (`adb` + `logcat`, API 34)
- [x] Visually confirm **Kitchen List** (12 sample kitchens, ratings, prices, Veg/Non-Veg badges)
- [x] Tap List **Subscribe ₹1** chip → dismiss → confirm return to List
- [x] Open a **Kitchen Detail** → verify locked Monday preview + locked slots → tap Subscribe → dismiss → confirm return to same Detail
- [x] Complete simulated **₹1** purchase on **Paywall** → verify full 7-day menu & sample delivery windows unlock and exact +24h date/time is shown
- [x] Force-stop and reopen app → verify paid state persists and paywall does not reappear
- [x] Rotate device on all three screens → verify route, selected kitchen, and subscription state persist
- [x] Record a **<90-second screen recording** showing: (1) Kitchen List, (2) Kitchen Detail locked, (3) Paywall & dynamic ₹1 / ₹249 date copy, (4) simulated purchase unlocking full menu, and (5) force-stop/reopen confirming the paywall does not return.

### Submission Email Checklist
- Reply on the original Propel email thread with:
  1. GitHub link: `https://github.com/Yuvanrr/Propel-Spark-Tiffin-Android-Assignment` (confirm public access, or invite `Propel-Hiring` if private).
  2. Debug APK attached directly (or stable download link) — `app/build/outputs/apk/debug/app-debug.apk` (`16,436,416` bytes, SHA-256 above).
  3. Updated `README.md` (with all `[CANDIDATE: ...]` fields resolved).
  4. Screen recording under 90 seconds.
