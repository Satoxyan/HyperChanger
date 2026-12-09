// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.Context
import android.content.SharedPreferences
import io.github.libxposed.service.XposedService
import org.json.JSONObject

/**
 * Keep the lockscreen clock depth effect on even when the system decides to drop it.
 *
 * HyperOS turns the depth layout off while media is presented on the lockscreen, which is why
 * the lockscreen capsule can leave the clock without its wallpaper cut-out. The module already
 * forces the panel flags for the depth-limit workaround; this switch exposes the same forcing on
 * its own.
 */
internal const val KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH = "lockscreen_force_clock_depth"

internal fun readLockscreenForceClockDepth(preferences: SharedPreferences): Boolean =
    preferences.getBoolean(KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH, false)

internal fun completeLockscreenForceDepthPreset(values: JSONObject) {
    if (!values.has(KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH)) {
        values.put(
            KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH,
            JSONObject().put("type", "boolean").put("value", false),
        )
    }
}

internal class LockscreenForceDepthSettingsStore(private val local: SharedPreferences) {
    constructor(context: Context) :
        this(context.getSharedPreferences(REMOTE_PREFERENCE_GROUP, Context.MODE_PRIVATE))

    var enabled: Boolean = readLockscreenForceClockDepth(local)
        private set

    fun syncRemote(service: XposedService) =
        syncPreferences(service.getRemotePreferences(REMOTE_PREFERENCE_GROUP))

    internal fun syncPreferences(remote: SharedPreferences) {
        enabled = if (local.contains(KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH)) {
            readLockscreenForceClockDepth(local)
        } else {
            readLockscreenForceClockDepth(remote)
        }
        write(local)
        write(remote)
    }

    fun update(service: XposedService?, value: Boolean) {
        enabled = value
        write(local)
        service?.getRemotePreferences(REMOTE_PREFERENCE_GROUP)?.let(::write)
    }

    fun reload() {
        enabled = readLockscreenForceClockDepth(local)
    }

    private fun write(preferences: SharedPreferences) {
        preferences.edit().putBoolean(KEY_LOCKSCREEN_FORCE_CLOCK_DEPTH, enabled).apply()
    }
}
