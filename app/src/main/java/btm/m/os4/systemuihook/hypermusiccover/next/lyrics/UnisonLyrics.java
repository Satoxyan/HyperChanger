// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Unison: a YouTube-music database whose entries are TTML, LRC or plain text.
 *
 * A song can be asked for by name and artist directly, which is one request when it hits. When it
 * does not, the search endpoint answers with several candidates - takes, covers, live cuts - and
 * the closest one is fetched by its video id. The score is title, then a shared artist, then a
 * length within a few seconds, with word-timed entries nudged above line-timed ones.
 *
 * Plain text entries are not used: a lock screen sweeping through a lyric needs times on its
 * lines, and a copy that has none would replace the next catalogue's chance with a static page.
 *
 * Ported from the Quickshell lyric script in use on this project's test device; see NOTICE.
 */
final class UnisonLyrics {

    private UnisonLyrics() {
    }

    private static final String TAG = "MCUnison";
    private static final String BASE = "https://unison.boidu.dev";

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        String cleanTitle = clean(q.title);
        String cleanArtist = clean(NcmLyrics.firstArtist(q.artist));
        String[][] direct = {
                {cleanTitle, cleanArtist},
                {q.title, NcmLyrics.firstArtist(q.artist)},
        };
        for (String[] pair : direct) {
            OnlineLyrics.Found found = direct(pair[0], pair[1], q);
            if (found != null) {
                return found;
            }
        }
        for (String[] pair : new String[][]{
                {cleanTitle, cleanArtist},
                {cleanTitle + " " + cleanArtist, ""},
        }) {
            OnlineLyrics.Found found = search(pair[0], pair[1], q);
            if (found != null) {
                return found;
            }
        }
        Xp.log("[MCUnison] no lyric for \"" + NcmLyrics.terms(q) + "\"");
        return null;
    }

    private static OnlineLyrics.Found direct(String song, String artist, NcmLyrics.Query q) {
        if (song == null || song.trim().isEmpty()) {
            return null;
        }
        Http.Raw raw = Http.request(BASE + "/lyrics?song=" + enc(song) + "&artist=" + enc(artist),
                TAG, null);
        if (!raw.ok()) {
            return null;
        }
        try {
            org.json.JSONObject data = new org.json.JSONObject(raw.text());
            if (!data.optBoolean("success", false)) {
                return null;
            }
            return entry(data.optJSONObject("data"), q);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The search endpoint, its entries scored, and the best few fetched by video id. */
    private static OnlineLyrics.Found search(String song, String artist, NcmLyrics.Query q) {
        String query = song.trim().isEmpty() ? ""
                : (artist.trim().isEmpty() ? "?q=" + enc(song)
                : "?song=" + enc(song) + "&artist=" + enc(artist));
        if (query.isEmpty()) {
            return null;
        }
        Http.Raw raw = Http.request(BASE + "/lyrics/search" + query, TAG, null);
        if (!raw.ok()) {
            return null;
        }
        List<org.json.JSONObject> entries = new ArrayList<>();
        try {
            org.json.JSONObject data = new org.json.JSONObject(raw.text());
            if (!data.optBoolean("success", false)) {
                return null;
            }
            org.json.JSONArray rows = data.optJSONArray("data");
            for (int i = 0; rows != null && i < rows.length(); i++) {
                org.json.JSONObject row = rows.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                String listedTitle = NcmLyrics.str(row, "song");
                if (listedTitle != null && !LyricCheck.titleMatches(q.title, listedTitle)) {
                    continue;
                }
                entries.add(row);
            }
        } catch (Throwable t) {
            return null;
        }
        final String wantedTitle = clean(q.title).toLowerCase(java.util.Locale.ROOT);
        final String wantedArtist = clean(q.artist).toLowerCase(java.util.Locale.ROOT);
        entries.sort((a, b) -> score(b, wantedTitle, wantedArtist, q) - score(a, wantedTitle,
                wantedArtist, q));
        for (int i = 0; i < Math.min(3, entries.size()); i++) {
            org.json.JSONObject row = entries.get(i);
            // The search row carries the lyric itself; the video id is only needed when it does
            // not, which is the older shape of the endpoint.
            OnlineLyrics.Found listed = entry(row, q);
            if (listed != null) {
                return listed;
            }
            String videoId = NcmLyrics.str(row, "videoId");
            if (videoId == null || videoId.isEmpty()) {
                continue;
            }
            Http.Raw lyric = Http.request(BASE + "/lyrics?v=" + enc(videoId), TAG, null);
            if (!lyric.ok()) {
                continue;
            }
            try {
                org.json.JSONObject data = new org.json.JSONObject(lyric.text());
                if (!data.optBoolean("success", false)) {
                    continue;
                }
                OnlineLyrics.Found found = entry(data.optJSONObject("data"), q);
                if (found != null) {
                    return found;
                }
            } catch (Throwable ignored) {
                // Another candidate's turn.
            }
        }
        return null;
    }

    private static int score(org.json.JSONObject entry, String title, String artist,
                             NcmLyrics.Query q) {
        int score = 0;
        String entryTitle = NcmLyrics.str(entry, "song");
        String entryArtist = NcmLyrics.str(entry, "artist");
        String t = clean(entryTitle).toLowerCase(java.util.Locale.ROOT);
        if (!t.isEmpty() && t.equals(title)) {
            score += 100;
        } else if (!t.isEmpty() && !title.isEmpty()
                && LyricCheck.titleMatches(q.title, entryTitle)) {
            score += 50;
        }
        String a = clean(entryArtist).toLowerCase(java.util.Locale.ROOT);
        if (!a.isEmpty() && !artist.isEmpty() && LyricMatch.nameMatches(entryArtist, q.artist)) {
            score += 50;
        }
        double duration = entry.optDouble("duration", Double.NaN);
        if (q.durationMs > 0 && !Double.isNaN(duration)) {
            double gap = Math.abs(duration - q.durationMs / 1000d);
            if (gap <= 3) {
                score += 80;
            } else if (gap <= 10) {
                score += 30;
            }
        }
        String sync = NcmLyrics.str(entry, "syncType");
        if ("richsync".equalsIgnoreCase(sync)) {
            score += 20;
        } else if ("linesync".equalsIgnoreCase(sync)) {
            score += 10;
        }
        return score;
    }

    private static OnlineLyrics.Found entry(org.json.JSONObject data, NcmLyrics.Query q) {
        if (data == null) {
            return null;
        }
        String body = data.optString("lyrics", "");
        String format = data.optString("format", "");
        if (body.trim().isEmpty()) {
            return null;
        }
        String song = NcmLyrics.str(data, "song");
        String artist = NcmLyrics.str(data, "artist");
        // The dataset is a community one: entries for covers and takes of the same name exist,
        // and the entry is only this song when its own metadata says so.
        if ((song != null || artist != null)
                && !LyricCheck.plausible(q, song, artist, durationMs(data))) {
            Xp.log("[MCUnison] \"" + song + "\" by \"" + artist + "\" is not this song");
            return null;
        }
        if ((song == null || artist == null) && !LyricCheck.spanPlausible(q, body)) {
            Xp.log("[MCUnison] body spans a different song");
            return null;
        }
        boolean words = "ttml".equalsIgnoreCase(format) && body.contains("<span");
        if ("ttml".equalsIgnoreCase(format) || "lrc".equalsIgnoreCase(format)) {
            String videoId = data.optString("videoId", "");
            Xp.log("[MCUnison] " + videoId + " -> " + body.length() + " chars ("
                    + (words ? "word-timed" : "line-timed") + ")");
            return new OnlineLyrics.Found(OnlineLyrics.Src.UNISON,
                    videoId.isEmpty() ? null : videoId, body, null, null, words);
        }
        return null;
    }

    /** The dataset reports seconds when it reports a length at all. */
    private static long durationMs(org.json.JSONObject entry) {
        long value = entry.optLong("duration", 0L);
        if (value <= 0L) {
            return 0L;
        }
        return value < 36000L ? value * 1000L : value;
    }

    /** The title as a search term: no credits, and nothing when the field was missing. */
    private static String clean(String value) {
        return value == null ? "" : TrackName.undecorated(value);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }
}
