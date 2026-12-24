// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

/** Host regression for shared catalogue title and artist boundaries. */
public final class LyricMatchRegression {
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }

    private static int score(NcmLyrics.Query q, String title, String artist, String album) {
        return LyricMatch.score(new LyricMatch.Candidate("1", title, artist, album, 0L, null),
                new LyricMatch.Wanted(q));
    }

    public static void main(String[] args) {
        NcmLyrics.Query q = NcmLyrics.build("Alright", "Kendrick Lamar",
                "To Pimp A Butterfly", 0L);
        check(score(q, "i", "Kendrick Lamar", "To Pimp A Butterfly") < LyricMatch.PASS_SCORE,
                "single-letter title must not score as a containment match");
        check(score(q, "Alright - Live", "Kendrick Lamar", "To Pimp A Butterfly")
                >= LyricMatch.PASS_SCORE, "word-boundary version suffix still matches");
        check(score(q, "Alright (Explicit)", "Kendrick Lamar", "To Pimp A Butterfly")
                >= LyricMatch.PASS_SCORE, "bracketed version word is stripped");

        NcmLyrics.Query qi = NcmLyrics.build("Alright", "M", "X", 0L);
        check(score(qi, "Alright", "Kendrick Lamar", "X") < LyricMatch.PASS_SCORE,
                "single-letter artist must not score as a containment match");

        check(LyricMatch.nameMatches("Alright", "Alright - Live"),
                "word-boundary variant agrees");
        check(!LyricMatch.nameMatches("Alright", "i"),
                "single letter is not contained in a longer title");
        check(LyricMatch.nameMatches("Kendrick Lamar", "Kendrick"),
                "shorter credited artist still agrees by word");
        check(!LyricMatch.nameMatches("Kendrick Lamar", "M"),
                "single-letter artist is not contained in a longer artist");

        System.out.println("PASS: shared catalogue matcher rejects substring-only names");
    }
}
