// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether a catalogue's answer really is this song, asked before the words reach the screen.
 *
 * A lookup that finds the wrong recording is worse than one that finds nothing: the next
 * catalogue gets a turn on a miss, while the wrong words scroll in time with the right song until
 * the track ends. So every community catalogue that reports what it matched is checked here first.
 *
 * No catalogue writes its metadata the same way, so the rule is about the shape of a mismatch
 * rather than an exact string:
 *
 *   title   must agree (equal, or one containing the other once case, accents, punctuation and
 *           bracketed version words are gone). A different title is always another song, and a
 *           title is enough on its own when the catalogue reports nothing else.
 *   artist  agreement is enough on its own - a live take is 25 seconds off its studio cut and is
 *           still the same lyric.
 *   length  stands in for the artist when the catalogue names one that does not match: within 12
 *           seconds or it is another recording.
 *
 * A body with no metadata (BetterLyric's plain TTML) is checked by its own span instead: a lyric
 * that starts and ends in a third of the song's length, or runs a minute past it, belongs to
 * something else. Loose on purpose - a lyric can stop at the last chorus long before the outro.
 */
final class LyricCheck {

    private LyricCheck() {
    }

    /** Two takes of one song sit closer than this; two different songs almost never do. */
    private static final long DURATION_SLACK_MS = 12000L;
    /** A lyric that covers less than this share of the track is not the track's. */
    private static final double SPAN_MIN = 0.30d;
    /** And one that runs past the end by more than this is not either. */
    private static final long SPAN_OVER_MS = 60000L;

    /** `dur="4:26.773"` on a TTML body and `end="49.846"` on its divs and spans. */
    private static final Pattern TTML_TIME = Pattern.compile(
            "\\b(?:dur|end|begin)\\s*=\\s*\"(?:(\\d+):)?(\\d+(?:\\.\\d+)?)\"");

    /** The metadata a catalogue reports for the lyric it is about to send. */
    static boolean plausible(NcmLyrics.Query q, String title, String artist, long durationMs) {
        if (q == null) {
            return false;
        }
        boolean hasTitle = title != null && !title.trim().isEmpty();
        boolean hasArtist = artist != null && !artist.trim().isEmpty();
        if (!hasTitle && !hasArtist) {
            return true;
        }
        if (hasTitle && !titleMatches(q.title, title)) {
            return false;
        }
        if (!hasArtist || artistMatches(q.artist, artist)) {
            return true;
        }
        return durationMs > 0 && q.durationMs > 0
                && Math.abs(durationMs - q.durationMs) <= DURATION_SLACK_MS;
    }

    /** The same question asked of a body whose only metadata is its own timestamps. */
    static boolean spanPlausible(NcmLyrics.Query q, String body) {
        long span = spanMs(body);
        if (q == null || q.durationMs <= 0 || span <= 0) {
            return true;
        }
        return span >= q.durationMs * SPAN_MIN && span <= q.durationMs + SPAN_OVER_MS;
    }

    /** "4:26.773", "26.7" or "0:26.7" as ms; 0 when it is not a clock at all. */
    static long clockMs(String value) {
        if (value == null) {
            return 0L;
        }
        Matcher m = Pattern.compile("^(?:(\\d+):)?(\\d+(?:\\.\\d+)?)$")
                .matcher(value.trim());
        if (!m.matches()) {
            return 0L;
        }
        double seconds = Double.parseDouble(m.group(2));
        if (m.group(1) != null) {
            seconds += 60d * Long.parseLong(m.group(1));
        }
        return Math.round(seconds * 1000d);
    }

    /** Last timestamp the body mentions, in ms; 0 when it has none to read. */
    static long spanMs(String body) {
        if (body == null || body.isEmpty()) {
            return 0L;
        }
        long max = 0L;
        Matcher m = TTML_TIME.matcher(body);
        while (m.find()) {
            String whole = m.group(1);
            double seconds = Double.parseDouble(m.group(2));
            if (whole != null) {
                seconds += 60d * Long.parseLong(whole);
            }
            max = Math.max(max, Math.round(seconds * 1000d));
        }
        if (max > 0L) {
            return max;
        }
        // An LRC or yrc body: "[mm:ss.xx]" and "[start,duration]".
        Matcher lrc = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]").matcher(body);
        while (lrc.find()) {
            max = Math.max(max, Math.round((Long.parseLong(lrc.group(1)) * 60d
                    + Double.parseDouble(lrc.group(2))) * 1000d));
        }
        return max;
    }

    /** Titles agree once case, accents, punctuation and bracketed versions are gone. */
    private static boolean titleMatches(String wanted, String found) {
        String a = LyricMatch.clean(wanted);
        String b = LyricMatch.clean(found);
        if (a.isEmpty() || b.isEmpty()) {
            return true;
        }
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    /** A credited name in common, the way the search matchers ask it. */
    private static boolean artistMatches(String wanted, String found) {
        if (wanted == null || wanted.isEmpty() || found == null || found.isEmpty()) {
            return false;
        }
        for (String a : LyricMatch.splitArtists(wanted)) {
            String mine = LyricMatch.clean(a);
            if (mine.isEmpty()) {
                continue;
            }
            for (String b : LyricMatch.splitArtists(found)) {
                String theirs = LyricMatch.clean(b);
                if (theirs.isEmpty()) {
                    continue;
                }
                if (theirs.contains(mine) || mine.contains(theirs)) {
                    return true;
                }
            }
        }
        return false;
    }
}
