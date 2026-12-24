// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

/** Host regression for catalogue metadata matching and title boundaries. */
public final class LyricCheckRegression {
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }

    public static void main(String[] args) {
        NcmLyrics.Query q = NcmLyrics.build("Alright", "Kendrick Lamar",
                "To Pimp A Butterfly", 219341L);

        check(LyricCheck.plausible(q, "Alright", "Kendrick Lamar", 219341L),
                "same title and artist matches");
        check(LyricCheck.plausible(q, "Alright (Explicit)", "Kendrick Lamar", 219341L),
                "bracketed version word is stripped");
        check(LyricCheck.plausible(q, "Alright - Live", "Kendrick Lamar", 219341L),
                "word-boundary suffix still matches");
        check(!LyricCheck.plausible(q, "i", "Kendrick Lamar", 0L),
                "single-letter title must not match inside another title");
        check(!LyricCheck.plausible(q, "Backseat Freestyle", "Kendrick Lamar", 213000L),
                "different title by same artist is rejected");
        check(!LyricCheck.plausible(q, "Alright", "i", 0L),
                "single-letter artist must not match inside another artist");
        check(LyricCheck.plausible(q, "Alright", "Kendrick", 0L),
                "shorter credited artist still agrees by word");

        System.out.println("PASS: lyric metadata title boundaries reject wrong songs");
    }
}
