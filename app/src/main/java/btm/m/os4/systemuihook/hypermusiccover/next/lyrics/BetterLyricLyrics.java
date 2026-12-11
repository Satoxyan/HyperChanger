// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;

/**
 * BetterLyric: an Apple-sourced TTML database behind a single endpoint.
 *
 * Two hosts serve the same document; the second is asked only when the first has nothing. Queries
 * that are not already cached answer 401 "API key required", which is a no rather than a failure:
 * the next catalogue gets its turn. The duration narrows a fuzzy lookup, so it is left off when
 * the player never reported one instead of matching against zero seconds.
 *
 * Ported from the Quickshell lyric script in use on this project's test device; see NOTICE.
 */
final class BetterLyricLyrics {

    private BetterLyricLyrics() {
    }

    private static final String TAG = "MCBetterLyric";
    private static final String[] BASES = {
            "https://lyrics-api.boidu.dev",
            "https://api.betterlyrics.org",
    };

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        String query = "/getLyrics?s=" + enc(q.title) + "&a=" + enc(NcmLyrics.firstArtist(q.artist));
        if (q.durationMs > 0) {
            query += "&d=" + (q.durationMs / 1000L);
        }
        for (String base : BASES) {
            Http.Raw raw = Http.request(base + query, TAG, null);
            if (!raw.ok()) {
                continue;
            }
            try {
                String ttml = new org.json.JSONObject(raw.text()).optString("ttml", "");
                if (!ttml.contains("<tt")) {
                    continue;
                }
                if (!LyricCheck.spanPlausible(q, ttml)) {
                    Xp.log("[MCBetterLyric] " + base + " sent a lyric that spans another song");
                    continue;
                }
                boolean words = ttml.contains("<span");
                Xp.log("[MCBetterLyric] " + base + " -> " + ttml.length() + " chars ("
                        + (words ? "word-timed" : "line-timed") + ")");
                return new OnlineLyrics.Found(OnlineLyrics.Src.BETTERLYRIC, base, ttml,
                        null, null, words);
            } catch (Throwable t) {
                Xp.w("[MCBetterLyric] " + base + " unreadable: " + t);
            }
        }
        Xp.log("[MCBetterLyric] no lyric for \"" + NcmLyrics.terms(q) + "\"");
        return null;
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }
}
