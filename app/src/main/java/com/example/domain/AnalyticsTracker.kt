package com.example.domain

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AnalyticsEvent(
    val name: String,
    val properties: Map<String, String>,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Structured snake_case analytics logger for ShiftSleep growth & retention KPIs.
 * Zero ad-tracking SDKs on sleep screens (privacy-first compliance).
 */
object AnalyticsTracker {
    private const val TAG = "ShiftSleepAnalytics"
    private val _events = MutableStateFlow<List<AnalyticsEvent>>(emptyList())
    val events: StateFlow<List<AnalyticsEvent>> = _events.asStateFlow()

    fun track(eventName: String, properties: Map<String, String> = emptyMap()) {
        val evt = AnalyticsEvent(eventName, properties)
        _events.value = (_events.value + evt).takeLast(100)
        Log.d(TAG, "event=$eventName props=$properties")
    }
}
