// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * YouLyPlus, the LyricsPlus backend: one JSON answer holding the syllable timings themselves.
 *
 * The same deployment is reachable at half a dozen hosts and they do not share a fate - one is
 * over its quota, another is behind a certificate that no longer matches its name - so they are
 * asked in turn until one answers with a lyric. The word timings arrive as "syllabus" under each
 * line, which is what the lock screen's sweep reads, so they are written out as yrc; a copy with
 * only line times becomes LRC.
 *
 * What the server returns is trusted: it matched the song itself, and the response carries no
 * second recording to choose between.
 *
 * Ported from the Quickshell lyric script in use on this project's test device; see NOTICE.
 */
final class YouLyPlusLyrics {

    private YouLyPlusLyrics() {
    }

    private static final String TAG = "MCYouLyPlus";

    private static final String[] SERVERS = {
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyrics-plus-backend.vercel.app",
            "https://lyricsplus-seven.vercel.app",
            "https://lyricsplus.atomix.one",
    };

    /** A whole provider's turn, however many hosts it has to try. */
    private static final long BUDGET_MS = 10000L;

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        String query = "/v2/lyrics/get?title=" + enc(q.title)
                + "&artist=" + enc(NcmLyrics.firstArtist(q.artist))
                + "&duration=" + Math.max(0L, q.durationMs / 1000L);
        long deadline = android.os.SystemClock.uptimeMillis() + BUDGET_MS;
        for (String server : SERVERS) {
            if (android.os.SystemClock.uptimeMillis() >= deadline) {
                break;
            }
            try {
                Http.Raw raw = Http.request(server + query, TAG, null);
                if (!raw.ok()) {
                    continue;
                }
                OnlineLyrics.Found found = parse(raw.text(), server, q);
                if (found != null) {
                    return found;
                }
            } catch (Throwable t) {
                Xp.w("[MCYouLyPlus] " + server + " unusable: " + t);
            }
        }
        Xp.log("[MCYouLyPlus] no lyric for \"" + NcmLyrics.terms(q) + "\"");
        return null;
    }

    private static OnlineLyrics.Found parse(String body, String server, NcmLyrics.Query q) {
        org.json.JSONObject data;
        try {
            data = new org.json.JSONObject(body);
        } catch (Throwable t) {
            return null;
        }
        org.json.JSONObject meta = data.optJSONObject("metadata");
        if (meta != null) {
            long duration = LyricCheck.clockMs(meta.optString("totalDuration", ""));
            if (!LyricCheck.plausible(q, meta.optString("title", ""),
                    meta.optString("artist", ""), duration)) {
                Xp.log("[MCYouLyPlus] " + server + " answered with \"" + meta.optString("title", "")
                        + "\" by \"" + meta.optString("artist", "") + "\" - not this song");
                return null;
            }
        }
        String synced = data.optString("syncedLyrics", "");
        if (!synced.trim().isEmpty()) {
            return new OnlineLyrics.Found(OnlineLyrics.Src.YOULYPLUS, server, synced,
                    null, null, false);
        }
        org.json.JSONArray rows = data.optJSONArray("lyrics");
        if (rows == null || rows.length() == 0) {
            return null;
        }
        List<TimedText.Line> lines = new ArrayList<>();
        List<Long> starts = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        boolean words = false;
        for (int i = 0; i < rows.length(); i++) {
            org.json.JSONObject row = rows.optJSONObject(i);
            if (row == null) {
                continue;
            }
            long start = row.optLong("time", -1L);
            String text = row.optString("text", "").trim();
            if (start < 0 || text.isEmpty()) {
                continue;
            }
            long end = start + Math.max(0L, row.optLong("duration", 0L));
            List<TimedText.Word> timed = new ArrayList<>();
            org.json.JSONArray syllabus = row.optJSONArray("syllabus");
            for (int j = 0; syllabus != null && j < syllabus.length(); j++) {
                org.json.JSONObject part = syllabus.optJSONObject(j);
                if (part == null) {
                    continue;
                }
                String word = part.optString("text", "").trim();
                if (word.isEmpty()) {
                    continue;
                }
                long at = part.optLong("time", start);
                timed.add(new TimedText.Word(at,
                        at + Math.max(0L, part.optLong("duration", 0L)), word + " "));
            }
            if (timed.size() > 1) {
                words = true;
                lines.add(new TimedText.Line(start, end, timed));
            }
            starts.add(start);
            texts.add(text);
        }
        if (starts.isEmpty()) {
            return null;
        }
        String out = words ? TimedText.yrc(lines) : TimedText.lrc(starts, texts);
        if (out == null || out.isEmpty()) {
            return null;
        }
        Xp.log("[MCYouLyPlus] " + server + " -> " + texts.size() + " lines ("
                + (words ? "word-timed" : "line-timed") + ")");
        return new OnlineLyrics.Found(OnlineLyrics.Src.YOULYPLUS, server, out, null, null, words);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }
}
