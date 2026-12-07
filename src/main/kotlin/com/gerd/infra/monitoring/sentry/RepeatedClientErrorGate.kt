package com.gerd.infra.monitoring.sentry

import io.sentry.SentryEvent
import io.sentry.SentryLevel
import java.util.concurrent.ConcurrentHashMap

class RepeatedClientErrorGate(
    private val threshold: Int,
    private val windowMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Window(
        val startedAt: Long,
        val count: Int,
    )

    private val windows = ConcurrentHashMap<String, Window>()

    fun filter(event: SentryEvent): SentryEvent? {
        val throwable = event.throwable ?: return null
        if (ClientErrorFilter.isExcludedFromRepeatAlert(throwable)) return null

        val key = "${ClientErrorFilter.keyOf(throwable)}|${event.transaction ?: UNKNOWN_TRANSACTION}"
        val count = increment(key)
        if (count != threshold) return null

        event.level = SentryLevel.WARNING
        event.setTag(CLIENT_ERROR_TAG, "true")
        event.setTag(CLIENT_ERROR_COUNT_TAG, "$threshold in ${windowMillis / MILLIS_PER_SECOND}s")
        return event
    }

    private fun increment(key: String): Int {
        val now = clock()
        evictExpiredIfLarge(now)
        var count = 0
        windows.compute(key) { _, current ->
            val window = activeWindow(current, now)
            count = window.count + 1
            Window(window.startedAt, count)
        }
        return count
    }

    private fun activeWindow(
        current: Window?,
        now: Long,
    ): Window {
        if (current == null || now - current.startedAt >= windowMillis) return Window(now, 0)
        return current
    }

    private fun evictExpiredIfLarge(now: Long) {
        if (windows.size <= MAX_KEYS) return
        windows.entries.removeIf { now - it.value.startedAt >= windowMillis }
        if (windows.size > MAX_KEYS) windows.clear()
    }

    companion object {
        private const val MAX_KEYS = 1_000
        private const val MILLIS_PER_SECOND = 1_000
        private const val UNKNOWN_TRANSACTION = "unknown"
        const val CLIENT_ERROR_TAG = "client_error"
        const val CLIENT_ERROR_COUNT_TAG = "client_error_repeat"
    }
}
