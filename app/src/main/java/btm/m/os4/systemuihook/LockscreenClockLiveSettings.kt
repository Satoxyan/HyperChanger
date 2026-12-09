// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Process cache for the clock preferences that the lockscreen/AOD draw and layout hooks read
 * on every frame. Settings.System reads are synchronous provider calls; doing them from
 * TimeView.onDraw or setClockViewRect puts a binder round trip on the render path. Prime once
 * and refresh from a content observer instead.
 */
internal object LockscreenClockLiveSettings {
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val lock = Any()

    @Volatile private var observerRegistered = false
    @Volatile private var preferences: SharedPreferences? = null
    @Volatile private var cachedAvoidanceEnabled: Boolean? = null
    @Volatile private var cachedHorizontalEnabled: Boolean? = null
    @Volatile private var cachedHorizontalOffset: Float? = null

    fun avoidanceEnabled(context: Context?, preferences: SharedPreferences?): Boolean {
        ensureObserver(context, preferences)
        cachedAvoidanceEnabled?.let { return it }
        val value = readLockscreenClockAvoidanceEnabled(context, preferences)
        cachedAvoidanceEnabled = value
        return value
    }

    fun horizontalEnabled(context: Context?, preferences: SharedPreferences?): Boolean {
        ensureObserver(context, preferences)
        cachedHorizontalEnabled?.let { return it }
        val value = readLockscreenClockHorizontalEnabled(context, preferences)
        cachedHorizontalEnabled = value
        return value
    }

    fun horizontalOffset(context: Context?): Float {
        ensureObserver(context, null)
        cachedHorizontalOffset?.let { return it }
        val value = context?.let(::readLockscreenClockHorizontalOffset) ?: 0f
        cachedHorizontalOffset = value
        return value
    }

    private fun ensureObserver(context: Context?, preferences: SharedPreferences?) {
        if (preferences != null) this.preferences = preferences
        if (context == null) return
        if (observerRegistered) return
        synchronized(lock) {
            if (observerRegistered) return
            val appContext = context.applicationContext ?: context
            runCatching {
                val observer = object : ContentObserver(mainHandler) {
                    override fun onChange(selfChange: Boolean) {
                        refresh(appContext)
                    }
                }
                val resolver = appContext.contentResolver
                listOf(
                    Settings.System.getUriFor(KEY_LOCKSCREEN_CLOCK_AVOIDANCE_SYSTEM),
                    Settings.System.getUriFor(KEY_LOCKSCREEN_CLOCK_HORIZONTAL_ENABLED_SYSTEM),
                    Settings.System.getUriFor(KEY_LOCKSCREEN_CLOCK_HORIZONTAL_OFFSET),
                ).forEach { uri ->
                    resolver.registerContentObserver(uri, false, observer)
                }
                observerRegistered = true
                // A value may have been cached before the observer existed (or from preferences
                // alone); re-read once now that changes will actually be delivered.
                refresh(appContext)
            }
        }
    }

    private fun refresh(context: Context) {
        val prefs = preferences
        cachedAvoidanceEnabled = readLockscreenClockAvoidanceEnabled(context, prefs)
        cachedHorizontalEnabled = readLockscreenClockHorizontalEnabled(context, prefs)
        cachedHorizontalOffset = readLockscreenClockHorizontalOffset(context)
    }
}
