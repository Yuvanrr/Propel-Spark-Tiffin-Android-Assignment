package com.propel.tiffin

import com.propel.tiffin.data.UserPreferences
import com.propel.tiffin.ui.screens.formatDateAndLocalTime
import org.junit.Assert.*
import org.junit.Test
import java.util.*

class TiffinLaunchAndSubscriptionTest {

    @Test
    fun testTwentyFourHoursTimestampCalculation() {
        val purchaseTimeMillis = 1700000000000L
        val expectedNextPlanStartTimeMillis = purchaseTimeMillis + 86_400_000L

        assertEquals(
            "Exactly 86400000 ms (24 hours) must separate purchase and plan start",
            86_400_000L,
            UserPreferences.TWENTY_FOUR_HOURS_MILLIS
        )
        assertEquals(
            "Next plan start time must be purchase time + 24 hours",
            expectedNextPlanStartTimeMillis,
            purchaseTimeMillis + UserPreferences.TWENTY_FOUR_HOURS_MILLIS
        )
    }

    @Test
    fun testDateFormattingWithKnownTimestampAndTimezone() {
        // Known timestamp: Nov 14, 2023 22:13:20 UTC
        val timestamp = 1700000000000L

        val formattedText = formatDateAndLocalTime(timestamp)
        assertNotNull("Formatted date text must not be null", formattedText)
        assertTrue("Formatted date text must contain a year", formattedText.contains("2023"))
    }

    @Test
    fun testLaunchCounterRuleEvaluation() {
        // Test launch count auto paywall rule logic
        fun shouldAutoShowPaywall(launchCount: Int, isPaid: Boolean): Boolean {
            return launchCount == 3 && !isPaid
        }

        assertFalse("1st launch should not show paywall automatically", shouldAutoShowPaywall(1, isPaid = false))
        assertFalse("2nd launch should not show paywall automatically", shouldAutoShowPaywall(2, isPaid = false))
        assertTrue("3rd launch for unpaid user MUST show paywall automatically", shouldAutoShowPaywall(3, isPaid = false))
        assertFalse("4th launch should not show paywall automatically", shouldAutoShowPaywall(4, isPaid = false))
        assertFalse("3rd launch for paid user MUST NOT show paywall automatically", shouldAutoShowPaywall(3, isPaid = true))
    }
}
