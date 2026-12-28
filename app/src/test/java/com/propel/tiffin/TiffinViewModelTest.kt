package com.propel.tiffin

import androidx.lifecycle.SavedStateHandle
import com.propel.tiffin.analytics.Analytics
import com.propel.tiffin.data.FoodType
import com.propel.tiffin.data.Kitchen
import com.propel.tiffin.data.KitchenDataSource
import com.propel.tiffin.data.KitchenResult
import com.propel.tiffin.data.MenuItem
import com.propel.tiffin.data.SubscriptionState
import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.data.UserPreferencesStore
import com.propel.tiffin.ui.KitchensUiState
import com.propel.tiffin.ui.PaywallSource
import com.propel.tiffin.ui.Screen
import com.propel.tiffin.ui.TiffinViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TiffinViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun paywallOpenedFromListReturnsToListOnDismiss() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.openPaywallFromList()
        val paywall = vm.uiState.value.currentScreen
        assertTrue(paywall is Screen.Paywall)
        assertEquals(Screen.List, (paywall as Screen.Paywall).returnScreen)

        vm.dismissPaywall()
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
    }

    @Test
    fun paywallOpenedFromDetailReturnsToSameDetailOnDismiss() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        val kitchen = sampleKitchen("k-101")
        vm.selectKitchen(kitchen)
        vm.onSubscribeTappedFromDetail(kitchen.id)

        val paywall = vm.uiState.value.currentScreen as Screen.Paywall
        assertEquals(Screen.Detail("k-101"), paywall.returnScreen)

        vm.dismissPaywall()
        assertEquals(Screen.Detail("k-101"), vm.uiState.value.currentScreen)
    }

    @Test
    fun blankKitchenIdOnSubscribeFallsBackToList() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.onSubscribeTappedFromDetail("")
        val paywall = vm.uiState.value.currentScreen as Screen.Paywall
        assertEquals(Screen.List, paywall.returnScreen)

        vm.dismissPaywall()
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
    }

    @Test
    fun firstLaunchLogsKitchenListViewedExactlyOnceWithoutLoadDuplication() = runTest {
        val analytics = FakeAnalytics()
        val vm = createViewModel(analytics = analytics)

        vm.handleFreshLauncherLaunch()
        advanceUntilIdle()

        assertEquals(1, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
        assertEquals(0, analytics.countOf(Analytics.EVENT_PAYWALL_VIEWED))
    }

    @Test
    fun thirdFreshUnpaidLaunchAutoOpensPaywallWithoutListViewEventThenLogsOnDismiss() = runTest {
        val prefs = FakeUserPreferencesStore(initialLaunchCount = 2)
        val analytics = FakeAnalytics()
        val vm = createViewModel(prefs = prefs, analytics = analytics)

        vm.handleFreshLauncherLaunch()
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.launchCount)
        assertEquals(
            Screen.Paywall(Screen.List, PaywallSource.AUTO_THIRD_LAUNCH),
            vm.uiState.value.currentScreen
        )
        assertEquals(0, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
        assertEquals(1, analytics.countOf(Analytics.EVENT_PAYWALL_VIEWED))

        vm.dismissPaywall()
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
        assertEquals(1, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
    }

    @Test
    fun fourthFreshUnpaidLaunchDoesNotAutoOpenPaywall() = runTest {
        val prefs = FakeUserPreferencesStore(initialLaunchCount = 3)
        val analytics = FakeAnalytics()
        val vm = createViewModel(prefs = prefs, analytics = analytics)

        vm.handleFreshLauncherLaunch()
        advanceUntilIdle()

        assertEquals(4, vm.uiState.value.launchCount)
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
        assertEquals(0, analytics.countOf(Analytics.EVENT_PAYWALL_VIEWED))
        assertEquals(1, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
    }

    @Test
    fun launchCountPersistenceFailureDoesNotCrashOrFalselyIncrementUiState() = runTest {
        val prefs = FakeUserPreferencesStore(initialLaunchCount = 1, failLaunchIncrement = true)
        val analytics = FakeAnalytics()
        val vm = createViewModel(prefs = prefs, analytics = analytics)

        vm.handleFreshLauncherLaunch()
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.launchCount)
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
        assertEquals(1, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
    }

    @Test
    fun emptyErrorAndRetryAreDistinctReachableStates() = runTest {
        val dataSource = FakeKitchenDataSource(
            results = ArrayDeque(
                listOf(
                    KitchenResult.Empty,
                    KitchenResult.Error("Corrupted JSON"),
                    KitchenResult.Success(listOf(sampleKitchen("k-1")))
                )
            )
        )
        val analytics = FakeAnalytics()
        val vm = createViewModel(dataSource = dataSource, analytics = analytics)
        advanceUntilIdle()

        assertEquals(KitchensUiState.Empty, vm.uiState.value.kitchensUiState)

        vm.retryLoadKitchens()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.kitchensUiState is KitchensUiState.Error)

        vm.retryLoadKitchens()
        advanceUntilIdle()
        val success = vm.uiState.value.kitchensUiState as KitchensUiState.Success
        assertEquals(1, success.kitchens.size)
        assertEquals(0, analytics.countOf(Analytics.EVENT_KITCHEN_LIST_VIEWED))
    }

    @Test
    fun simulatePurchaseIsIdempotentDuringInFlightWriteAndAfterPaid() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val prefs = FakeUserPreferencesStore(purchaseGate = gate)
        val analytics = FakeAnalytics()
        val vm = createViewModel(prefs = prefs, analytics = analytics)
        advanceUntilIdle()

        vm.openPaywallFromList()
        val firstTimestamp = 1700000000000L
        vm.simulatePurchase(firstTimestamp)
        vm.simulatePurchase(firstTimestamp + 60_000L) // Must be ignored while in progress

        gate.complete(true)
        advanceUntilIdle()

        assertEquals(1, prefs.savePurchaseCalls)
        assertEquals(firstTimestamp, prefs.lastSavedPurchaseTimestamp)
        assertTrue(vm.uiState.value.subscriptionState.isPaid)
        assertEquals(firstTimestamp, vm.uiState.value.subscriptionState.purchaseTimeMillis)
        assertEquals(
            firstTimestamp + UserPreferences.TWENTY_FOUR_HOURS_MILLIS,
            vm.uiState.value.subscriptionState.nextPlanStartTimeMillis
        )
        assertEquals(1, analytics.countOf(Analytics.EVENT_SUBSCRIPTION_PURCHASED))
        assertEquals(Screen.List, vm.uiState.value.currentScreen)

        // Calling again when already paid must remain a no-op
        vm.simulatePurchase(firstTimestamp + 120_000L)
        advanceUntilIdle()
        assertEquals(1, prefs.savePurchaseCalls)
        assertEquals(firstTimestamp, prefs.lastSavedPurchaseTimestamp)
        assertEquals(1, analytics.countOf(Analytics.EVENT_SUBSCRIPTION_PURCHASED))

        // Paid user cannot reopen paywall
        vm.openPaywallFromList()
        assertEquals(Screen.List, vm.uiState.value.currentScreen)
    }

    @Test
    fun simulatePurchaseFailureKeepsUserUnpaidAndDoesNotLogPurchaseEvent() = runTest {
        val prefs = FakeUserPreferencesStore(savePurchaseResult = false)
        val analytics = FakeAnalytics()
        val vm = createViewModel(prefs = prefs, analytics = analytics)
        advanceUntilIdle()

        vm.openPaywallFromList()
        vm.simulatePurchase(1700000000000L)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.subscriptionState.isPaid)
        assertFalse(vm.uiState.value.isPurchasing)
        assertNotNull(vm.uiState.value.purchaseErrorMessage)
        assertEquals(0, analytics.countOf(Analytics.EVENT_SUBSCRIPTION_PURCHASED))
        assertTrue(vm.uiState.value.currentScreen is Screen.Paywall)
    }

    @Test
    fun processRestorationReconcilesStalePaywallToReturnScreenWhenPaid() = runTest {
        val prefs = FakeUserPreferencesStore(
            initialSubscriptionState = SubscriptionState(
                isPaid = true,
                purchaseTimeMillis = 1700000000000L,
                nextPlanStartTimeMillis = 1700000000000L + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
            )
        )
        val handle = SavedStateHandle(
            mapOf(
                TiffinViewModel.KEY_SCREEN_TYPE to TiffinViewModel.SCREEN_TYPE_PAYWALL,
                TiffinViewModel.KEY_PAYWALL_RETURN_TYPE to TiffinViewModel.SCREEN_TYPE_DETAIL,
                TiffinViewModel.KEY_SELECTED_KITCHEN_ID to "k-7",
                TiffinViewModel.KEY_PAYWALL_SOURCE to PaywallSource.SUBSCRIBE_TAP.name
            )
        )

        val vm = createViewModel(prefs = prefs, savedStateHandle = handle)
        advanceUntilIdle()

        assertEquals(Screen.Detail("k-7"), vm.uiState.value.currentScreen)
        assertEquals(TiffinViewModel.SCREEN_TYPE_DETAIL, handle.get<String>(TiffinViewModel.KEY_SCREEN_TYPE))
    }

    private fun createViewModel(
        dataSource: KitchenDataSource = FakeKitchenDataSource(
            results = ArrayDeque(listOf(KitchenResult.Success(listOf(sampleKitchen("k-1")))))
        ),
        prefs: UserPreferencesStore = FakeUserPreferencesStore(),
        analytics: Analytics = FakeAnalytics(),
        savedStateHandle: SavedStateHandle = SavedStateHandle()
    ): TiffinViewModel {
        return TiffinViewModel(dataSource, prefs, analytics, savedStateHandle)
    }

    private fun sampleKitchen(id: String): Kitchen {
        val menu = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
            .map { day -> MenuItem(day, "Dal", "Aloo", "Roti", "Pickle") }
        return Kitchen(
            id = id,
            name = "Sample Kitchen $id",
            cuisine = "North Indian",
            pricePerTiffin = 120.0,
            foodType = FoodType.VEG,
            rating = 4.5,
            sampleDeliveryWindows = listOf("12:00 PM - 1:00 PM"),
            weeklyMenu = menu
        )
    }

    private class FakeKitchenDataSource(
        private val results: ArrayDeque<KitchenResult>
    ) : KitchenDataSource {
        override suspend fun loadKitchens(): KitchenResult {
            return if (results.size > 1) results.removeFirst() else results.first()
        }
    }

    private class FakeUserPreferencesStore(
        initialLaunchCount: Int = 0,
        initialSubscriptionState: SubscriptionState = SubscriptionState(false, 0L, 0L),
        private val failLaunchIncrement: Boolean = false,
        private val savePurchaseResult: Boolean = true,
        private val purchaseGate: CompletableDeferred<Boolean>? = null
    ) : UserPreferencesStore {
        private var launchCount = initialLaunchCount
        private var subState = initialSubscriptionState

        var savePurchaseCalls = 0
        var lastSavedPurchaseTimestamp: Long? = null

        override suspend fun incrementLaunchCount(): Int {
            if (failLaunchIncrement) {
                throw IllegalStateException("Disk commit failed")
            }
            launchCount += 1
            return launchCount
        }

        override fun getLaunchCount(): Int = launchCount

        override fun getSubscriptionState(): SubscriptionState = subState

        override suspend fun saveSubscriptionPurchase(timestampMillis: Long): Boolean {
            savePurchaseCalls += 1
            val success = purchaseGate?.await() ?: savePurchaseResult
            if (success) {
                lastSavedPurchaseTimestamp = timestampMillis
                subState = SubscriptionState(
                    isPaid = true,
                    purchaseTimeMillis = timestampMillis,
                    nextPlanStartTimeMillis = timestampMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
                )
            }
            return success
        }
    }

    private class FakeAnalytics : Analytics {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()

        override fun logEvent(eventName: String, params: Map<String, Any>) {
            events.add(eventName to params)
        }

        fun countOf(eventName: String): Int = events.count { it.first == eventName }
    }
}
