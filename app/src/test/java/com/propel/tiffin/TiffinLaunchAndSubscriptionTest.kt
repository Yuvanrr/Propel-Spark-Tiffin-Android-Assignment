package com.propel.tiffin

import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.ui.PaywallSource
import com.propel.tiffin.ui.Screen
import com.propel.tiffin.ui.TiffinLaunchPolicy
import com.propel.tiffin.ui.screens.formatDateAndLocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class TiffinLaunchAndSubscriptionTest {

    @Test
    fun twentyFourHoursConstantMatchesExactMilliseconds() {
        val purchaseTimeMillis = 1700000000000L
        val expectedNextPlanStartTimeMillis = purchaseTimeMillis + 86_400_000L

        assertEquals(86_400_000L, UserPreferences.TWENTY_FOUR_HOURS_MILLIS)
        assertEquals(
            expectedNextPlanStartTimeMillis,
            purchaseTimeMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
        )
    }

    @Test
    fun dateFormattingMatchesExactExpectedStringInFixedTimezones() {
        // 1700000000000 ms == Tuesday, November 14, 2023 at 10:13:20 PM UTC
        val purchaseTimeMillis = 1700000000000L
        val nextStartMillis = purchaseTimeMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS

        val utcFormatted = formatDateAndLocalTime(
            timestampMillis = purchaseTimeMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US
        )
        assertEquals("Tuesday, November 14, 2023 at 10:13 PM", utcFormatted)

        val utcNextFormatted = formatDateAndLocalTime(
            timestampMillis = nextStartMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US
        )
        assertEquals("Wednesday, November 15, 2023 at 10:13 PM", utcNextFormatted)

        val istFormatted = formatDateAndLocalTime(
            timestampMillis = purchaseTimeMillis,
            timeZone = TimeZone.getTimeZone("Asia/Kolkata"),
            locale = Locale.US
        )
        assertEquals("Wednesday, November 15, 2023 at 3:43 AM", istFormatted)
    }

    @Test
    fun launchPolicyAutoShowsPaywallOnlyOnThirdFreshUnpaidLaunch() {
        assertFalse(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 1, isPaid = false))
        assertFalse(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 2, isPaid = false))
        assertTrue(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 3, isPaid = false))
        assertFalse(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 4, isPaid = false))
        assertFalse(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 3, isPaid = true))
        assertFalse(TiffinLaunchPolicy.shouldAutoShowPaywall(launchCount = 4, isPaid = true))
    }

    @Test
    fun restoreReconciliationPreventsStalePaywallForPaidUsersAndSanitizesBlankDetail() {
        val listPaywall = Screen.Paywall(returnScreen = Screen.List, source = PaywallSource.AUTO_THIRD_LAUNCH)
        val detailPaywall = Screen.Paywall(returnScreen = Screen.Detail("k1"), source = PaywallSource.SUBSCRIBE_TAP)
        val blankDetailPaywall = Screen.Paywall(returnScreen = Screen.Detail(""), source = PaywallSource.SUBSCRIBE_TAP)

        assertEquals(Screen.List, TiffinLaunchPolicy.reconcileRestoredScreen(listPaywall, isPaid = true))
        assertEquals(Screen.Detail("k1"), TiffinLaunchPolicy.reconcileRestoredScreen(detailPaywall, isPaid = true))
        assertEquals(Screen.List, TiffinLaunchPolicy.reconcileRestoredScreen(blankDetailPaywall, isPaid = true))

        assertEquals(listPaywall, TiffinLaunchPolicy.reconcileRestoredScreen(listPaywall, isPaid = false))
        assertEquals(
            Screen.Paywall(returnScreen = Screen.List, source = PaywallSource.SUBSCRIBE_TAP),
            TiffinLaunchPolicy.reconcileRestoredScreen(blankDetailPaywall, isPaid = false)
        )
        assertEquals(Screen.List, TiffinLaunchPolicy.reconcileRestoredScreen(Screen.Detail(""), isPaid = false))
    }
}
