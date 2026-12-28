package com.propel.tiffin.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.propel.tiffin.analytics.Analytics
import com.propel.tiffin.data.Kitchen
import com.propel.tiffin.data.KitchenDataSource
import com.propel.tiffin.data.KitchenResult
import com.propel.tiffin.data.SubscriptionState
import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.data.UserPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TiffinViewModel(
    private val repository: KitchenDataSource,
    private val userPreferences: UserPreferencesStore,
    private val analytics: Analytics,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(restoreUiState())
    val uiState: StateFlow<TiffinUiState> = _uiState.asStateFlow()

    private var launchCheckedForThisActivityInstance = false
    private var listViewLoggedForCurrentVisit = false

    init {
        loadKitchens()
    }

    private fun restoreUiState(): TiffinUiState {
        val screenType = savedStateHandle.get<String>(KEY_SCREEN_TYPE) ?: SCREEN_TYPE_LIST
        val selectedId = savedStateHandle.get<String>(KEY_SELECTED_KITCHEN_ID)
        val paywallSourceStr = savedStateHandle.get<String>(KEY_PAYWALL_SOURCE)
        val returnScreenType = savedStateHandle.get<String>(KEY_PAYWALL_RETURN_TYPE) ?: SCREEN_TYPE_LIST

        val rawReturnScreen = if (returnScreenType == SCREEN_TYPE_DETAIL && !selectedId.isNullOrBlank()) {
            Screen.Detail(selectedId)
        } else {
            Screen.List
        }

        val rawScreen = when (screenType) {
            SCREEN_TYPE_DETAIL -> {
                if (!selectedId.isNullOrBlank()) Screen.Detail(selectedId) else Screen.List
            }
            SCREEN_TYPE_PAYWALL -> {
                val source = if (paywallSourceStr == PaywallSource.AUTO_THIRD_LAUNCH.name) {
                    PaywallSource.AUTO_THIRD_LAUNCH
                } else {
                    PaywallSource.SUBSCRIBE_TAP
                }
                Screen.Paywall(returnScreen = rawReturnScreen, source = source)
            }
            else -> Screen.List
        }

        val subState = userPreferences.getSubscriptionState()
        val launches = userPreferences.getLaunchCount()
        val reconciledScreen = TiffinLaunchPolicy.reconcileRestoredScreen(rawScreen, subState.isPaid)

        if (reconciledScreen != rawScreen) {
            persistScreenToSavedState(reconciledScreen)
        }

        return TiffinUiState(
            currentScreen = reconciledScreen,
            subscriptionState = subState,
            launchCount = launches
        )
    }

    fun handleFreshLauncherLaunch() {
        if (launchCheckedForThisActivityInstance) return
        launchCheckedForThisActivityInstance = true

        viewModelScope.launch {
            val newCount = try {
                userPreferences.incrementLaunchCount()
            } catch (_: Exception) {
                null
            }
            val subState = userPreferences.getSubscriptionState()

            _uiState.update { currentState ->
                currentState.copy(
                    launchCount = newCount ?: currentState.launchCount,
                    subscriptionState = subState
                )
            }

            if (newCount != null && TiffinLaunchPolicy.shouldAutoShowPaywall(newCount, subState.isPaid)) {
                if (_uiState.value.currentScreen is Screen.List) {
                    navigateToPaywall(
                        returnScreen = Screen.List,
                        source = PaywallSource.AUTO_THIRD_LAUNCH
                    )
                }
            } else if (_uiState.value.currentScreen is Screen.List) {
                logListViewIfNeeded()
            }
        }
    }

    fun onInitialScreenEntered() {
        if (launchCheckedForThisActivityInstance) return
        launchCheckedForThisActivityInstance = true

        if (_uiState.value.currentScreen is Screen.List) {
            logListViewIfNeeded()
        }
    }

    fun loadKitchens() {
        viewModelScope.launch {
            _uiState.update { it.copy(kitchensUiState = KitchensUiState.Loading) }
            val nextState = when (val result = repository.loadKitchens()) {
                is KitchenResult.Success -> {
                    if (result.kitchens.isEmpty()) KitchensUiState.Empty else KitchensUiState.Success(result.kitchens)
                }
                is KitchenResult.Empty -> KitchensUiState.Empty
                is KitchenResult.Error -> KitchensUiState.Error(result.message)
                is KitchenResult.Loading -> KitchensUiState.Loading
            }
            _uiState.update { it.copy(kitchensUiState = nextState) }
        }
    }

    fun retryLoadKitchens() {
        loadKitchens()
    }

    fun selectKitchen(kitchen: Kitchen) {
        if (kitchen.id.isBlank()) return
        val detailScreen = Screen.Detail(kitchen.id)
        listViewLoggedForCurrentVisit = false
        persistScreenToSavedState(detailScreen)

        _uiState.update { it.copy(currentScreen = detailScreen) }
        analytics.logEvent(
            Analytics.EVENT_KITCHEN_SELECTED,
            mapOf(
                Analytics.PARAM_KITCHEN_ID to kitchen.id,
                Analytics.PARAM_KITCHEN_NAME to kitchen.name
            )
        )
    }

    fun openPaywallFromList() {
        if (_uiState.value.subscriptionState.isPaid) return
        navigateToPaywall(
            returnScreen = Screen.List,
            source = PaywallSource.SUBSCRIBE_TAP
        )
    }

    fun onSubscribeTappedFromDetail(kitchenId: String) {
        if (_uiState.value.subscriptionState.isPaid) return
        val returnScreen = if (kitchenId.isNotBlank()) Screen.Detail(kitchenId) else Screen.List
        navigateToPaywall(
            returnScreen = returnScreen,
            source = PaywallSource.SUBSCRIBE_TAP
        )
    }

    fun openPaywall(returnScreen: Screen, source: PaywallSource = PaywallSource.SUBSCRIBE_TAP) {
        navigateToPaywall(returnScreen, source)
    }

    private fun navigateToPaywall(returnScreen: Screen, source: PaywallSource) {
        if (_uiState.value.subscriptionState.isPaid) return
        val safeReturnScreen = TiffinLaunchPolicy.sanitizeReturnScreen(returnScreen)
        val paywallScreen = Screen.Paywall(returnScreen = safeReturnScreen, source = source)
        listViewLoggedForCurrentVisit = false
        persistScreenToSavedState(paywallScreen)

        _uiState.update { it.copy(currentScreen = paywallScreen, purchaseErrorMessage = null) }
        analytics.logEvent(
            Analytics.EVENT_PAYWALL_VIEWED,
            mapOf(Analytics.PARAM_PAYWALL_SOURCE to source.name.lowercase())
        )
    }

    fun dismissPaywall() {
        val current = _uiState.value.currentScreen
        if (current is Screen.Paywall) {
            setScreen(TiffinLaunchPolicy.sanitizeReturnScreen(current.returnScreen))
        } else {
            setScreen(Screen.List)
        }
    }

    fun simulatePurchase(currentTimeMillis: Long = System.currentTimeMillis()) {
        val current = _uiState.value
        if (current.isPurchasing || current.subscriptionState.isPaid) {
            return
        }

        // Set in-progress flag synchronously so rapid duplicate calls cannot start a second write.
        _uiState.update { it.copy(isPurchasing = true, purchaseErrorMessage = null) }
        val purchaseTime = currentTimeMillis

        viewModelScope.launch {
            val success = try {
                userPreferences.saveSubscriptionPurchase(purchaseTime)
            } catch (_: Exception) {
                false
            }
            if (success) {
                val newSubState = SubscriptionState(
                    isPaid = true,
                    purchaseTimeMillis = purchaseTime,
                    nextPlanStartTimeMillis = purchaseTime + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
                )
                _uiState.update {
                    it.copy(
                        subscriptionState = newSubState,
                        isPurchasing = false,
                        purchaseErrorMessage = null
                    )
                }

                analytics.logEvent(
                    Analytics.EVENT_SUBSCRIPTION_PURCHASED,
                    mapOf(
                        Analytics.PARAM_AMOUNT to 1.0,
                        Analytics.PARAM_PURCHASE_TIME to purchaseTime
                    )
                )

                dismissPaywall()
            } else {
                _uiState.update {
                    it.copy(
                        isPurchasing = false,
                        purchaseErrorMessage = "Failed to save simulated purchase. Please try again."
                    )
                }
            }
        }
    }

    fun navigateBack() {
        when (_uiState.value.currentScreen) {
            is Screen.Detail -> setScreen(Screen.List)
            is Screen.Paywall -> dismissPaywall()
            is Screen.List -> { /* Already at root */ }
        }
    }

    private fun setScreen(screen: Screen) {
        when (screen) {
            is Screen.List -> {
                persistScreenToSavedState(Screen.List)
                _uiState.update { it.copy(currentScreen = Screen.List, purchaseErrorMessage = null) }
                logListViewIfNeeded()
            }
            is Screen.Detail -> {
                if (screen.kitchenId.isBlank()) {
                    setScreen(Screen.List)
                    return
                }
                listViewLoggedForCurrentVisit = false
                persistScreenToSavedState(screen)
                _uiState.update { it.copy(currentScreen = screen, purchaseErrorMessage = null) }
            }
            is Screen.Paywall -> {
                navigateToPaywall(screen.returnScreen, screen.source)
            }
        }
    }

    private fun logListViewIfNeeded() {
        if (!listViewLoggedForCurrentVisit && _uiState.value.currentScreen is Screen.List) {
            listViewLoggedForCurrentVisit = true
            analytics.logEvent(Analytics.EVENT_KITCHEN_LIST_VIEWED)
        }
    }

    private fun persistScreenToSavedState(screen: Screen) {
        when (screen) {
            is Screen.List -> {
                savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_LIST
                savedStateHandle.remove<String>(KEY_SELECTED_KITCHEN_ID)
                savedStateHandle.remove<String>(KEY_PAYWALL_SOURCE)
                savedStateHandle.remove<String>(KEY_PAYWALL_RETURN_TYPE)
            }
            is Screen.Detail -> {
                savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_DETAIL
                savedStateHandle[KEY_SELECTED_KITCHEN_ID] = screen.kitchenId
                savedStateHandle.remove<String>(KEY_PAYWALL_SOURCE)
                savedStateHandle.remove<String>(KEY_PAYWALL_RETURN_TYPE)
            }
            is Screen.Paywall -> {
                savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_PAYWALL
                savedStateHandle[KEY_PAYWALL_SOURCE] = screen.source.name
                when (val returnScreen = screen.returnScreen) {
                    is Screen.Detail -> {
                        savedStateHandle[KEY_PAYWALL_RETURN_TYPE] = SCREEN_TYPE_DETAIL
                        savedStateHandle[KEY_SELECTED_KITCHEN_ID] = returnScreen.kitchenId
                    }
                    else -> {
                        savedStateHandle[KEY_PAYWALL_RETURN_TYPE] = SCREEN_TYPE_LIST
                        savedStateHandle.remove<String>(KEY_SELECTED_KITCHEN_ID)
                    }
                }
            }
        }
    }

    companion object {
        const val KEY_SCREEN_TYPE = "current_screen_type"
        const val KEY_SELECTED_KITCHEN_ID = "selected_kitchen_id"
        const val KEY_PAYWALL_SOURCE = "paywall_source"
        const val KEY_PAYWALL_RETURN_TYPE = "paywall_return_type"

        const val SCREEN_TYPE_LIST = "LIST"
        const val SCREEN_TYPE_DETAIL = "DETAIL"
        const val SCREEN_TYPE_PAYWALL = "PAYWALL"
    }

    class Factory(
        private val repository: KitchenDataSource,
        private val userPreferences: UserPreferencesStore,
        private val analytics: Analytics,
        private val savedStateHandle: SavedStateHandle
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TiffinViewModel(repository, userPreferences, analytics, savedStateHandle) as T
        }
    }
}
