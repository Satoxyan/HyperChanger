// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Musixmatch, the catalogue with the Indonesian and western coverage the Chinese sources lack.
 *
 * Asked only after the player, the session, the AMLL database and the first two catalogues have
 * come up empty. Its richsync is word-timed, which is what the lock screen's sweep wants; a track
 * with only line subtitles is used when no word-timed copy exists, because a line-timed lyric of
 * the right song still beats nothing.
 *
 * The API is the Android player's own: every request carries an HMAC-SHA256 signature made from a
 * shared secret and the current UTC date, and a user token obtained once per process. The token is
 * the call Musixmatch challenges when it arrives too often, so it is fetched once and reused, and a
 * 401 is retried once with a fresh one - after a pause, because two token.get calls back to back
 * are what trips the challenge in the first place.
 *
 * The richsync shape is two generations old and both are still served: "l" is a list of words
 * with a seconds offset, and the older "c" is a list of characters with milliseconds offsets.
 * Both become NetEase's yrc, which the rest of the pipeline already reads for word timings.
 *
 * Ported from the Quickshell lyric script in use on this project's test device; see NOTICE.
 */
final class MusixmatchLyrics {

    private MusixmatchLyrics() {
    }

    private static final String TAG = "MCMusixmatch";
    private static final String APIC = "https://apic.musixmatch.com/ws/1.1/";
    /** The longest a line's last word may sweep before it is taken to be held rather than sung. */
    private static final long HOLD_MS = 1200L;
    /** The Android player's id; the old "mobile-app-v1.0" now answers 403. */
    private static final String APP_ID = "android-player-v1.0";
    /**
     * The secret the player signs every request with.
     *
     * The web player used to publish it, reversed and base64'd, in an `_app-*.js` chunk that was
     * read and decoded on the first query. That chunk no longer exists: the site has been rebuilt
     * into versioned `_next/static/chunks/` bundles and no longer carries the string, so reading
     * it would cost a page fetch and a chunk fetch per process to learn nothing. The long-lived
     * value is used directly.
     *
     * ponytail: a single hard-coded secret; if Musixmatch rotates it, this provider goes quiet
     * (the ones below it still answer). Restore the bundle scrape then.
     */
    private static final String SECRET = "e9966b7e2aff48cb090d7c1bebd9d7a2";

    private static volatile String sToken;
    private static String sGuid = UUID.randomUUID().toString();
    /**
     * The guid and token the requests are made with, kept on disk.
     *
     * token.get is the one call Musixmatch challenges, and it challenges it on frequency alone:
     * the same request that answers with a token answers "captcha" when it comes too soon, and a
     * challenged lookup has no lyric at all. A pair is bound to its guid, so both are stored
     * together and reused across processes - a pair that has gone stale costs nothing, because a
     * 401 on any request drops it and the retry asks for a new one.
     */
    private static final String TOKEN_FILE = "hyperchanger_hmc_musixmatch.json";
    /** The pair was read from disk (or found to be absent) already, so it is not reread. */
    private static boolean sIdentityRead;

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String secret = SECRET;
                if (attempt > 0) {
                    dropIdentity();
                }
                String token = token(secret);
                String search = APIC + "track.search?app_id=" + APP_ID + "&format=json"
                        + "&q_track=" + enc(q.title)
                        + "&q_artist=" + enc(NcmLyrics.firstArtist(q.artist))
                        + "&f_has_lyrics=true&page_size=10"
                        + "&usertoken=" + enc(token);
                org.json.JSONObject data = call(search, secret);
                if (data == null) {
                    return null;
                }
                int status = status(data);
                if (status == 401 || status == 402) {
                    pause();
                    continue;
                }
                org.json.JSONObject best = pick(data, q);
                if (best == null) {
                    Xp.log("[MCMusixmatch] no match for \"" + NcmLyrics.terms(q) + "\"");
                    return null;
                }
                long id = best.optLong("track_id", 0L);
                String body = null;
                boolean words = false;
                if (best.optInt("has_richsync", 0) != 0) {
                    body = lyric(id, token, secret, "track.richsync.get", "richsync",
                            "richsync_body");
                    words = body != null;
                }
                if (body == null && best.optInt("has_subtitles", 0) != 0) {
                    body = lyric(id, token, secret, "track.subtitle.get", "subtitle",
                            "subtitle_body");
                }
                if (body == null) {
                    return null;
                }
                String yrc = words ? richsync(body) : subtitle(body);
                if (yrc == null) {
                    return null;
                }
                Xp.log("[MCMusixmatch] " + id + " -> " + yrc.length() + " chars ("
                        + (words ? "word-timed" : "line-timed") + ")");
                return new OnlineLyrics.Found(OnlineLyrics.Src.MUSIXMATCH,
                        String.valueOf(id), yrc, null, null, words);
            } catch (Throwable t) {
                Xp.w("[MCMusixmatch] attempt " + (attempt + 1) + " failed: " + t);
                dropIdentity();
            }
        }
        return null;
    }

    // ------------------------------------------------------------- identity

    /** Between the two attempts, so the second token.get is not the back-to-back call that is
     *  answered with a captcha challenge rather than a token. */
    private static void pause() {
        try {
            Thread.sleep(1500L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String token(String secret) throws Exception {
        readIdentity();
        String cached = sToken;
        if (cached != null) {
            return cached;
        }
        String url = APIC + "token.get?app_id=" + APP_ID + "&guid=" + enc(sGuid)
                + "&format=json";
        org.json.JSONObject data = call(url, secret);
        org.json.JSONObject message = data == null ? null : data.optJSONObject("message");
        org.json.JSONObject body = message == null ? null : message.optJSONObject("body");
        String token = body == null ? null : body.optString("user_token", null);
        if (token == null || token.isEmpty()) {
            // The status and hint are the whole diagnosis: 401 "captcha" is the challenge, not
            // a bug, and it is why this catalogue can go quiet for a while.
            org.json.JSONObject header = message == null ? null : message.optJSONObject("header");
            throw new IllegalStateException("no user token"
                    + (header == null ? "" : ": " + header.optInt("status_code", 0)
                    + " " + header.optString("hint", "")));
        }
        sToken = token;
        storeIdentity();
        return token;
    }

    // ------------------------------------------------------------- identity on disk

    /** Reads the kept guid and token once per process, when they are still fresh. */
    private static void readIdentity() {
        if (sIdentityRead) {
            return;
        }
        sIdentityRead = true;
        try {
            java.io.File f = identityFile();
            if (f == null || !f.isFile()) {
                return;
            }
            org.json.JSONObject o = new org.json.JSONObject(
                    new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"));
            String guid = o.optString("guid", "");
            String token = o.optString("token", "");
            if (guid.isEmpty() || token.isEmpty()) {
                return;
            }
            sGuid = guid;
            sToken = token;
        } catch (Throwable t) {
            Xp.d(TAG + "no kept token: " + t);
        }
    }

    private static void storeIdentity() {
        try {
            java.io.File f = identityFile();
            if (f == null) {
                return;
            }
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("guid", sGuid);
            o.put("token", sToken);
            o.put("ts", System.currentTimeMillis());
            java.nio.file.Files.write(f.toPath(), o.toString().getBytes("UTF-8"));
        } catch (Throwable t) {
            Xp.d(TAG + "token not kept: " + t);
        }
    }

    /** The pair dropped: the next request asks for a new one, and the old one is not retried. */
    private static void dropIdentity() {
        sToken = null;
        try {
            java.io.File f = identityFile();
            if (f != null) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Throwable t) {
            Xp.d(TAG + "token not dropped: " + t);
        }
    }

    /** The module's own process directory, which outlives a SystemUI restart. */
    private static java.io.File identityFile() {
        android.content.Context ctx = btm.m.os4.systemuihook.hypermusiccover.next.Main.sAppCtx;
        java.io.File dir = ctx == null ? null : ctx.getFilesDir();
        return dir == null ? null : new java.io.File(dir, TOKEN_FILE);
    }

    /** `url` with the date and an HMAC-SHA256 signature over both, as the player sends it. */
    private static String signed(String url, String secret) throws Exception {
        String normalized = url.replace("%20", "+").replace(" ", "+");
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.US);
        day.setTimeZone(TimeZone.getTimeZone("UTC"));
        String message = normalized + day.format(new Date());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes("UTF-8"), "HmacSHA256"));
        String signature = Base64.getEncoder().encodeToString(
                mac.doFinal(message.getBytes("UTF-8")));
        return normalized + "&signature=" + URLEncoder.encode(signature, "UTF-8").replace("+", "%2B")
                + "&signature_protocol=sha256";
    }

    /**
     * One signed request, answered.
     *
     * The signature goes on the URL, and the URL is what has to be fetched - it is not the
     * answer. This used to hand the URL to the JSON parser and take its null as a failed token,
     * so no request was ever made: an attempt took 19ms and said "no user token".
     *
     * The browser-shaped agent and accept header are the ones the reverse-engineered web
     * signing uses; apic answers them.
     */
    private static org.json.JSONObject call(String url, String secret) throws Exception {
        Http.Raw raw = Http.request(signed(url, secret), TAG, null,
                "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
                        + " (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Accept", "application/json, text/plain, */*",
                "Accept-Language", "en-US,en;q=0.9");
        return raw == null ? null : json(raw.text());
    }

    // ---------------------------------------------------------------- query

    /**
     * The result that is this recording, preferring one that has word timings.
     *
     * Matched by LyricMatch - the same scoring every by-name catalogue here uses - rather than by
     * Musixmatch's own order, which is a free-text ranking: the search for a common title comes
     * back with other takes of it, and a wrong lyric that scrolls in time is worse than none.
     * Richsync candidates are tried first so that a word-timed copy wins between two results that
     * both match; if neither passes, nothing is returned and the catalogue below gets its turn.
     */
    private static org.json.JSONObject pick(org.json.JSONObject data, NcmLyrics.Query q) {
        org.json.JSONObject message = data.optJSONObject("message");
        org.json.JSONObject body = message == null ? null : message.optJSONObject("body");
        org.json.JSONArray list = body == null ? null : body.optJSONArray("track_list");
        List<LyricMatch.Candidate> all = new ArrayList<>();
        List<LyricMatch.Candidate> wordy = new ArrayList<>();
        java.util.Map<String, org.json.JSONObject> tracks = new java.util.LinkedHashMap<>();
        for (int i = 0; list != null && i < list.length(); i++) {
            org.json.JSONObject row = list.optJSONObject(i);
            org.json.JSONObject track = row == null ? null : row.optJSONObject("track");
            if (track == null || track.optLong("track_id", 0L) == 0L) {
                continue;
            }
            String id = String.valueOf(track.optLong("track_id", 0L));
            LyricMatch.Candidate c = new LyricMatch.Candidate(id,
                    track.optString("track_name", ""),
                    track.optString("artist_name", ""),
                    track.optString("album_name", ""),
                    Math.round(track.optDouble("track_length", 0d) * 1000d),
                    null);
            all.add(c);
            tracks.put(id, track);
            if (track.optInt("has_richsync", 0) != 0) {
                wordy.add(c);
            }
        }
        LyricMatch.Wanted w = new LyricMatch.Wanted(q);
        LyricMatch.Pick pick = LyricMatch.best(wordy, w);
        if (!pick.passes()) {
            pick = LyricMatch.best(all, w);
        }
        return pick.passes() ? tracks.get(pick.candidate.id) : null;
    }

    private static String lyric(long trackId, String token, String secret, String endpoint,
                                String holder, String field) throws Exception {
        String url = APIC + endpoint + "?app_id=" + APP_ID + "&format=json"
                + "&track_id=" + trackId + "&usertoken=" + enc(token);
        org.json.JSONObject data = call(url, secret);
        if (data == null) {
            return null;
        }
        int status = status(data);
        if (status == 401 || status == 402) {
            dropIdentity();
            return null;
        }
        org.json.JSONObject message = data.optJSONObject("message");
        org.json.JSONObject body = message == null ? null : message.optJSONObject("body");
        org.json.JSONObject inner = body == null ? null : body.optJSONObject(holder);
        String text = inner == null ? null : inner.optString(field, null);
        return text == null || text.isEmpty() ? null : text;
    }

    // -------------------------------------------------------------- parsing

    /** Richsync as yrc: "l" words with second offsets, or the older "c" characters. */
    private static String richsync(String body) {
        org.json.JSONArray entries;
        try {
            entries = new org.json.JSONArray(body);
        } catch (Throwable t) {
            return null;
        }
        List<TimedText.Line> lines = new ArrayList<>();
        List<Long> starts = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            org.json.JSONObject entry = entries.optJSONObject(i);
            if (entry == null) {
                continue;
            }
            long start = Math.round(entry.optDouble("ts", 0d) * 1000d);
            String text = entry.optString("x", "").trim();
            if (text.isEmpty()) {
                continue;
            }
            List<TimedText.Word> words = new ArrayList<>();
            // richsync marks a gap with a word that is only a space, and the space is part of
            // the line: dropping it (its trim is empty) ran the words together on screen -
            // "Bersilangsuaradikepala". The gap is carried onto the word after it instead, so
            // the line reads as it was sung while every word keeps its own time.
            boolean gap = false;
            org.json.JSONArray rows = entry.optJSONArray("l");
            if (rows != null) {
                for (int j = 0; j < rows.length(); j++) {
                    org.json.JSONObject row = rows.optJSONObject(j);
                    String c = row == null ? "" : row.optString("c", "");
                    if (c.trim().isEmpty()) {
                        gap = !words.isEmpty();
                        continue;
                    }
                    long at = start + Math.round(row.optDouble("o", 0d) * 1000d);
                    words.add(new TimedText.Word(at, at,
                            gap && !words.isEmpty() ? " " + c.trim() : c.trim()));
                    gap = false;
                }
            } else {
                org.json.JSONArray chars = entry.optJSONArray("c");
                StringBuilder word = new StringBuilder();
                long offset = Long.MIN_VALUE;
                for (int j = 0; chars != null && j < chars.length(); j++) {
                    org.json.JSONObject ch = chars.optJSONObject(j);
                    if (ch == null) {
                        continue;
                    }
                    String c = ch.optString("t", "");
                    if (" ".equals(c)) {
                        flush(words, word, start, offset, gap);
                        gap = !words.isEmpty();
                        offset = Long.MIN_VALUE;
                    } else {
                        if (offset == Long.MIN_VALUE) {
                            offset = Math.round(ch.optDouble("o", 0d));
                        }
                        word.append(c);
                    }
                }
                flush(words, word, start, offset, gap);
            }
            if (words.isEmpty()) {
                continue;
            }
            starts.add(start);
            lines.add(new TimedText.Line(start, start, words));
        }
        return closeLapsed(lines, starts);
    }

    private static void flush(List<TimedText.Word> words, StringBuilder word, long start,
                              long offset, boolean gap) {
        if (word.length() == 0) {
            return;
        }
        long at = offset == Long.MIN_VALUE ? start : start + offset;
        words.add(new TimedText.Word(at, at,
                gap && !words.isEmpty() ? " " + word : word.toString()));
        word.setLength(0);
    }

    /** Plain LRC when the body is the old JSON array, or the body itself when it is already LRC. */
    private static String subtitle(String body) {
        if (body.startsWith("[")) {
            try {
                org.json.JSONArray entries = new org.json.JSONArray(body);
                List<Long> starts = new ArrayList<>();
                List<String> texts = new ArrayList<>();
                for (int i = 0; i < entries.length(); i++) {
                    org.json.JSONObject entry = entries.optJSONObject(i);
                    org.json.JSONObject time = entry == null ? null
                            : entry.optJSONObject("time");
                    String text = entry == null ? null : entry.optString("text", "").trim();
                    if (time == null || text == null || text.isEmpty()
                            || !time.has("total")) {
                        continue;
                    }
                    starts.add(Math.round(time.optDouble("total", 0d) * 1000d));
                    texts.add(text);
                }
                return starts.isEmpty() ? null : TimedText.lrc(starts, texts);
            } catch (Throwable ignored) {
                // Not the JSON array: subtitle_body is served as LRC these days, so fall through.
            }
        }
        return body.contains("[") ? body : null;
    }

    /**
     * The word timings as yrc. Richsync times a word's start, not its end, so a word ends where
     * the next one begins; the yrc the renderer already reads wants both.
     *
     * The last word of a line has no next word to end it, and the gap that follows can be an
     * interlude of several seconds - a sweep that crawled across the final syllable until the
     * next line would read as a lyric out of time. It holds for at most HOLD_MS instead, which
     * is longer than any word is sung and shorter than any instrumental gap.
     */
    private static String closeLapsed(List<TimedText.Line> lines, List<Long> starts) {
        List<TimedText.Line> out = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            TimedText.Line line = lines.get(i);
            long held = i + 1 < lines.size() ? starts.get(i + 1) : line.start + HOLD_MS;
            List<TimedText.Word> words = new ArrayList<>(line.words.size());
            long end = line.start;
            for (int j = 0; j < line.words.size(); j++) {
                TimedText.Word w = line.words.get(j);
                end = j + 1 < line.words.size()
                        ? line.words.get(j + 1).start
                        : Math.min(held, w.start + HOLD_MS);
                words.add(new TimedText.Word(w.start, Math.max(w.start, end), w.text));
            }
            out.add(new TimedText.Line(line.start, Math.max(line.start, end), words));
        }
        return TimedText.yrc(out);
    }

    // --------------------------------------------------------------- shared

    private static org.json.JSONObject json(String text) {
        if (text == null) {
            return null;
        }
        try {
            return new org.json.JSONObject(text);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int status(org.json.JSONObject data) {
        org.json.JSONObject message = data.optJSONObject("message");
        org.json.JSONObject header = message == null ? null : message.optJSONObject("header");
        return header == null ? 0 : header.optInt("status_code", 200);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }
}
