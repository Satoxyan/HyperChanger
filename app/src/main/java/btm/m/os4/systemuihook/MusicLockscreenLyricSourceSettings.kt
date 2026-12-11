// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.libxposed.service.XposedService
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Which online catalogues may answer, and in what order - one list, every player.
 *
 * The order is the priority: the first two are searched together and the first is preferred, the
 * rest one after another. A source switched off keeps its place in the list and is skipped.
 *
 * This replaces the per-player order HyperChanger used to keep (a player's own catalogue first):
 * a single list cannot say "depends on the player", and being able to put lrc.red or Musixmatch
 * above QQ for Indonesian and western songs is what this setting is for.
 */
internal const val KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES = "lockscreen_music_lyric_sources"

internal data class LyricSourceEntry(val id: String, val labelKey: String, val labelFallback: String)

internal val LYRIC_SOURCE_ENTRIES = listOf(
    LyricSourceEntry("qq", "hmcSrcQQ", "QQ 音乐"),
    LyricSourceEntry("netease", "hmcSrcNetease", "网易云音乐"),
    LyricSourceEntry("musixmatch", "hmcMusixmatch", "Musixmatch"),
    LyricSourceEntry("lrcred", "hmcLrcRed", "lrc.red"),
    LyricSourceEntry("youlyplus", "hmcSrcYouLyPlus", "YouLyPlus"),
    LyricSourceEntry("unison", "hmcSrcUnison", "Unison"),
    LyricSourceEntry("paxsenix", "hmcSrcPaxsenix", "Paxsenix"),
    LyricSourceEntry("betterlyric", "hmcSrcBetterLyric", "BetterLyric"),
    LyricSourceEntry("kuwo", "hmcSrcKuwo", "酷我音乐"),
    LyricSourceEntry("kugou", "hmcSrcKugou", "酷狗音乐"),
    LyricSourceEntry("lrclib", "hmcSrcLrclib", "LrcLib"),
)

internal data class MusicLockscreenLyricSourceSettings(
    val order: List<String> = LYRIC_SOURCE_ENTRIES.map { it.id },
    val off: Set<String> = emptySet(),
) {
    fun enabled(id: String) = id !in off

    /** Known ids only, no duplicates, a source missing from the list put back at its default. */
    fun normalized(): MusicLockscreenLyricSourceSettings {
        val known = LYRIC_SOURCE_ENTRIES.map { it.id }
        val kept = LinkedHashSet<String>()
        order.forEach { id ->
            val clean = id.trim().lowercase()
            if (clean in known) kept += clean
        }
        LYRIC_SOURCE_ENTRIES.forEach { if (it.id !in kept) kept += it.id }
        return MusicLockscreenLyricSourceSettings(kept.toList(),
            off.map { it.trim().lowercase() }.filter { it in kept }.toSet())
    }

    fun json() = JSONObject().put("order", JSONArray(order))
        .put("off", JSONArray(off.sorted())).toString()

    companion object {
        fun parse(raw: String?): MusicLockscreenLyricSourceSettings {
            val j = runCatching { JSONObject(raw.orEmpty()) }.getOrDefault(JSONObject())
            val order = j.optJSONArray("order")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }
            }
            val off = j.optJSONArray("off")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }.toSet()
            }
            // Written by the first build of these switches: two booleans and no order.
            val legacy = mutableSetOf<String>()
            if (j.has("musixmatch") && !j.optBoolean("musixmatch", true)) legacy += "musixmatch"
            if (j.has("lrcred") && !j.optBoolean("lrcred", true)) legacy += "lrcred"
            return MusicLockscreenLyricSourceSettings(
                order ?: MusicLockscreenLyricSourceSettings().order,
                (off ?: emptySet()) + legacy).normalized()
        }
    }
}

internal fun readMusicLockscreenLyricSourceSettings(p: SharedPreferences) =
    MusicLockscreenLyricSourceSettings.parse(p.getString(KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES, null))

internal class MusicLockscreenLyricSourceSettingsStore(context: Context) {
    private val local = context.getSharedPreferences(REMOTE_PREFERENCE_GROUP, Context.MODE_PRIVATE)
    var settings = readMusicLockscreenLyricSourceSettings(local); private set
    fun syncRemote(service: XposedService) {
        val remote = service.getRemotePreferences(REMOTE_PREFERENCE_GROUP)
        settings = readMusicLockscreenLyricSourceSettings(
            if (local.contains(KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES)) local else remote)
        write(local); write(remote)
    }
    fun update(service: XposedService?, value: MusicLockscreenLyricSourceSettings) {
        settings = value.normalized(); write(local)
        service?.getRemotePreferences(REMOTE_PREFERENCE_GROUP)?.let(::write)
    }
    private fun write(p: SharedPreferences) {
        p.edit().putString(KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES, settings.json()).apply()
    }
}

internal fun completeMusicLockscreenLyricSourcePreset(values: JSONObject) {
    val settings = MusicLockscreenLyricSourceSettings.parse(
        values.optJSONObject(KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES)?.optString("value"))
    values.put(KEY_MUSIC_LOCKSCREEN_LYRIC_SOURCES,
        JSONObject().put("type", "string").put("value", settings.json()))
}

private val LyricDragHandleIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LyricDragHandle",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val stroke = SolidColor(Color.Black)
        for (y in floatArrayOf(7f, 12f, 17f)) {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(4.5f, y)
                lineTo(19.5f, y)
            }
        }
    }.build()
}

/**
 * The priority list on a page of its own: eleven rows do not belong under a switch in the lyrics
 * section, and the list is long enough now that it would push the rest of the lyrics settings
 * out of reach.
 */
@Composable
internal fun MusicLockscreenLyricSourcePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val service by HookApplication.service.collectAsStateWithLifecycle()
    val store = remember(context) { MusicLockscreenLyricSourceSettingsStore(context) }
    var value by remember { mutableStateOf(store.settings) }
    LaunchedEffect(service) { service?.let { store.syncRemote(it); value = store.settings } }
    fun update(next: MusicLockscreenLyricSourceSettings) {
        value = next.normalized(); store.update(service, value)
    }
    val rows = value.order.mapNotNull { id -> LYRIC_SOURCE_ENTRIES.firstOrNull { it.id == id } }
    AppPage(
        title = tr("hmcLyricPriority", "歌词来源优先级"),
        onBack = onBack,
        actions = {
            GlassToolbarIconButton(
                icon = MiuixIcons.Symbol.Refresh,
                description = tr("hmcLyricPriorityReset", "恢复默认顺序"),
                onClick = { update(MusicLockscreenLyricSourceSettings()) },
            )
        },
    ) { padding, scroll ->
        AppList(padding, scroll, 28) {
            item {
                Group(tr("hmcLyricPriority", "歌词来源优先级")) {
                    Column {
                        rows.forEachIndexed { index, entry ->
                            key(entry.id) {
                                LyricSourceOrderRow(
                                    entry = entry,
                                    index = index,
                                    count = rows.size,
                                    enabled = value.enabled(entry.id),
                                    onToggle = { on ->
                                        update(value.copy(
                                            off = if (on) value.off - entry.id
                                            else value.off + entry.id,
                                        ))
                                    },
                                    onSwap = { from, to ->
                                        val next = value.order.toMutableList()
                                        next.add(to, next.removeAt(from))
                                        update(value.copy(order = next))
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    tr("hmcLyricPriorityHint",
                        "从上到下依次尝试；前两项同时搜索，靠上的优先。关闭的来源保留位置但会被跳过。"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricSourceOrderRow(
    entry: LyricSourceEntry,
    index: Int,
    count: Int,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onSwap: (Int, Int) -> Unit,
) {
    // The row follows the finger and trades places when it has passed half of a neighbour; the
    // offset is then kept modulo one row, so the drag runs on across the list.
    var drag by remember(entry.id) { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    val currentIndex by rememberUpdatedState(index)
    val currentCount by rememberUpdatedState(count)
    val swap by rememberUpdatedState(onSwap)
    val haptic = LocalHapticFeedback.current

    InterfaceSwitchPreference(
        title = tr(entry.labelKey, entry.labelFallback),
        checked = enabled,
        onCheckedChange = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (drag != 0f) 1f else 0f)
            .offset { IntOffset(0, drag.roundToInt()) }
            .onSizeChanged { pitch = it.height.toFloat() },
        startAction = {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .pointerInput(entry.id) {
                        detectDragGestures(
                            onDragEnd = { drag = 0f },
                            onDragCancel = { drag = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                if (pitch > 0f) {
                                    drag += amount.y
                                    var at = currentIndex
                                    while (drag > pitch / 2 && at + 1 < currentCount) {
                                        swap(at, at + 1); drag -= pitch; at++
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    while (drag < -pitch / 2 && at > 0) {
                                        swap(at, at - 1); drag += pitch; at--
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = LyricDragHandleIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                )
            }
        },
    )
}
