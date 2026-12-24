// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

/**
 * Ranking and early-settle rules for the by-name catalogues.
 *
 * Tiers put what the renderer can draw ahead of the settings order: duet word timings, word
 * timings, then line timings. A top-tier answer may settle early only once every provider ahead
 * of it has finished, so the settings order still decides between two top-tier answers.
 */
final class LyricPick {
    static final int NONE = 0;
    static final int LINE = 1;
    static final int WORD = 2;
    static final int DUET_WORD = 3;

    private LyricPick() {
    }

    static int rank(int lines, boolean words, boolean duet) {
        if (lines <= 0) return NONE;
        if (words && duet) return DUET_WORD;
        return words ? WORD : LINE;
    }

    /** Earliest finished top-tier provider once every provider ahead of it finished, or -1. */
    static int settled(int[] ranks, boolean[] finished) {
        for (int i = 0; i < ranks.length; i++) {
            if (!finished[i] || ranks[i] != DUET_WORD) continue;
            for (int j = 0; j < i; j++) {
                if (!finished[j]) return -1;
            }
            return i;
        }
        return -1;
    }

    /** Best available rank, earlier settings position on equal rank; -1 when none has lines. */
    static int best(int[] ranks) {
        int best = -1;
        int bestRank = NONE;
        for (int i = 0; i < ranks.length; i++) {
            if (ranks[i] > bestRank) {
                best = i;
                bestRank = ranks[i];
            }
        }
        return best;
    }
}
