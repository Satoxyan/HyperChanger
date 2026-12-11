// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Paxsenix: Apple Music's own lyric database, reached through Apple's catalogue search.
 *
 * Apple publishes the word-timed lyric with the song, and lyrics.paxsenix.org serves that
 * document (TTML) by track id. The id has to come from Apple, whose public search API wants a
 * developer token: the music site's own bundle carries one, so the page is read once per process
 * and the token taken out of the javascript it loads. A token that has expired answers 401 and is
 * fetched again once.
 *
 * Candidates are scored before any of them costs a lyric request - same title, same artist, length
 * within a few seconds - and the top three are tried, because Apple's search is free text and the
 * first row is not always the recording the player is playing.
 *
 * Ported from the Quickshell lyric script in use on this project's test device; see NOTICE.
 */
final class PaxsenixLyrics {

    private PaxsenixLyrics() {
    }

    private static final String TAG = "MCPaxsenix";
    private static final String SITE = "https://beta.music.apple.com";
    private static final String AMP = "https://amp-api.music.apple.com";
    private static final String LYRICS = "https://lyrics.paxsenix.org/apple-music/lyrics?id=";
    private static final Pattern ASSET = Pattern.compile("/assets/index~[^/]+\\.js");
    private static final Pattern JWT = Pattern.compile(
            "eyJ[A-Za-z0-9\\-_=]+\\.[A-Za-z0-9\\-_=]+\\.[A-Za-z0-9\\-_=]+");

    /** Kept for the process: one token answers every lookup until Apple expires it. */
    private static volatile String sToken;

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        List<Candidate> candidates = candidates(q);
        for (Candidate candidate : candidates) {
            OnlineLyrics.Found found = lyric(candidate.id, q);
            if (found != null) {
                Xp.log("[MCPaxsenix] " + candidate.id + " \"" + candidate.title + "\"");
                return found;
            }
        }
        Xp.log("[MCPaxsenix] no lyric for \"" + NcmLyrics.terms(q) + "\"");
        return null;
    }

    private static final class Candidate {
        final String id;
        final String title;
        final long durationMs;
        int score;

        Candidate(String id, String title, long durationMs) {
            this.id = id;
            this.title = title;
            this.durationMs = durationMs;
        }
    }

    private static List<Candidate> candidates(NcmLyrics.Query q) {
        String[] queries = {
                q.title + " " + NcmLyrics.firstArtist(q.artist),
                q.title,
        };
        for (String term : queries) {
            List<Candidate> found = search(term, q);
            if (!found.isEmpty()) {
                return found;
            }
        }
        return new ArrayList<>();
    }

    /** Apple's catalogue search, scored and cut to the three worth a lyric request. */
    private static List<Candidate> search(String term, NcmLyrics.Query q) {
        List<Candidate> out = new ArrayList<>();
        for (int attempt = 0; attempt < 2; attempt++) {
            String token = token();
            if (token == null) {
                return out;
            }
            Http.Raw raw = Http.request(AMP + "/v1/catalog/us/search?term=" + enc(term)
                            + "&types=songs&limit=10", TAG, null,
                    "Authorization", "Bearer " + token,
                    "Origin", "https://music.apple.com",
                    "Referer", "https://music.apple.com/");
            if (raw.code == 401 && attempt == 0) {
                sToken = null;
                continue;
            }
            if (!raw.ok()) {
                return out;
            }
            try {
                org.json.JSONObject results = new org.json.JSONObject(raw.text())
                        .optJSONObject("results");
                org.json.JSONObject songs = results == null ? null
                        : results.optJSONObject("songs");
                org.json.JSONArray rows = songs == null ? null : songs.optJSONArray("data");
                for (int i = 0; rows != null && i < rows.length(); i++) {
                    org.json.JSONObject row = rows.optJSONObject(i);
                    org.json.JSONObject attributes = row == null ? null
                            : row.optJSONObject("attributes");
                    String id = row == null ? null : NcmLyrics.str(row, "id");
                    if (id == null || attributes == null) {
                        continue;
                    }
                    Candidate candidate = new Candidate(id,
                            attributes.optString("name", ""),
                            attributes.optLong("durationInMillis", 0L));
                    if (!LyricCheck.plausible(q, candidate.title,
                            attributes.optString("artistName", ""), candidate.durationMs)) {
                        continue;
                    }
                    candidate.score = score(candidate, attributes, q);
                    out.add(candidate);
                }
            } catch (Throwable t) {
                Xp.w("[MCPaxsenix] Apple search unreadable: " + t);
            }
            out.sort((a, b) -> b.score - a.score);
            return out.subList(0, Math.min(3, out.size()));
        }
        return out;
    }

    /** Which of Apple's rows is this recording: same title, same artist, same length. */
    private static int score(Candidate candidate, org.json.JSONObject attributes,
                             NcmLyrics.Query q) {
        int score = 0;
        String title = candidate.title.toLowerCase(java.util.Locale.ROOT).trim();
        String wantedTitle = q.title.toLowerCase(java.util.Locale.ROOT).trim();
        if (!title.isEmpty() && title.equals(wantedTitle)) {
            score += 100;
        } else if (!title.isEmpty() && !wantedTitle.isEmpty()
                && (title.contains(wantedTitle) || wantedTitle.contains(title))) {
            score += 50;
        }
        String artist = attributes.optString("artistName", "")
                .toLowerCase(java.util.Locale.ROOT).trim();
        String wantedArtist = q.artist.toLowerCase(java.util.Locale.ROOT).trim();
        if (!artist.isEmpty() && !wantedArtist.isEmpty()
                && (artist.contains(wantedArtist) || wantedArtist.contains(artist))) {
            score += 50;
        }
        if (attributes.optBoolean("hasTimeSyncedLyrics", false)) {
            score += 20;
        }
        if (q.durationMs > 0 && candidate.durationMs > 0) {
            long gap = Math.abs(candidate.durationMs - q.durationMs);
            if (gap <= 3000L) {
                score += 80;
            } else if (gap <= 10000L) {
                score += 30;
            }
        }
        return score;
    }

    private static OnlineLyrics.Found lyric(String id, NcmLyrics.Query q) {
        Http.Raw raw = Http.request(LYRICS + enc(id), TAG, null,
                "User-Agent", "ViviMusic/1.0");
        if (!raw.ok()) {
            return null;
        }
        org.json.JSONObject data;
        try {
            data = new org.json.JSONObject(raw.text());
        } catch (Throwable t) {
            return null;
        }
        String ttml = data.optString("ttmlContent", "");
        if (ttml.contains("<tt")) {
            if (!LyricCheck.spanPlausible(q, ttml)) {
                Xp.log("[MCPaxsenix] " + id + " spans another song");
                return null;
            }
            boolean words = ttml.contains("<span");
            return new OnlineLyrics.Found(OnlineLyrics.Src.PAXSENIX, id, ttml, null, null, words);
        }
        String yrc = content(data.optJSONArray("content"));
        return yrc == null ? null
                : new OnlineLyrics.Found(OnlineLyrics.Src.PAXSENIX, id, yrc, null, null, true);
    }

    /** The lyric as Apple's JSON instead of TTML: the same timings, one object per line. */
    private static String content(org.json.JSONArray rows) {
        if (rows == null || rows.length() == 0) {
            return null;
        }
        List<TimedText.Line> lines = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            org.json.JSONObject row = rows.optJSONObject(i);
            if (row == null || row.optBoolean("background", false)) {
                continue;
            }
            long start = row.optLong("timestamp", -1L);
            org.json.JSONArray parts = row.optJSONArray("text");
            List<TimedText.Word> words = new ArrayList<>();
            for (int j = 0; parts != null && j < parts.length(); j++) {
                org.json.JSONObject part = parts.optJSONObject(j);
                String word = part == null ? "" : part.optString("text", "").trim();
                if (word.isEmpty()) {
                    continue;
                }
                long at = part.optLong("timestamp", start);
                words.add(new TimedText.Word(at,
                        at + Math.max(0L, part.optLong("duration", 0L)), word + " "));
            }
            if (start < 0 || words.isEmpty()) {
                continue;
            }
            long end = row.optLong("endtime", start + Math.max(0L, row.optLong("duration", 0L)));
            lines.add(new TimedText.Line(start, Math.max(start, end), words));
        }
        if (lines.isEmpty()) {
            return null;
        }
        return TimedText.yrc(lines);
    }

    /** Apple's developer token, read once out of the music site's own bundle. */
    private static String token() {
        String cached = sToken;
        if (cached != null) {
            return cached;
        }
        try {
            Http.Raw page = Http.request(SITE, TAG, null);
            if (!page.ok()) {
                return null;
            }
            Matcher asset = ASSET.matcher(page.text());
            if (!asset.find()) {
                return null;
            }
            Http.Raw js = Http.request(SITE + asset.group(), TAG, null);
            if (!js.ok()) {
                return null;
            }
            Matcher jwt = JWT.matcher(js.text());
            if (!jwt.find()) {
                return null;
            }
            sToken = jwt.group();
            Xp.log("[MCPaxsenix] Apple token taken");
            return sToken;
        } catch (Throwable t) {
            Xp.w("[MCPaxsenix] Apple token unavailable: " + t);
            return null;
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }
}
