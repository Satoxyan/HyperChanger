// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Serializes slow root config writes off the main thread and coalesces bursts of
 * settings updates into one staging run against the latest preferences.
 */
internal class NativeConfigStager(
    threadName: String,
    private val stage: () -> Boolean,
) {
    private val lock = Any()
    private val callbackHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, threadName).apply { isDaemon = true }
    }
    private var scheduled = false
    private val callbacks = mutableListOf<(Boolean) -> Unit>()

    fun request(onResult: ((Boolean) -> Unit)? = null) {
        synchronized(lock) {
            if (onResult != null) callbacks += onResult
            if (scheduled) return
            scheduled = true
        }
        executor.execute {
            val pendingCallbacks = synchronized(lock) {
                scheduled = false
                callbacks.toList().also { callbacks.clear() }
            }
            val result = runCatching(stage).getOrDefault(false)
            if (pendingCallbacks.isNotEmpty()) {
                callbackHandler.post { pendingCallbacks.forEach { it(result) } }
            }
        }
    }
}
