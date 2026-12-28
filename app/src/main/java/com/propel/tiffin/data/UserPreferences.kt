package com.propel.tiffin.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SubscriptionState(
    val isPaid: Boolean,
    val purchaseTimeMillis: Long,
    val nextPlanStartTimeMillis: Long
)

interface UserPreferencesStore {
    suspend fun incrementLaunchCount(): Int
    fun getLaunchCount(): Int
    fun getSubscriptionState(): SubscriptionState
    suspend fun saveSubscriptionPurchase(timestampMillis: Long): Boolean
}

class UserPreferences(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : UserPreferencesStore {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "tiffin_user_prefs"
        private const val KEY_LAUNCH_COUNT = "launch_count"
        private const val KEY_IS_PAID = "is_paid"
        private const val KEY_PURCHASE_TIME_MILLIS = "purchase_time_millis"
        private const val KEY_NEXT_PLAN_START_TIME_MILLIS = "next_plan_start_time_millis"
        const val TWENTY_FOUR_HOURS_MILLIS = 86_400_000L
    }

    /**
     * Increments fresh launcher launch count synchronously on the I/O dispatcher.
     * Returns the new launch count after durable disk commit.
     */
    override suspend fun incrementLaunchCount(): Int = withContext(dispatcher) {
        val current = prefs.getInt(KEY_LAUNCH_COUNT, 0)
        val newCount = current + 1
        val success = prefs.edit().putInt(KEY_LAUNCH_COUNT, newCount).commit()
        if (!success) {
            throw IllegalStateException("Failed to persist launch count durable update.")
        }
        newCount
    }

    override fun getLaunchCount(): Int {
        return prefs.getInt(KEY_LAUNCH_COUNT, 0)
    }

    override fun getSubscriptionState(): SubscriptionState {
        val isPaid = prefs.getBoolean(KEY_IS_PAID, false)
        val purchaseTimeMillis = prefs.getLong(KEY_PURCHASE_TIME_MILLIS, 0L)
        val nextPlanStartTimeMillis = prefs.getLong(KEY_NEXT_PLAN_START_TIME_MILLIS, 0L)
        return SubscriptionState(
            isPaid = isPaid,
            purchaseTimeMillis = purchaseTimeMillis,
            nextPlanStartTimeMillis = nextPlanStartTimeMillis
        )
    }

    /**
     * Persists simulated subscription entitlement durably off the main thread.
     * Returns true if commit succeeded.
     */
    override suspend fun saveSubscriptionPurchase(timestampMillis: Long): Boolean = withContext(dispatcher) {
        val nextPlanStartTime = timestampMillis + TWENTY_FOUR_HOURS_MILLIS
        prefs.edit()
            .putBoolean(KEY_IS_PAID, true)
            .putLong(KEY_PURCHASE_TIME_MILLIS, timestampMillis)
            .putLong(KEY_NEXT_PLAN_START_TIME_MILLIS, nextPlanStartTime)
            .commit()
    }

    suspend fun clearDataForTesting(): Boolean = withContext(dispatcher) {
        prefs.edit().clear().commit()
    }
}
