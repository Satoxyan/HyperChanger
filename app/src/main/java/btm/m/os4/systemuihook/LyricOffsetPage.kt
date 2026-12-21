// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONArray
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class CachedLyricSong(val title: String, val artist: String, val source: String)

private fun parseCachedLyrics(raw: String?): List<CachedLyricSong> = runCatching {
    val array = JSONArray(raw.orEmpty())
    buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            add(CachedLyricSong(
                title,
                item.optString("artist").trim(),
                item.optString("source").trim().ifEmpty { "none" },
            ))
        }
    }
}.getOrDefault(emptyList())

private fun requestCachedLyrics(context: Context, onResult: (List<CachedLyricSong>) -> Unit) {
    val receipt = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val raw = getResultExtras(false)?.getString("cached") ?: return
            onResult(parseCachedLyrics(raw))
        }
    }
    context.sendOrderedBroadcast(
        Intent(btm.m.os4.systemuihook.hypermusiccover.next.Main.ACTION)
            .setPackage("com.android.systemui")
            .putExtra("op", "lyriccache")
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        null, HmcConflictMonitor.identityOptions(), receipt, null, 0, null, null,
    )
}

private fun offsetProviderLabel(id: String): String =
    LYRIC_OFFSET_PROVIDERS.firstOrNull { it.id == id }
        ?.let { tr(it.labelKey, it.labelFallback) } ?: id

@Composable
internal fun LyricOffsetPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val service by HookApplication.service.collectAsStateWithLifecycle()
    val store = remember(context) { LyricOffsetSettingsStore(context) }
    var value by remember { mutableStateOf(store.settings) }
    LaunchedEffect(service) { service?.let { store.syncRemote(it); value = store.settings } }

    var cached by remember { mutableStateOf<List<CachedLyricSong>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(LYRIC_OFFSET_PROVIDERS.first().id) }

    fun selectEntry(entry: CachedLyricSong) {
        title = entry.title
        artist = entry.artist
        if (LYRIC_OFFSET_PROVIDERS.any { it.id == entry.source }) provider = entry.source
    }

    fun refreshCache() {
        requestCachedLyrics(context) { list ->
            cached = list
            if (title.isBlank() && list.isNotEmpty()) selectEntry(list[0])
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            refreshCache()
            kotlinx.coroutines.delay(1000)
        }
    }

    fun update(next: LyricOffsetSettings) {
        value = next
        store.update(service, next)
    }

    val options = buildList {
        if (title.isNotBlank() && cached.none { it.title == title }) {
            add(CachedLyricSong(title, artist, provider))
        }
        addAll(cached)
    }
    val songIndex = options.indexOfFirst { it.title == title }.coerceAtLeast(0)
    val providerIndex = LYRIC_OFFSET_PROVIDERS.indexOfFirst { it.id == provider }.coerceAtLeast(0)
    val offset = value.offset(provider, title)
    val hasSong = title.isNotBlank()

    fun saveOffset(ms: Int) {
        if (!hasSong) return
        update(value.withOffset(provider, title, ms))
    }

    AppPage(
        title = tr("hmcLyricOffset", "歌词偏移"),
        onBack = onBack,
        actions = {
            GlassToolbarIconButton(
                icon = MiuixIcons.Symbol.Refresh,
                description = tr("hmcLyricOffsetRefresh", "刷新已缓存歌曲"),
                onClick = { refreshCache() },
            )
        },
    ) { padding, scroll ->
        AppList(padding, scroll, 28) {
            if (cached.isEmpty()) {
                item {
                    Text(
                        tr("hmcLyricOffsetEmpty", "播放一首有歌词的歌曲后，这里会列出已缓存的歌曲"),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            } else {
                item {
                    Group(tr("hmcLyricOffsetSong", "已缓存歌曲")) {
                        OverlayDropdownPreference(
                            title = tr("hmcLyricOffsetSong", "已缓存歌曲"),
                            items = options.map { entry ->
                                if (entry.artist.isNotBlank()) "${entry.title} — ${entry.artist}"
                                else entry.title
                            },
                            selectedIndex = songIndex,
                            onSelectedIndexChange = { index ->
                                options.getOrNull(index)?.let(::selectEntry)
                            },
                        )
                    }
                }
            }
            item {
                Group(tr("hmcLyricOffsetProvider", "歌词来源")) {
                    OverlayDropdownPreference(
                        title = tr("hmcLyricOffsetProvider", "歌词来源"),
                        items = LYRIC_OFFSET_PROVIDERS.map { tr(it.labelKey, it.labelFallback) },
                        selectedIndex = providerIndex,
                        enabled = hasSong,
                        onSelectedIndexChange = { index ->
                            LYRIC_OFFSET_PROVIDERS.getOrNull(index)?.let { provider = it.id }
                        },
                    )
                }
            }
            item {
                ParameterIntSlide(
                    title = tr("hmcLyricOffsetMs", "偏移量 (ms)"),
                    value = offset,
                    range = LYRIC_OFFSET_MIN_MS..LYRIC_OFFSET_MAX_MS,
                    suffix = " ms",
                    defaultValue = 0,
                    enabled = hasSong,
                ) { ms -> saveOffset(ms) }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-100, -10, 10, 100).forEach { step ->
                        GlassDialogButton(
                            onClick = {
                                saveOffset((offset + step)
                                    .coerceIn(LYRIC_OFFSET_MIN_MS, LYRIC_OFFSET_MAX_MS))
                            },
                            modifier = Modifier.weight(1f),
                            enabled = hasSong,
                        ) { Text(if (step > 0) "+$step" else "$step") }
                    }
                }
            }
            if (hasSong && offset != 0) {
                item {
                    GlassDialogButton(
                        onClick = { update(value.remove(provider, title)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(tr("hmcLyricOffsetRemove", "删除当前偏移")) }
                }
            }
            item {
                Text(
                    tr("hmcLyricOffsetHint", "正值使歌词延后，负值使歌词提前。调整后立即生效。"),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (value.offsets.isNotEmpty()) {
                item {
                    Group(tr("hmcLyricOffsetSaved", "已保存的偏移")) {
                        Column {
                            value.offsets.forEach { (key, ms) ->
                                val bar = key.indexOf('|')
                                val savedProvider = if (bar > 0) key.substring(0, bar) else ""
                                val savedTitle = if (bar > 0) key.substring(bar + 1) else key
                                SharedViewArrowPreference(
                                    title = savedTitle,
                                    summary = "${offsetProviderLabel(savedProvider)} · " +
                                        (if (ms > 0) "+$ms ms" else "$ms ms"),
                                    onClick = {
                                        title = savedTitle
                                        artist = ""
                                        if (savedProvider.isNotBlank()) provider = savedProvider
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
