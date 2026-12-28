package com.propel.tiffin.analytics

import android.util.Log

interface Analytics {
    fun logEvent(eventName: String, params: Map<String, Any> = emptyMap())

    companion object {
        const val EVENT_KITCHEN_LIST_VIEWED = "kitchen_list_viewed"
        const val EVENT_KITCHEN_SELECTED = "kitchen_selected"
        const val EVENT_PAYWALL_VIEWED = "paywall_viewed"
        const val EVENT_SUBSCRIPTION_PURCHASED = "subscription_purchased"

        const val PARAM_KITCHEN_ID = "kitchen_id"
        const val PARAM_KITCHEN_NAME = "kitchen_name"
        const val PARAM_PAYWALL_SOURCE = "paywall_source"
        const val PARAM_AMOUNT = "amount"
        const val PARAM_PURCHASE_TIME = "purchase_time"
    }
}

class LogcatAnalytics(
    private val tag: String = "TiffinAnalytics"
) : Analytics {
    override fun logEvent(eventName: String, params: Map<String, Any>) {
        val paramsFormatted = if (params.isEmpty()) "" else " | Params: $params"
        Log.i(tag, "[EVENT] $eventName$paramsFormatted")
    }
}
