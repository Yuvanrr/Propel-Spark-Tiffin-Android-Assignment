package com.propel.tiffin.ui

import com.propel.tiffin.data.Kitchen
import com.propel.tiffin.data.SubscriptionState

sealed interface Screen {
    object List : Screen
    data class Detail(val kitchenId: String) : Screen
    data class Paywall(val returnScreen: Screen, val source: PaywallSource) : Screen
}

enum class PaywallSource {
    AUTO_THIRD_LAUNCH,
    SUBSCRIBE_TAP
}

sealed interface KitchensUiState {
    object Loading : KitchensUiState
    data class Success(val kitchens: List<Kitchen>) : KitchensUiState
    data class Error(val message: String) : KitchensUiState
}

data class TiffinUiState(
    val currentScreen: Screen = Screen.List,
    val kitchensUiState: KitchensUiState = KitchensUiState.Loading,
    val subscriptionState: SubscriptionState = SubscriptionState(isPaid = false, purchaseTimeMillis = 0L, nextPlanStartTimeMillis = 0L),
    val launchCount: Int = 0,
    val purchaseErrorMessage: String? = null,
    val isPurchasing: Boolean = false
)
