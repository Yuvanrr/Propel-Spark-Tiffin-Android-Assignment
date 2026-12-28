# Tiffin — Offline-First Home Kitchens & Weekly Subscription App

## What I cut and why

In accordance with the 150-minute development assessment window and product specification, scope boundaries were cut deliberately to prioritize shipping a solid, stable core application:

1. **Live Payment Gateway & Production Billing**:
   - **Cut**: Integration of real payment SDKs (e.g., Razorpay, Stripe, Google Play Billing).
   - **Why**: The assignment requires a simulated ₹1 trial purchase to demonstrate state persistence and UI logic without actual financial transactions. Selecting a real processor would require classifying the SKU under Google’s Payments policy (distinguishing physical food delivery from digital features).
2. **Remote Backend & Network APIs**:
   - **Cut**: HTTP REST endpoints and network-level error handling.
   - **Why**: Hard requirements specify an offline-first app using a local JSON asset. This eliminates network latency, external API dependency risks, and the need for Internet permissions.
3. **Interactive Slot Booking & Order Lifecycle**:
   - **Cut**: Real-time slot reservation, cart management, and order status tracking.
   - **Why**: Delivery windows are implemented as static sample data to showcase premium value. Full transactional logic was omitted to avoid feature creep beyond the core brief.
4. **GPS & Map Services**:
   - **Cut**: Location permissions and distance-based sorting.
   - **Why**: The catalog contains a curated set of 12 sample kitchens. Location APIs would add runtime friction and hardware dependency without altering the assessment's logic goals.
5. **Remote Image Loading**:
   - **Cut**: Network image libraries (Glide/Coil) and external hosting.
   - **Why**: Using local Material 3 iconography and color-coded badges ensures 100% offline reliability and instant rendering.

---

## Project Overview

**Tiffin** is a Jetpack Compose Android application for discovering local home kitchens and managing weekly meal subscriptions.

### Key Features
- **12 Kitchen Catalog**: Realistic sample data including cuisine, INR pricing, Veg/Non-Veg status, and 0-5 star ratings.
- **Three Core Screens**:
  1. **Kitchen List**: Features stable item keys, loading indicators, empty states, and an error view with a functional retry mechanism.
  2. **Kitchen Detail**: Displays kitchen specifics. Unpaid users see locked menu/slot previews; paid subscribers unlock the full 7-day menu and sample delivery windows.
  3. **Subscription Paywall**: Triggers automatically on the **3rd fresh launcher launch** for unpaid users, or upon tapping **Subscribe**. Displays dynamic pricing terms (₹1 trial, then ₹249/month) with local timezone/date formatting.
- **Durable Persistence**: All subscription states and launch counts are written to disk (`SharedPreferences`) before UI transitions to ensure data integrity.
- **State Restoration**: Fully supports configuration changes (rotation) and process death restoration using `SavedStateHandle`.
- **Analytics**: Implements an `Analytics` interface with `LogcatAnalytics` recording 4 meaningful events: list view, kitchen selection, paywall impression, and purchase completion. (*Note: `kitchen_list_viewed` can currently fire twice on a non-3rd launch—once in `handleFreshLauncherLaunch()` and again when `loadKitchens()` completes.*)

---

## Architecture & Technology Stack

- **Language**: Kotlin 2.0.21
- **UI Framework**: Jetpack Compose (Material 3)
- **Architecture**: MVVM with `StateFlow` and `SavedStateHandle`.
- **Minimum SDK**: 24 (Android 7.0)
- **Target / Compile SDK**: 35 (Android 15)
  - *Note: New Play Store submissions as of late 2026 typically require targeting API 36+; this assignment build targets API 35 to match standard toolchain compatibility.*
- **Data Source**: Local JSON asset (`assets/kitchens.json`) parsed via `KitchenRepository`.

---

## Launch Counting & Subscription Rules

- **Fresh Launcher Launch**: Registered only when `savedInstanceState == null` and the Intent is a primary launcher action (`ACTION_MAIN` / `CATEGORY_LAUNCHER`). This prevents incrementing on ordinary Activity recreations or background process starts.
- **Auto-Paywall**: Unpaid users are automatically routed to the paywall on their 3rd fresh launch. After dismissal, the auto-prompt is suppressed for subsequent launches.
- **Idempotency**: Purchase and launch logic is designed to be idempotent, preventing duplicate charges or count inflation during lifecycle transitions.
- **Known Issue**: Tapping **Subscribe ₹1** from the Kitchen List top bar calls `onSubscribeTappedFromDetail("")`, so dismissing the paywall opened from that chip navigates to `Screen.Detail("")` ("Kitchen details not found.") instead of returning to the list.

---

## Task 2 — Defective Code Review & Correction

### Identified Problems

1. **`mutableListOf()` is not observable state**: Calling `items.addAll(...)` does not notify the Compose runtime of a data change. The UI will not recompose, leaving the user looking at a blank screen.
2. **Unstable `LaunchedEffect` Key**: A new list object is instantiated during every composition. Because this new instance is used as the `LaunchedEffect` key, the effect will restart unnecessarily whenever the parent recomposes.
3. **Main-Thread Blocking I/O**: `URL.readText()` performs a blocking network request on the main dispatcher. This can freeze the UI thread, causing jank or triggering a `NetworkOnMainThreadException`.
4. **Hardcoded API Secrets**: The string `sk_live_9f2c41ab` appears to be a live secret key. Hardcoding credentials in client-side code allows them to be extracted from the APK and abused, leading to unauthorized billing.

### Corrected Implementation

```kotlin
class KitchenViewModel(private val repository: KitchenRepository) : ViewModel() {
    private val _uiState = MutableStateFlow<KitchensUiState>(KitchensUiState.Loading)
    val uiState: StateFlow<KitchensUiState> = _uiState.asStateFlow()

    init {
        loadKitchens()
    }

    fun loadKitchens() {
        viewModelScope.launch {
            _uiState.value = KitchensUiState.Loading
            try {
                val kitchens = repository.loadKitchensList() // IO-dispatched asset read
                if (kitchens.isEmpty()) {
                    _uiState.value = KitchensUiState.Empty
                } else {
                    _uiState.value = KitchensUiState.Success(kitchens)
                }
            } catch (e: Exception) {
                _uiState.value = KitchensUiState.Error(e.localizedMessage ?: "Unknown error")
            }
        }
    }
}

@Composable
fun KitchenListScreen(viewModel: KitchenViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (state) {
        is KitchensUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is KitchensUiState.Empty -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No kitchens available.")
            }
        }
        is KitchensUiState.Error -> {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(text = (state as KitchensUiState.Error).message)
                Button(onClick = { viewModel.loadKitchens() }) {
                    Text("Retry")
                }
            }
        }
        is KitchensUiState.Success -> {
            val kitchens = (state as KitchensUiState.Success).kitchens
            LazyColumn {
                items(items = kitchens, key = { kitchen -> kitchen.id }) { kitchen ->
                    KitchenRow(kitchen = kitchen)
                }
            }
        }
    }
}
```

---

## Task 3 — Production Release Note

### 1. Manual Testing & Device Matrix
**Proposed Test Targets**:
- **Devices**: Pixel 9 (API 35), Samsung A54 (API 34), and a legacy device (API 24).
- **Critical Flows**:
  - Verify auto-paywall appears exactly on the 3rd fresh launch (clearing data between attempts).
  - Confirm ₹1 purchase persists after force-stopping and reopening the app.
  - Test screen rotation during the "Processing..." state of the simulated purchase.

### 2. Likeliest Production Failure & Detection
- **Risk**: Corruption or absence of the `kitchens.json` asset leading to a permanent error state.
- **Detection**: Proactive detection would require integrating a **Crash Reporting Service** (e.g., Firebase Crashlytics). We would track "Non-Fatal" exceptions triggered during JSON parsing to identify malformed assets before they impact the broader user base.

### 3. Rollback & Mitigation Plan
- **Staged Rollout**: If the failure is detected during a gradual release, the rollout will be halted immediately in the Google Play Console.
- **Hotfix**: Since Android does not support "rolling back" to an older version for existing users, a verified hotfix with an incremented `versionCode` would be pushed. Future production builds should implement **Remote Config** to toggle fallback local data if parsing fails.

### 4. Next Three Features (Priority Order)
1. **Physical Payment Integration**: Evaluate physical vs. digital SKU policy to select an appropriate payment processor for the ₹1 trial and ₹249 subscription.
2. **Real-Time Delivery Tracking**: Implementation of a background service and push notifications for live order status.
3. **User Profiles & Favorites**: Local persistence for "Favorite Kitchens" and dietary preference filtering.

---

## Task 4 — AI Usage Disclosure

- **AI Tool**: Android AI Agent (in-IDE autonomous assistant).
- **Approximate Share of Code**: ~90% (Architectural setup, Compose UI layout, and Repository logic).
- **Best Prompt**:
  > Implement a single-module Jetpack Compose app named Tiffin in Kotlin (minSdk 24) with 3 screens: Kitchen List, Kitchen Detail, and Subscription Paywall. Bundle 12 local Indian home kitchens in assets/kitchens.json with 7-day menus and sample delivery windows. Implement idempotent fresh-launcher launch counting in SharedPreferences, auto-opening the paywall on launch 3 for unpaid users. Calculate the ₹249/month subscription schedule dynamically (24 hours after purchase) with local date formatting. Ensure durable persistence before unlocking paid content, retain navigation state across rotation via SavedStateHandle, and log 4 analytics events without recomposition duplication.
- **Genuine AI Mistake**:
  - *Mistake*: The agent initially attempted to run the Gradle build using the IDE's bundled JDK 25. This caused a compatibility failure with the Kotlin 2.0 compiler DSL.
  - *Detection*: Observed `java.lang.IllegalArgumentException: 25.0.4.1` in the Gradle execution logs.
  - *Correction*: Configured OpenJDK 17 (`jdk17_dir`) and set the `JAVA_HOME` environment variable to ensure a compatible build environment.
- **Handled Manually**:
  - Configured the standalone `org.json` dependency in `app/build.gradle.kts` (`testImplementation("org.json:json:20231013")`) to enable JSON validation in pure JVM unit tests, as the Android-bundled JSON library is not available in local test environments.

---

## Verification & Test Results

> Note: This project does not include `gradlew` / `gradlew.bat` scripts in the root directory. CLI commands use the bundled Gradle 8.7 distribution at `gradle_dist\gradle-8.7\bin\gradle.bat` with `JAVA_HOME` set to `jdk17_dir\jdk-17.0.10+7` (or a local JDK 17 installation).

| Category | Verification Details | Result |
| :--- | :--- | :--- |
| **Debug Build** | `gradle_dist\gradle-8.7\bin\gradle.bat :app:assembleDebug` | **PASSED** (APK: 15.67 MB at `app/build/outputs/apk/debug/app-debug.apk`) |
| **Unit Tests** | `gradle_dist\gradle-8.7\bin\gradle.bat :app:testDebugUnitTest` | **PASSED** (4 tests: JSON parsing, 24h math, date formatting, and a launch-rule check using a local helper rather than `TiffinViewModel`/`UserPreferences`) |
| **Lint** | `gradle_dist\gradle-8.7\bin\gradle.bat :app:lintDebug` | **PASSED** (`app/build/reports/lint-results-debug.html`) |
| **Device Test** | Physical/Emulator Runtime Verification | **PARTIAL** (App builds and launches in Android Studio; manual checklist flows below are not yet signed off) |

---

## How to Build and Run

1. **Open the project root** (containing `settings.gradle.kts`) in Android Studio.
2. **JDK Requirement**: Ensure **JDK 17** is configured in *Settings -> Build Tools -> Gradle* (bundled at `jdk17_dir\jdk-17.0.10+7`).
3. **Sync**: Sync the Gradle project files.
4. **Run**:
   - **Unit Tests** (PowerShell, using bundled Gradle/JDK):
     ```powershell
     $env:JAVA_HOME = 'D:\AI WORKSPACE\jdk17_dir\jdk-17.0.10+7'
     & 'D:\AI WORKSPACE\gradle_dist\gradle-8.7\bin\gradle.bat' :app:testDebugUnitTest
     ```
   - **Install**: Run the `:app` module on an emulator or device (API 24+). Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.
