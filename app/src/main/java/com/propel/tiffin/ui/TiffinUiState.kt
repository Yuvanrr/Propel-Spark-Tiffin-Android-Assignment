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
    object Empty : KitchensUiState
    data class Success(val kitchens: List<Kitchen>) : KitchensUiState
    data class Error(val message: String) : KitchensUiState
}

data class TiffinUiState(
    val currentScreen: Screen = Screen.List,
    val kitchensUiState: KitchensUiState = KitchensUiState.Loading,
    val subscriptionState: SubscriptionState = SubscriptionState(
        isPaid = false,
        purchaseTimeMillis = 0L,
        nextPlanStartTimeMillis = 0L
    ),
    val launchCount: Int = 0,
    val purchaseErrorMessage: String? = null,
    val isPurchasing: Boolean = false
)

object TiffinLaunchPolicy {
    fun shouldAutoShowPaywall(launchCount: Int, isPaid: Boolean): Boolean {
        return launchCount == 3 && !isPaid
    }

    fun sanitizeReturnScreen(returnScreen: Screen): Screen {
        return when (returnScreen) {
            is Screen.Detail -> if (returnScreen.kitchenId.isNotBlank()) returnScreen else Screen.List
            is Screen.List -> Screen.List
            is Screen.Paywall -> Screen.List
        }
    }

    fun reconcileRestoredScreen(savedScreen: Screen, isPaid: Boolean): Screen {
        return when (savedScreen) {
            is Screen.Detail -> sanitizeReturnScreen(savedScreen)
            is Screen.Paywall -> {
                val validReturn = sanitizeReturnScreen(savedScreen.returnScreen)
                if (isPaid) validReturn else savedScreen.copy(returnScreen = validReturn)
            }
            is Screen.List -> Screen.List
        }
    }
}
