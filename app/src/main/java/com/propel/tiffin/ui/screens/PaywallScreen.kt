package com.propel.tiffin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.ui.PaywallSource
import com.propel.tiffin.ui.TiffinUiState
import com.propel.tiffin.ui.theme.VegGreen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallScreen(
    uiState: TiffinUiState,
    source: PaywallSource,
    onDismissClick: () -> Unit,
    onPurchaseClick: () -> Unit
) {
    val subscriptionState = uiState.subscriptionState
    val isPaid = subscriptionState.isPaid

    var quoteTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isPaid) {
        if (!isPaid) {
            while (true) {
                val now = System.currentTimeMillis()
                quoteTimeMillis = now
                val millisUntilNextMinute = 60_000L - (now % 60_000L)
                delay(millisUntilNextMinute)
            }
        }
    }

    val previewNextChargeMillis = quoteTimeMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS

    val formattedNextChargeDate = remember(isPaid, subscriptionState.nextPlanStartTimeMillis, previewNextChargeMillis) {
        val targetMillis = if (isPaid) subscriptionState.nextPlanStartTimeMillis else previewNextChargeMillis
        formatDateAndLocalTime(targetMillis)
    }

    val formattedPurchaseDate = remember(isPaid, subscriptionState.purchaseTimeMillis) {
        if (isPaid) formatDateAndLocalTime(subscriptionState.purchaseTimeMillis) else ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tiffin Premium", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onDismissClick) {
                        Icon(Icons.Default.Close, contentDescription = "Close Paywall")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = "Premium Badge",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (source == PaywallSource.AUTO_THIRD_LAUNCH) "Welcome Back! Unlock Tiffin Premium" else "Unlock Full Weekly Menus & Delivery Slots",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Get complete 7-day home kitchen menus and priority delivery windows across all 12 featured kitchens.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Plan Offer Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "₹1 Trial Offer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "24-Hour Trial",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isPaid) {
                                "₹1 trial activated on $formattedPurchaseDate. ₹249/month begins on $formattedNextChargeDate, 24 hours later."
                            } else {
                                "₹1 is charged now. If you start now, ₹249/month begins on $formattedNextChargeDate, 24 hours later."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Feature Highlights
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeatureRow("Complete 7-day weekly menu for all kitchens")
                    FeatureRow("2 sample delivery windows per kitchen")
                    FeatureRow("Survives app restarts, rotation, and force-stop")
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Disclaimer Box
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Demo Info",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Assignment Demo Notice: This subscription is simulated. No actual payment SDK is called and no money will be charged to your card or UPI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                uiState.purchaseErrorMessage?.let { errorMsg ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Bottom CTA Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isPaid) {
                    Button(
                        onClick = onDismissClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VegGreen)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Subscribed! Return to App", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onPurchaseClick,
                        enabled = !uiState.isPurchasing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (uiState.isPurchasing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Processing...")
                        } else {
                            Text("Start ₹1 Trial Now", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(onClick = onDismissClick) {
                        Text("Maybe Later", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = VegGreen,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

fun formatDateAndLocalTime(
    timestampMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault()
): String {
    if (timestampMillis <= 0L) return "N/A"
    val sdf = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", locale)
    sdf.timeZone = timeZone
    return sdf.format(Date(timestampMillis))
}
