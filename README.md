# Tiffin — Offline-First Home Kitchens & Weekly Subscription App

Single-module Kotlin / Jetpack Compose Android app built for the Propel Spark Android Developer Intern take-home assignment.

---

## What I Cut and Why

To stay within the assignment scope and keep the offline app reliable:

1. **Live Payment Gateway & Play Billing**: Cut real payment SDKs (Razorpay, Stripe, Google Play Billing). The assignment requires a simulated ₹1 trial flow and persisted entitlement state without charging real money.
2. **Remote Backend & Network APIs**: Cut HTTP endpoints, networking libraries, and `INTERNET` permission. All kitchen catalog data is bundled locally in `app/src/main/assets/kitchens.json`.
3. **Interactive Booking & Order Lifecycle**: Cut carts, real-time slot reservation, and order tracking. Delivery windows are static **sample values**, not live availability.
4. **GPS & Map Services**: Cut location permissions and distance sorting for the curated 12-kitchen sample catalog.
5. **Remote Image Loading**: Cut Glide/Coil and remote hosting in favor of local Material 3 icons and color-coded badges for 100% offline reliability.

> **Sample Data Notice:** Kitchen names, prices, ratings, 7-day menus, and delivery windows in `assets/kitchens.json` are fictional sample data, not verified real businesses or live schedules.

---

## Project Overview & Implemented Features

- **12-Kitchen Offline Catalog**: Fictional sample Indian home kitchens in `app/src/main/assets/kitchens.json` with cuisine, INR price per tiffin, `VEG` / `NON_VEG` food type, 0–5 rating, 7-day menu entries, and sample delivery windows.
- **Three Core Screens**:
  1. **Kitchen List** (`KitchenListScreen.kt`): `LazyColumn` with stable `kitchen.id` keys, explicit `Loading`, `Empty`, `Error` (with Retry), and `Success` states, plus a top-bar **Subscribe ₹1** chip (switches to **Premium** when paid).
  2. **Kitchen Detail** (`KitchenDetailScreen.kt`): Shows header details, Monday free preview + locked card for unpaid users, and full 7-day menu + sample delivery windows (plus persisted simulated trial schedule) for paid users. Both Subscribe buttons return to that exact kitchen detail screen on dismissal.
  3. **Subscription Paywall** (`PaywallScreen.kt`): Opens automatically on the 3rd fresh launcher launch for unpaid users or on any unpaid Subscribe tap (from List or Detail). Displays a live-refreshed quote while open: `"₹1 is charged now. If you start now, ₹249/month begins on [weekday, date, local time], 24 hours later."` Includes a clear disclaimer that the purchase is simulated and no money is charged.
- **Explicit Navigation & Return Routes**: `openPaywallFromList()` returns to `Screen.List`; `onSubscribeTappedFromDetail(kitchenId)` validates a non-blank ID and returns to `Screen.Detail(kitchenId)` (blank IDs fall back safely to `Screen.List`).
- **Durable Persistence (`UserPreferences.kt`)**: Uses `SharedPreferences.Editor.commit()` on `Dispatchers.IO` before updating UI state for both launch count and simulated purchase entitlement (`is_paid`, `purchase_time_millis`, `next_plan_start_time_millis = purchase_time_millis + 86_400_000L`).
- **Idempotent Simulated Purchase (`TiffinViewModel.kt`)**: Guards synchronously against in-flight purchases and already-paid states, captures one timestamp per accepted tap, prevents duplicate simulated purchase writes/entitlement transitions, and leaves the user unpaid with an error message (without logging `subscription_purchased`) if persistence fails.
- **State Restoration (`SavedStateHandle`)**: Persists current screen, selected kitchen ID, paywall source, and return destination. On restoration, `TiffinLaunchPolicy.reconcileRestoredScreen()` gives persisted `isPaid` status precedence over a stale saved `Screen.Paywall`, routing paid users back to their valid return screen (or `Screen.List`). *(Note: Runtime visual verification of process-death recreation on a device has not yet been performed.)*
- **Analytics (`Analytics.kt`)**: Single `Analytics` interface with one `LogcatAnalytics` implementation (tag `TiffinAnalytics`) emitting 4 event types from ViewModel navigation/business paths (not Composable bodies):
  - `kitchen_list_viewed` (deduplicated to once per actual list-screen visit; never fired by JSON loading)
  - `kitchen_selected`
  - `paywall_viewed` (with `paywall_source`)
  - `subscription_purchased` (with `amount`, `purchase_time`)

---

## Architecture & Technology Stack

- **Language**: Kotlin `2.0.21`
- **UI**: Jetpack Compose (Material 3, Compose BOM `2024.10.01`)
- **Architecture**: Single-module MVVM (`StateFlow` + `SavedStateHandle`), with lightweight `KitchenDataSource` and `UserPreferencesStore` interfaces for JVM unit testing.
- **Gradle Wrapper**: Gradle `8.7` (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`)
- **Android Gradle Plugin**: `8.6.0` (updated from `8.5.2` for API 35 compatibility)
- **Build JDK**: JDK `17`
- **Minimum SDK**: `24` (Android 7.0)
- **Compile / Target SDK**: `35` (Android 15)
  - *Note: API 35 is the **assignment build configuration** only, not a claim of Google Play Store submission eligibility. Effective August 31, 2026, new apps and app updates submitted to Google Play must target API 36+; moving to API 36+ should be handled as a separate toolchain migration.*

---

## Launch Counting & Subscription Rules

- **Definition of "Fresh Launch"**: `MainActivity.onCreate()` calls `handleFreshLauncherLaunch()` only when `savedInstanceState == null` and the Intent has `ACTION_MAIN` + `CATEGORY_LAUNCHER`. Recomposition, configuration changes (rotation), and process recreation with saved state do **not** increment the counter. Resuming an existing task from Recents or via a launcher tap when Android brings the existing task forward without calling `onCreate()` is **not** counted as a fresh launch.
- **Auto-Paywall Policy (`TiffinLaunchPolicy.shouldAutoShowPaywall`)**: Opens the paywall automatically only when `launchCount == 3 && !isPaid`. Launches 1, 2, and 4+ go to the Kitchen List; paid users never see the paywall again (auto-triggered or via navigation).
- **Failure Handling**: If `incrementLaunchCount()` fails to commit, the error is caught without crashing and the UI retains the previous persisted count.

---

## Task 2 — Defective Code Review & Correction

### Four Identified Defects

1. **`mutableListOf()` is not observable Compose state**: Mutating a plain `MutableList` does not notify the Compose runtime, so the UI will not recompose when items are added.
2. **Unstable `LaunchedEffect(items)` key**: Creating a new list instance during composition gives the key a new identity on each recomposition, so the effect may cancel and restart whenever recomposition occurs. *(The new list object itself does not independently trigger recomposition or an infinite loop.)*
3. **Main-thread blocking I/O**: Calling `URL.readText()` inside a default `LaunchedEffect` runs on the main dispatcher unless moved to `Dispatchers.IO`; blocking I/O can freeze the UI thread, trigger an ANR, or throw `NetworkOnMainThreadException`.
4. **Hardcoded credential-looking secret**: Embedding a string such as `sk_live_9f2c41ab` in client code exposes it in the APK. *(Do not treat it as verified active/valid, and never ship secrets in client binaries.)*

### Corrected Pattern (Matching Actual Project APIs)

```kotlin
// Uses actual repository/ViewModel/state types from com.propel.tiffin:
// KitchenDataSource, KitchenResult, KitchensUiState, TiffinViewModel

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

## Task 3 — Production Release Note

### 1. Proposed Manual Device Matrix (Test Plan)
- **Proposed Targets**: Pixel 9 (API 35), Samsung A54 (API 34), and an API 24 device/emulator.
- **Critical Flows**:
  - Verify fresh launches 1, 2, 3 (auto-paywall), and 4 (no repeat auto-paywall).
  - Verify List **Subscribe ₹1** chip dismissal returns to List, and Detail Subscribe dismissal returns to the same Detail.
  - Verify simulated ₹1 purchase persists across force-stop/reopen and displays the exact named date/time 24 hours later.
  - Verify rotation on all three screens and process recreation while paid.
  - Verify Loading, Empty, Error + Retry UI states.

### 2. Tests Actually Performed
- See **Verification & Test Results** and **Manual QA Checklist** below. No Firebase/Play Console/Crashlytics tests were run because those services are not integrated in this app.

### 3. Likeliest Production Failure & Future Monitoring
- **Risk**: Missing or malformed `kitchens.json` asset leaving users on the Error screen.
- **Currently Integrated**: `LogcatAnalytics` only (no Crashlytics, Sentry, Remote Config, server-side flag, or backend exists in this repo).
- **To Add Before Production**: Integrate crash reporting (e.g., Firebase Crashlytics) and emit non-fatal events for JSON parsing / asset-load exceptions.

### 4. Rollback & Mitigation Plan
- If shipping on Google Play with a staged rollout, halt the rollout immediately upon spike detection.
- For a fully rolled-out version, Android does not allow downgrading existing installs; ship a verified hotfix with a higher `versionCode`. *(No server-side kill switch is implemented.)*

### 5. Next Three Features (Priority Order)
1. **Payments & Policy Classification**: Classify physical meal delivery vs. digital features under Google Play Payments policy and integrate an approved processor.
2. **Real-Time Delivery Tracking**: Backend order state + push notifications for live tiffin status.
3. **User Profiles & Favorites**: Saved dietary filters (Veg/Non-Veg) and favorite home kitchens.

---

## Task 4 — AI Usage Disclosure

- **AI Tool Used**: Android Studio in-IDE AI Agent (Gemini).
- **Approximate Share of Code**: `[CANDIDATE ACTION REQUIRED: confirm your honest estimate of AI-generated vs. manually written code before submitting.]`
- **Best Prompt (Verbatim)**:
  - `[CANDIDATE ACTION REQUIRED: paste your exact best prompt verbatim from your actual agent conversation log before submitting. Do not submit a reconstructed summary as verbatim.]`
- **Genuine Observed Mistakes & Fixes**:
  - `settings.gradle.kts` contained a stray Groovy line (`apply plugin: 'com.android.application'`) inside a Kotlin DSL file, causing `Expecting an element` during sync. **Fix**: Removed the stray line; `com.android.application` remains applied in `app/build.gradle.kts`.
  - Earlier repo/README state omitted Gradle Wrapper scripts (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`), referenced `build.gradle.kts` instead of `app/build.gradle.kts` for `org.json`, and had a `kitchen_list_viewed` duplicate-log bug plus a List-to-Paywall return-route bug (`""` kitchen ID). **Fix**: Generated official Gradle 8.7 wrapper scripts, updated AGP to `8.6.0`, fixed the bugs, and added `TiffinViewModelTest`.
  - Running Gradle 8.7 with JDK 25 fails as an incompatible Gradle JVM. **Fix**: Run builds with JDK 17.
- **Handled Manually by Candidate**:
  - `[CANDIDATE ACTION REQUIRED: list only actions you personally performed (e.g., final device QA, screen recording, verifying prompt history). Do not attribute AI-agent edits to manual work.]`

---

## Verification & Test Results

Verified using the checked-in Gradle Wrapper (`.\gradlew.bat`) and JDK `17.0.10` (`Eclipse Adoptium 17.0.10+7`), Gradle `8.7`, AGP `8.6.0`:

| Category | Command / Target | Result |
| :--- | :--- | :--- |
| **Wrapper Version** | `.\gradlew.bat --version` | **PASSED** (`Gradle 8.7`, `JVM 17.0.10`) |
| **Clean + Debug Build** | `.\gradlew.bat clean :app:assembleDebug` | **PASSED** (`app/build/outputs/apk/debug/app-debug.apk`, `16,436,416` bytes / `15.67 MB`) |
| **Unit Tests** | `.\gradlew.bat :app:testDebugUnitTest` | **PASSED** (**20/20**: `KitchenRepositoryTest` 5, `TiffinLaunchAndSubscriptionTest` 4, `TiffinViewModelTest` 11; 0 failures, 0 errors, 0 skipped) |
| **Android Lint** | `.\gradlew.bat :app:lintDebug` | **PASSED** (0 errors, 26 warnings; `app/build/reports/lint-results-debug.html`) |
| **Device Cold-Launch Smoke** | OnePlus CPH2401 (Android 14 / API 34), clean reinstall + Launches 1–4 via `adb` + `logcat` | **PARTIAL** — Launch 1: 1× `kitchen_list_viewed`; Launch 2: 1× `kitchen_list_viewed`; Launch 3: 1× `paywall_viewed` (`auto_third_launch`, 0× list view); Launch 4: 1× `kitchen_list_viewed`; 0 crashes. |
| **Interactive Device UI QA** | Visual taps, purchase persistence across force-stop, rotation, empty/error UI, <90s screen recording | **NOT RUN** (Connected device was on the lock screen during automated verification) |

> **APK Availability:** `app/build/outputs/apk/debug/app-debug.apk` is excluded by `.gitignore` and is **not** downloadable from GitHub. Attach it directly to the submission email thread or share a stable download link.

---

## Manual QA Checklist

- [x] Gradle Wrapper builds cleanly with JDK 17 (`clean`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`)
- [x] Fresh Launch 1 & 2 log `kitchen_list_viewed` exactly once (`adb` + `logcat`, API 34)
- [x] Fresh Launch 3 (unpaid) triggers `paywall_viewed` (`auto_third_launch`) with no duplicate `kitchen_list_viewed` (`adb` + `logcat`, API 34)
- [x] Fresh Launch 4 (unpaid) does not auto-open paywall (`adb` + `logcat`, API 34)
- [ ] Visually confirm List screen (12 kitchens), Detail screen (locked Monday preview + Subscribe), and Paywall screen (live ₹1 / ₹249 date copy)
- [ ] Tap List **Subscribe ₹1** chip → dismiss → verify return to List
- [ ] Tap Detail Subscribe (bottom bar & locked card) → dismiss → verify return to same Kitchen Detail
- [ ] Complete simulated ₹1 purchase → verify menu & delivery slots unlock and persisted date/time is exact +24h
- [ ] Force-stop and reopen app → verify paid state persists and paywall does not return
- [ ] Rotate device on all three screens → verify state is retained
- [ ] Record <90-second screen recording showing all three screens and paywall not returning after purchase

---

## How to Build and Run

1. Open the repository root (containing `settings.gradle.kts`) in Android Studio.
2. Ensure **JDK 17** is selected under *Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK* (or set `JAVA_HOME` temporarily in your shell).
3. Build and test using the checked-in Gradle Wrapper:
   - **Windows (PowerShell)**:
     ```powershell
     .\gradlew.bat --version
     .\gradlew.bat clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
     ```
   - **macOS / Linux**:
     ```bash
     ./gradlew --version
     ./gradlew clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
     ```
4. Install/run `:app` on an Android device or emulator (API 24+). Local debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.
