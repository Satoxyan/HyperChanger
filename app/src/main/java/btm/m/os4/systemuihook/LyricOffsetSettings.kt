// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.Context
import android.content.SharedPreferences
import io.github.libxposed.service.XposedService
import org.json.JSONObject

internal const val KEY_LYRIC_OFFSETS = "lockscreen_music_lyric_offsets"
internal const val LYRIC_OFFSET_MIN_MS = -5000
internal const val LYRIC_OFFSET_MAX_MS = 5000

/** Providers offered beside the cached songs; ids match LockLyrics.srcName(). */
internal val LYRIC_OFFSET_PROVIDERS: List<LyricSourceEntry> = LYRIC_SOURCE_ENTRIES + listOf(
    LyricSourceEntry("amll", "lyricSrcAmll", "AMLL"),
    LyricSourceEntry("ttmlhub", "lyricSrcHub", "TTML Hub"),
    LyricSourceEntry("lyricon", "lyricSrcLyricon", "Lyricon"),
    LyricSourceEntry("local", "lyricSrcLocal", "Local file"),
    LyricSourceEntry("session", "lyricSrcSession", "Session"),
)

/** Per-song, per-provider lyric timing offsets in milliseconds. */
internal data class LyricOffsetSettings(val offsets: Map<String, Int> = emptyMap()) {
    private fun normalizedKey(key: String) = key.trim().lowercase()

    fun offset(provider: String, title: String): Int {
        val target = normalizedKey("$provider|$title")
        return offsets.entries.firstOrNull { normalizedKey(it.key) == target }?.value ?: 0
    }

    fun withOffset(provider: String, title: String, ms: Int): LyricOffsetSettings {
        val p = provider.trim().lowercase()
        val t = title.trim()
        if (p.isEmpty() || t.isEmpty()) return this
        val target = normalizedKey("$p|$t")
        val rest = offsets.filterKeys { normalizedKey(it) != target }
        val value = ms.coerceIn(LYRIC_OFFSET_MIN_MS, LYRIC_OFFSET_MAX_MS)
        return LyricOffsetSettings(if (value == 0) rest else rest + ("$p|$t" to value))
    }

    fun remove(provider: String, title: String) = withOffset(provider, title, 0)

    fun json(): String = JSONObject().also { out ->
        offsets.forEach { (key, value) -> out.put(key, value) }
    }.toString()

    companion object {
        fun parse(raw: String?): LyricOffsetSettings {
            val json = runCatching { JSONObject(raw.orEmpty()) }.getOrDefault(JSONObject())
            val out = LinkedHashMap<String, Int>()
            json.keys().forEach { rawKey ->
                val key = rawKey.trim()
                val bar = key.indexOf('|')
                val value = json.optInt(rawKey, 0)
                if (bar in 1 until key.length - 1 && value != 0) {
                    out[key] = value.coerceIn(LYRIC_OFFSET_MIN_MS, LYRIC_OFFSET_MAX_MS)
                }
            }
            return LyricOffsetSettings(out)
        }
    }
}

internal fun readLyricOffsetSettings(p: SharedPreferences) =
    LyricOffsetSettings.parse(p.getString(KEY_LYRIC_OFFSETS, null))

internal class LyricOffsetSettingsStore(context: Context) {
    private val local = context.getSharedPreferences(REMOTE_PREFERENCE_GROUP, Context.MODE_PRIVATE)
    var settings = readLyricOffsetSettings(local)
        private set

    fun syncRemote(service: XposedService) {
        val remote = service.getRemotePreferences(REMOTE_PREFERENCE_GROUP)
        settings = readLyricOffsetSettings(
            if (local.contains(KEY_LYRIC_OFFSETS)) local else remote)
        write(local); write(remote)
    }

    fun update(service: XposedService?, value: LyricOffsetSettings) {
        settings = value
        write(local)
        service?.getRemotePreferences(REMOTE_PREFERENCE_GROUP)?.let(::write)
    }

    private fun write(p: SharedPreferences) {
        p.edit().putString(KEY_LYRIC_OFFSETS, settings.json()).apply()
    }
}

internal fun completeLyricOffsetPreset(values: JSONObject) {
    val settings = LyricOffsetSettings.parse(
        values.optJSONObject(KEY_LYRIC_OFFSETS)?.optString("value"))
    values.put(KEY_LYRIC_OFFSETS,
        JSONObject().put("type", "string").put("value", settings.json()))
}
