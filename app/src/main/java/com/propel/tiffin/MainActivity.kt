package com.propel.tiffin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.AbstractSavedStateViewModelFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.propel.tiffin.analytics.LogcatAnalytics
import com.propel.tiffin.data.KitchenRepository
import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.ui.KitchensUiState
import com.propel.tiffin.ui.Screen
import com.propel.tiffin.ui.TiffinViewModel
import com.propel.tiffin.ui.screens.KitchenDetailScreen
import com.propel.tiffin.ui.screens.KitchenListScreen
import com.propel.tiffin.ui.screens.PaywallScreen
import com.propel.tiffin.ui.theme.TiffinTheme

class MainActivity : ComponentActivity() {

    private val userPreferences by lazy { UserPreferences(applicationContext) }
    private val repository by lazy { KitchenRepository(applicationContext) }
    private val analytics by lazy { LogcatAnalytics() }

    private val viewModel: TiffinViewModel by viewModels {
        object : AbstractSavedStateViewModelFactory(this@MainActivity, null) {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                key: String,
                modelClass: Class<T>,
                handle: SavedStateHandle
            ): T {
                return TiffinViewModel(
                    repository = repository,
                    userPreferences = userPreferences,
                    analytics = analytics,
                    savedStateHandle = handle
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Register fresh launcher launch if and only if savedInstanceState is null and Intent is LAUNCHER
        if (savedInstanceState == null) {
            if (isLauncherIntent(intent)) {
                viewModel.handleFreshLauncherLaunch()
            } else {
                viewModel.onInitialScreenEntered()
            }
        }

        setContent {
            TiffinTheme {
                val uiState by viewModel.uiState.collectAsState()

                BackHandler(enabled = uiState.currentScreen !is Screen.List) {
                    viewModel.navigateBack()
                }

                when (val screen = uiState.currentScreen) {
                    is Screen.List -> {
                        KitchenListScreen(
                            uiState = uiState,
                            onKitchenClick = { kitchen ->
                                viewModel.selectKitchen(kitchen)
                            },
                            onRetryClick = {
                                viewModel.retryLoadKitchens()
                            },
                            onOpenPaywallClick = {
                                viewModel.openPaywallFromList()
                            }
                        )
                    }
                    is Screen.Detail -> {
                        val kitchen = (uiState.kitchensUiState as? KitchensUiState.Success)
                            ?.kitchens
                            ?.firstOrNull { it.id == screen.kitchenId }

                        KitchenDetailScreen(
                            kitchen = kitchen,
                            uiState = uiState,
                            onBackClick = {
                                viewModel.navigateBack()
                            },
                            onSubscribeClick = {
                                viewModel.onSubscribeTappedFromDetail(screen.kitchenId)
                            }
                        )
                    }
                    is Screen.Paywall -> {
                        PaywallScreen(
                            uiState = uiState,
                            source = screen.source,
                            onDismissClick = {
                                viewModel.dismissPaywall()
                            },
                            onPurchaseClick = {
                                viewModel.simulatePurchase()
                            }
                        )
                    }
                }
            }
        }
    }

    private fun isLauncherIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action
        val categories = intent.categories
        return action == Intent.ACTION_MAIN && categories != null && categories.contains(Intent.CATEGORY_LAUNCHER)
    }
}
