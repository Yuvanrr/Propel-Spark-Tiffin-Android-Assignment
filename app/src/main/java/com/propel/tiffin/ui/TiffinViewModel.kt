package com.propel.tiffin.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.propel.tiffin.analytics.Analytics
import com.propel.tiffin.data.Kitchen
import com.propel.tiffin.data.KitchenRepository
import com.propel.tiffin.data.KitchenResult
import com.propel.tiffin.data.SubscriptionState
import com.propel.tiffin.data.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TiffinViewModel(
    private val repository: KitchenRepository,
    private val userPreferences: UserPreferences,
    private val analytics: Analytics,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(restoreUiState())
    val uiState: StateFlow<TiffinUiState> = _uiState.asStateFlow()

    private var launchCheckedForThisActivityInstance = false

    init {
        refreshSubscriptionState()
        loadKitchens()
    }

    private fun restoreUiState(): TiffinUiState {
        val screenType = savedStateHandle.get<String>(KEY_SCREEN_TYPE) ?: SCREEN_TYPE_LIST
        val selectedId = savedStateHandle.get<String>(KEY_SELECTED_KITCHEN_ID)
        val paywallSourceStr = savedStateHandle.get<String>(KEY_PAYWALL_SOURCE)
        val returnScreenType = savedStateHandle.get<String>(KEY_PAYWALL_RETURN_TYPE) ?: SCREEN_TYPE_LIST

        val returnScreen = if (returnScreenType == SCREEN_TYPE_DETAIL && selectedId != null) {
            Screen.Detail(selectedId)
        } else {
            Screen.List
        }

        val screen = when (screenType) {
            SCREEN_TYPE_DETAIL -> if (selectedId != null) Screen.Detail(selectedId) else Screen.List
            SCREEN_TYPE_PAYWALL -> {
                val source = if (paywallSourceStr == PaywallSource.AUTO_THIRD_LAUNCH.name) {
                    PaywallSource.AUTO_THIRD_LAUNCH
                } else {
                    PaywallSource.SUBSCRIBE_TAP
                }
                Screen.Paywall(returnScreen = returnScreen, source = source)
            }
            else -> Screen.List
        }

        val subState = userPreferences.getSubscriptionState()
        val launches = userPreferences.getLaunchCount()

        return TiffinUiState(
            currentScreen = screen,
            subscriptionState = subState,
            launchCount = launches
        )
    }

    fun handleFreshLauncherLaunch() {
        if (launchCheckedForThisActivityInstance) return
        launchCheckedForThisActivityInstance = true

        viewModelScope.launch {
            val newCount = userPreferences.incrementLaunchCount()
            val subState = userPreferences.getSubscriptionState()

            _uiState.update { currentState ->
                currentState.copy(
                    launchCount = newCount,
                    subscriptionState = subState
                )
            }

            // Third launch auto-paywall rule for unpaid users
            if (newCount == 3 && !subState.isPaid) {
                if (_uiState.value.currentScreen is Screen.List) {
                    navigateToPaywall(
                        returnScreen = Screen.List,
                        source = PaywallSource.AUTO_THIRD_LAUNCH
                    )
                }
            } else if (_uiState.value.currentScreen is Screen.List) {
                analytics.logEvent(Analytics.EVENT_KITCHEN_LIST_VIEWED)
            }
        }
    }

    fun loadKitchens() {
        viewModelScope.launch {
            _uiState.update { it.copy(kitchensUiState = KitchensUiState.Loading) }
            when (val result = repository.loadKitchens()) {
                is KitchenResult.Success -> {
                    _uiState.update { it.copy(kitchensUiState = KitchensUiState.Success(result.kitchens)) }
                    if (_uiState.value.currentScreen is Screen.List) {
                        analytics.logEvent(Analytics.EVENT_KITCHEN_LIST_VIEWED)
                    }
                }
                is KitchenResult.Error -> {
                    _uiState.update { it.copy(kitchensUiState = KitchensUiState.Error(result.message)) }
                }
                is KitchenResult.Loading -> {
                    _uiState.update { it.copy(kitchensUiState = KitchensUiState.Loading) }
                }
            }
        }
    }

    fun retryLoadKitchens() {
        loadKitchens()
    }

    fun selectKitchen(kitchen: Kitchen) {
        val detailScreen = Screen.Detail(kitchen.id)
        savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_DETAIL
        savedStateHandle[KEY_SELECTED_KITCHEN_ID] = kitchen.id

        _uiState.update { it.copy(currentScreen = detailScreen) }
        analytics.logEvent(
            Analytics.EVENT_KITCHEN_SELECTED,
            mapOf(
                Analytics.PARAM_KITCHEN_ID to kitchen.id,
                Analytics.PARAM_KITCHEN_NAME to kitchen.name
            )
        )
    }

    fun onSubscribeTappedFromDetail(kitchenId: String) {
        val subState = _uiState.value.subscriptionState
        if (subState.isPaid) return

        navigateToPaywall(
            returnScreen = Screen.Detail(kitchenId),
            source = PaywallSource.SUBSCRIBE_TAP
        )
    }

    private fun navigateToPaywall(returnScreen: Screen, source: PaywallSource) {
        val paywallScreen = Screen.Paywall(returnScreen = returnScreen, source = source)
        savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_PAYWALL
        savedStateHandle[KEY_PAYWALL_SOURCE] = source.name
        val returnType = if (returnScreen is Screen.Detail) SCREEN_TYPE_DETAIL else SCREEN_TYPE_LIST
        savedStateHandle[KEY_PAYWALL_RETURN_TYPE] = returnType

        _uiState.update { it.copy(currentScreen = paywallScreen) }
        analytics.logEvent(
            Analytics.EVENT_PAYWALL_VIEWED,
            mapOf(Analytics.PARAM_PAYWALL_SOURCE to source.name.lowercase())
        )
    }

    fun dismissPaywall() {
        val current = _uiState.value.currentScreen
        if (current is Screen.Paywall) {
            val returnScreen = current.returnScreen
            setScreen(returnScreen)
        } else {
            setScreen(Screen.List)
        }
    }

    fun simulatePurchase(currentTimeMillis: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPurchasing = true, purchaseErrorMessage = null) }
            val success = userPreferences.saveSubscriptionPurchase(currentTimeMillis)
            if (success) {
                val newSubState = SubscriptionState(
                    isPaid = true,
                    purchaseTimeMillis = currentTimeMillis,
                    nextPlanStartTimeMillis = currentTimeMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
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
                        Analytics.PARAM_PURCHASE_TIME to currentTimeMillis
                    )
                )

                dismissPaywall()
            } else {
                _uiState.update {
                    it.copy(
                        isPurchasing = false,
                        purchaseErrorMessage = "Failed to record purchase. Please try again."
                    )
                }
            }
        }
    }

    fun navigateBack() {
        val current = _uiState.value.currentScreen
        when (current) {
            is Screen.Detail -> setScreen(Screen.List)
            is Screen.Paywall -> dismissPaywall()
            is Screen.List -> { /* Already at root */ }
        }
    }

    private fun setScreen(screen: Screen) {
        when (screen) {
            is Screen.List -> {
                savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_LIST
                savedStateHandle.remove<String>(KEY_SELECTED_KITCHEN_ID)
                _uiState.update { it.copy(currentScreen = Screen.List) }
                analytics.logEvent(Analytics.EVENT_KITCHEN_LIST_VIEWED)
            }
            is Screen.Detail -> {
                savedStateHandle[KEY_SCREEN_TYPE] = SCREEN_TYPE_DETAIL
                savedStateHandle[KEY_SELECTED_KITCHEN_ID] = screen.kitchenId
                _uiState.update { it.copy(currentScreen = screen) }
            }
            is Screen.Paywall -> {
                navigateToPaywall(screen.returnScreen, screen.source)
            }
        }
    }

    private fun refreshSubscriptionState() {
        val subState = userPreferences.getSubscriptionState()
        val launches = userPreferences.getLaunchCount()
        _uiState.update { it.copy(subscriptionState = subState, launchCount = launches) }
    }

    companion object {
        private const val KEY_SCREEN_TYPE = "current_screen_type"
        private const val KEY_SELECTED_KITCHEN_ID = "selected_kitchen_id"
        private const val KEY_PAYWALL_SOURCE = "paywall_source"
        private const val KEY_PAYWALL_RETURN_TYPE = "paywall_return_type"

        private const val SCREEN_TYPE_LIST = "LIST"
        private const val SCREEN_TYPE_DETAIL = "DETAIL"
        private const val SCREEN_TYPE_PAYWALL = "PAYWALL"
    }

    class Factory(
        private val repository: KitchenRepository,
        private val userPreferences: UserPreferences,
        private val analytics: Analytics,
        private val savedStateHandle: SavedStateHandle
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TiffinViewModel(repository, userPreferences, analytics, savedStateHandle) as T
        }
    }
}
