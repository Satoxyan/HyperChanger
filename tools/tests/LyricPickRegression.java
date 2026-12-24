// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

/** Host regression for provider ranking and settled-tier selection. */
public final class LyricPickRegression {
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }

    public static void main(String[] args) {
        check(LyricPick.rank(0, true, true) == LyricPick.NONE, "no lines has no rank");
        check(LyricPick.rank(3, false, false) == LyricPick.LINE, "line-only rank");
        check(LyricPick.rank(3, false, true) == LyricPick.LINE, "line duet is still line rank");
        check(LyricPick.rank(3, true, false) == LyricPick.WORD, "word rank");
        check(LyricPick.rank(3, true, true) == LyricPick.DUET_WORD, "duet word rank");

        check(LyricPick.settled(new int[]{3}, new boolean[]{true}) == 0,
                "lone duet word is settled");
        check(LyricPick.settled(new int[]{3, 0}, new boolean[]{false, false}) == -1,
                "unfinished top tier is not settled");
        check(LyricPick.settled(new int[]{1, 3}, new boolean[]{true, true}) == 1,
                "duet word settles after earlier line rank");
        check(LyricPick.settled(new int[]{1, 3}, new boolean[]{false, true}) == -1,
                "must wait for earlier provider before settling a later duet word");
        check(LyricPick.settled(new int[]{3, 3}, new boolean[]{false, true}) == -1,
                "must wait for earlier equal tier to keep settings order");
        check(LyricPick.settled(new int[]{3, 3}, new boolean[]{true, false}) == 0,
                "earlier duet word settles without waiting later provider");
        check(LyricPick.settled(new int[]{1, 2}, new boolean[]{true, true}) == -1,
                "lower tiers wait for all providers");

        check(LyricPick.best(new int[]{1, 3, 3, 2}) == 1,
                "earliest top tier wins among settled results");
        check(LyricPick.best(new int[]{2, 1, 2}) == 0,
                "earliest word rank wins by settings order");
        check(LyricPick.best(new int[]{0, 2, 0}) == 1, "only valid result wins");
        check(LyricPick.best(new int[]{0, 0}) == -1, "no valid result");

        System.out.println("PASS: lyric provider ranking, early settle and order tie-break");
    }
}
