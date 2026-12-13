// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.Context
import android.content.SharedPreferences
import io.github.libxposed.service.XposedService
import org.json.JSONObject

internal const val KEY_LYRIC_SOURCE_OFFSET_DP = "lockscreen_music_lyrics_source_offset_dp"
internal const val LYRIC_SOURCE_OFFSET_MIN_DP = -160f
internal const val LYRIC_SOURCE_OFFSET_MAX_DP = 160f

/** Where the provider footnote sat before it became a slider; the default is that place. */
internal const val LYRIC_SOURCE_OFFSET_DEFAULT_DP = 7f

internal fun readLyricSourceOffsetDp(p: SharedPreferences): Float {
    val value = p.getFloat(KEY_LYRIC_SOURCE_OFFSET_DP, LYRIC_SOURCE_OFFSET_DEFAULT_DP)
    return if (value.isFinite()) {
        value.coerceIn(LYRIC_SOURCE_OFFSET_MIN_DP, LYRIC_SOURCE_OFFSET_MAX_DP)
    } else LYRIC_SOURCE_OFFSET_DEFAULT_DP
}

/** Used for untouched settings and older presets as well as the live settings reader. */
internal fun completeLyricSourceOffsetPreset(values: JSONObject) {
    if (!values.has(KEY_LYRIC_SOURCE_OFFSET_DP)) {
        values.put(KEY_LYRIC_SOURCE_OFFSET_DP, JSONObject().put("type", "float")
            .put("value", LYRIC_SOURCE_OFFSET_DEFAULT_DP.toDouble()))
    }
}

internal class LyricSourceOffsetSettingsStore(context: Context) {
    private val local = context.getSharedPreferences(REMOTE_PREFERENCE_GROUP, Context.MODE_PRIVATE)
    var offsetDp = readLyricSourceOffsetDp(local)
        private set

    fun syncRemote(service: XposedService) =
        syncPreferences(service.getRemotePreferences(REMOTE_PREFERENCE_GROUP))

    internal fun syncPreferences(remote: SharedPreferences) {
        // Offline edits win, then the remote's; nothing either side means the default stands.
        offsetDp = when {
            local.contains(KEY_LYRIC_SOURCE_OFFSET_DP) -> readLyricSourceOffsetDp(local)
            remote.contains(KEY_LYRIC_SOURCE_OFFSET_DP) -> readLyricSourceOffsetDp(remote)
            else -> offsetDp
        }
        write(local)
        write(remote)
    }

    fun update(service: XposedService?, value: Float) {
        offsetDp = if (value.isFinite()) {
            value.coerceIn(LYRIC_SOURCE_OFFSET_MIN_DP, LYRIC_SOURCE_OFFSET_MAX_DP)
        } else offsetDp
        write(local)
        service?.getRemotePreferences(REMOTE_PREFERENCE_GROUP)?.let(::write)
    }

    private fun write(p: SharedPreferences) {
        p.edit().putFloat(KEY_LYRIC_SOURCE_OFFSET_DP, offsetDp).apply()
    }
}
