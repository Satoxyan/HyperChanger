// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import btm.m.os4.systemuihook.hypermusiccover.next.Http;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * lrc.red: Apple Music TTML, filed by ISRC, and the word-timed copy most western releases lack.
 *
 * Asked only after the player, the session, the AMLL database and the first two catalogues have
 * come up empty, so a song that already works costs nothing. A search hit costs one more request
 * and the document cannot come back as another edit of the song, so the search is asked by title
 * and artist and the hits are matched here rather than trusted in order: lrc.red ranks a
 * free-text search, and the first row is routinely another take.
 *
 * Every test is a requirement - same core title, same version words, a shared artist, a length
 * within three seconds - because a miss is recoverable (the next catalogue gets its turn) and the
 * wrong words scrolling in time with the right song is not. Of the hits that pass, the closest in
 * length wins.
 *
 * The body goes to LyricParse, whose AutoParser already sniffs TTML - nothing here parses XML.
 *
 * Binilyrics, the other half of the Quickshell script this was ported from, is not a second
 * source any more: lyrics-api.binimum.org now answers every request with a 307 to
 * lrc.red/api/v1, so both names are one database and asking twice would only cost a request.
 *
 * Ported from kushagrasinghx/BitChord (GPL-3.0) as adapted by that script; see NOTICE.
 */
final class CommunityLyrics {

    private CommunityLyrics() {
    }

    private static final String TAG = "MCCommunity";

    private static final String LRCRED = "https://lrc.red/";
    /** `CC-XXX-YY-NNNNN` without the dashes - and nothing else goes into a path. */
    private static final java.util.regex.Pattern ISRC =
            java.util.regex.Pattern.compile("[A-Z]{2}[A-Z0-9]{3}\\d{7}");
    /**
     * Players report whole seconds and lrc.red fractional ones; a live cut and the studio take of
     * one song can also sit a few seconds apart.
     */
    private static final double DURATION_TOLERANCE_S = 3.0;
    private static final java.util.regex.Pattern BRACKETED =
            java.util.regex.Pattern.compile("[\\[(][^)\\]]*[)\\]]");
    private static final java.util.regex.Pattern ARTIST_SPLIT = java.util.regex.Pattern.compile(
            "\\s*(?:,|&|;|/|\\band\\b|\\bx\\b|\\bwith\\b|\\bfeat\\.?\\b|\\bft\\.?\\b)\\s*",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    /** Bracket words that make it a different recording, not a different label. */
    private static final Set<String> VERSION_WORDS = new HashSet<>(Arrays.asList(
            "live", "remix", "remixed", "mix", "acoustic", "unplugged", "instrumental",
            "karaoke", "cappella", "acapella", "demo", "edit", "version", "cover",
            "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "extended"));

    /** The lyric for this song, or null. Blocking; the caller is a lookup thread. */
    static OnlineLyrics.Found load(NcmLyrics.Query q) {
        if (q == null || q.title.isEmpty()) {
            return null;
        }
        Http.Raw raw = Http.request(LRCRED + "search.json?q=" + enc(NcmLyrics.terms(q)), TAG, null);
        if (!raw.ok()) {
            Xp.log("[MCCommunity] lrc.red search HTTP " + raw.code);
            return null;
        }
        String isrc = null;
        double bestGap = Double.MAX_VALUE;
        try {
            org.json.JSONArray hits = new org.json.JSONObject(raw.text()).optJSONArray("hits");
            String wantedTitle = core(q.title);
            Set<String> wantedVersion = version(q.title);
            Set<String> wantedArtists = artistNames(q.artist);
            for (int i = 0; hits != null && i < hits.length(); i++) {
                org.json.JSONObject hit = hits.optJSONObject(i);
                if (hit == null) {
                    continue;
                }
                String name = NcmLyrics.str(hit, "title");
                String isrcOf = NcmLyrics.str(hit, "isrc");
                if (name == null || isrcOf == null) {
                    continue;
                }
                String hitIsrc = isrcOf.toUpperCase(Locale.ROOT);
                if (!ISRC.matcher(hitIsrc).matches()) {
                    continue;
                }
                if (!core(name).equals(wantedTitle) || !version(name).equals(wantedVersion)) {
                    continue;
                }
                Set<String> hitArtists = artistNames(NcmLyrics.str(hit, "artist"));
                if (!wantedArtists.isEmpty() && !intersects(wantedArtists, hitArtists)) {
                    continue;
                }
                double length = hit.optDouble("duration", Double.NaN);
                double gap = 0d;
                if (q.durationMs > 0 && !Double.isNaN(length)) {
                    gap = Math.abs(length - q.durationMs / 1000d);
                    if (gap > DURATION_TOLERANCE_S) {
                        continue;
                    }
                }
                if (gap < bestGap) {
                    bestGap = gap;
                    isrc = hitIsrc;
                }
            }
        } catch (Throwable t) {
            Xp.w("[MCCommunity] lrc.red search unreadable: " + t);
            return null;
        }
        if (isrc == null) {
            Xp.log("[MCCommunity] lrc.red has no match for \"" + NcmLyrics.terms(q) + "\"");
            return null;
        }
        Http.Raw doc = Http.request(LRCRED + "s/" + isrc + ".ttml", TAG, null);
        String body = doc.ok() ? doc.text() : null;
        if (body == null || !body.contains("<tt")) {
            Xp.log("[MCCommunity] lrc.red document unusable for " + isrc);
            return null;
        }
        if (!LyricCheck.spanPlausible(q, body)) {
            Xp.log("[MCCommunity] lrc.red " + isrc + " spans another song");
            return null;
        }
        // The document says which it is: lrc.red's own header marks word timing, and a word-timed
        // document is the only kind that wraps each word in a span.
        boolean words = body.contains("<span");
        Xp.log("[MCCommunity] lrc.red " + isrc + " -> " + body.length() + " chars ("
                + (words ? "word-timed" : "line-timed") + ")");
        return new OnlineLyrics.Found(OnlineLyrics.Src.LRCRED, isrc, body, null, null, words);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }

    /** Lower case, accents off ("ROSÉ" is "rose"), and only letters and digits. */
    private static String plain(String value) {
        if (value == null) {
            return "";
        }
        String s = Normalizer.normalize(value, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.getType(ch) == Character.NON_SPACING_MARK) {
                continue;
            }
            sb.append(Character.isLetterOrDigit(ch) ? Character.toLowerCase(ch) : ' ');
        }
        return sb.toString().trim().replaceAll("\\s+", " ");
    }

    /** The title without its brackets or its " - " suffix. */
    private static String core(String title) {
        if (title == null) {
            return "";
        }
        String noBrackets = BRACKETED.matcher(title).replaceAll(" ");
        int dash = noBrackets.indexOf(" - ");
        String head = dash >= 0 ? noBrackets.substring(0, dash) : noBrackets;
        String c = plain(head);
        return c.isEmpty() ? plain(title) : c;
    }

    /** The version words in the parts core() throws away: "live", "remix" and the rest. */
    private static Set<String> version(String title) {
        Set<String> out = new HashSet<>();
        if (title == null) {
            return out;
        }
        StringBuilder extras = new StringBuilder();
        java.util.regex.Matcher m = BRACKETED.matcher(title);
        while (m.find()) {
            extras.append(' ').append(m.group());
        }
        int dash = title.indexOf(" - ");
        if (dash >= 0) {
            extras.append(' ').append(title.substring(dash + 3));
        }
        for (String word : plain(extras.toString()).split(" ")) {
            if (VERSION_WORDS.contains(word)) {
                out.add(word);
            }
        }
        return out;
    }

    private static Set<String> artistNames(String artist) {
        Set<String> out = new HashSet<>();
        if (artist == null) {
            return out;
        }
        for (String part : ARTIST_SPLIT.split(artist)) {
            String name = plain(part);
            if (!name.isEmpty()) {
                out.add(name);
            }
        }
        return out;
    }

    private static boolean intersects(Set<String> a, Set<String> b) {
        for (String name : a) {
            if (b.contains(name)) {
                return true;
            }
        }
        return false;
    }
}
