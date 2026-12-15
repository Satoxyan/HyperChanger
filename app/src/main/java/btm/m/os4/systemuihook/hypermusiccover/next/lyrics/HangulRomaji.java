// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

/**
 * Hangul, as a line of lyrics, in Latin letters - Revised Romanization, syllable by syllable.
 *
 * The syllable block carries all three of its letters in its code point (Unicode composes every
 * modern syllable into AC00-D7A3), so the same three tables read any hangul without a dictionary.
 *
 * The one rule applied across syllable boundaries is the liaison every singer makes: a final
 * consonant before a syllable that begins with ㅇ moves onto it (숨어라 is su-meo-ra, not sum-eo-ra),
 * including the second half of a double final (읽어 is il-geo), while ㅎ and the ㅎ of ㄶ / ㅀ are
 * dropped before a vowel (좋아 is jo-a). Assimilations that change the consonant itself
 * (국물 -> gungmul, 신라 -> silla) are not applied: they need the word, not the letters.
 */
public final class HangulRomaji {

    private static final String[] INITIAL = {
            "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch",
            "k", "t", "p", "h"};
    private static final String[] VOWEL = {
            "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u",
            "wo", "we", "wi", "yu", "eu", "ui", "i"};
    private static final String[] FINAL = {
            "", "k", "k", "ks", "n", "nj", "nh", "t", "l", "lk", "lm", "lb", "ls", "lt", "lp",
            "lh", "m", "p", "ps", "t", "t", "ng", "t", "t", "k", "t", "p", "h"};

    /** The initial a moved final becomes; -1 for a final that never moves or is a double. */
    private static final int[] MOVES = {
            -1, 0, 1, -1, 2, -1, -1, 3, 5, -1, -1, -1, -1, -1, -1, -1,
            6, 7, -1, 9, 10, -1, 12, 14, 15, 16, 17, -1};

    /** What a double final keeps before a vowel, while its second half moves. */
    private static final String[] DOUBLE_STAY = {
            null, null, null, "k", null, "n", "n", null, null, "l", "l", "l", "l", "l", "l",
            "l", null, null, "p"};

    /** The initial the second half of a double final becomes; -1 when it is dropped. */
    private static final int[] DOUBLE_MOVE = {
            -1, -1, -1, 9, -1, 12, -1, -1, -1, 0, 6, 7, 9, 16, 17, -1,
            -1, -1, 9};

    private static final int SILENT = 11;
    private static final int HIEUT = 27;
    private static final int NIEUN_HIEUT = 6;
    private static final int RIEUL_HIEUT = 15;

    private HangulRomaji() {
    }

    /** Whether the text is written with hangul syllables in it. */
    public static boolean hangul(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isSyllable(text.charAt(i))) return true;
        }
        return false;
    }

    private static boolean isSyllable(char c) {
        return c >= 0xAC00 && c <= 0xD7A3;
    }

    /** The line in Revised Romanization; other scripts and punctuation pass through as they are. */
    public static String romanize(String text) {
        StringBuilder out = new StringBuilder(text.length() * 3);
        int pending = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!isSyllable(c)) {
                // A space is a word boundary: the consonant before it stays where it is.
                pending = -1;
                out.append(c);
                continue;
            }
            int index = c - 0xAC00;
            int initial = index / (21 * 28);
            int vowel = (index % (21 * 28)) / 28;
            int fin = index % 28;
            if (pending >= 0) {
                initial = pending;
                pending = -1;
            }
            String finalLetters = FINAL[fin];
            boolean nextVowel = i + 1 < text.length() && isSyllable(text.charAt(i + 1))
                    && (text.charAt(i + 1) - 0xAC00) / (21 * 28) == SILENT;
            if (nextVowel && fin != 0) {
                if (fin < DOUBLE_STAY.length && DOUBLE_STAY[fin] != null) {
                    finalLetters = DOUBLE_STAY[fin];
                    pending = DOUBLE_MOVE[fin];
                } else if (fin == HIEUT) {
                    finalLetters = "";
                } else if (fin == NIEUN_HIEUT) {
                    finalLetters = "n";
                } else if (fin == RIEUL_HIEUT) {
                    finalLetters = "l";
                } else if (MOVES[fin] >= 0) {
                    finalLetters = "";
                    pending = MOVES[fin];
                }
            }
            out.append(INITIAL[initial]).append(VOWEL[vowel]).append(finalLetters);
        }
        return out.toString();
    }

    /** The same lines this class is asked for, run through it: {@code java HangulRomaji}. */
    public static void main(String[] args) {
        String[][] cases = {
                {"꼭", "kkok"},
                {"숨어라", "sumeora"},
                {"머리카락", "meorikarak"},
                {"보일라", "boilra"},
                {"안녕하세요", "annyeonghaseyo"},
                {"좋아", "joa"},
                {"읽어", "ilgeo"},
                {"없어", "eopseo"},
                {"한국", "hanguk"},
                {"사람이", "sarami"},
                {"물이", "muri"},
                {"밥을", "babeul"},
                {"꼭 꼭 숨어라", "kkok kkok sumeora"},
        };
        int bad = 0;
        for (String[] c : cases) {
            String got = romanize(c[0]);
            if (!got.equals(c[1])) {
                bad++;
                System.out.println("FAIL " + c[0] + " -> " + got + " (want " + c[1] + ")");
            }
        }
        System.out.println(bad == 0 ? "HangulRomaji ok (" + cases.length + ")"
                : bad + " of " + cases.length + " failed");
        if (bad != 0) System.exit(1);
    }
}
