// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import java.util.HashMap;
import java.util.Map;

/**
 * Katakana or hiragana, as the reading of a line, in Latin letters.
 *
 * Only the kana are read. A dictionary reading is katakana by definition, so the kanji are
 * already spoken by the tokenizer and nothing here guesses at a kanji; anything that is not
 * kana - punctuation, an English word left as it is, the odd mark - passes through untouched.
 *
 * Modified Hepburn, the shape every lyric catalogue uses: し is shi, ち is chi, つ is tsu, ふ
 * is fu, じ is ji, a small っ doubles the consonant after it (まっちゃ, matcha), a small ゃゅょ
 * folds into the syllable before it (きょう, kyou), ー lengthens the vowel before it, and ん is
 * n - n' before a vowel or a y, so that しんいち stays two syllables.
 */
public final class KanaRomaji {

    /** Hiragana; katakana is folded onto it (hiragana), so one table reads both. */
    private static final String KANA =
            "ぁあぃいぅうぇえぉおかがきぎくぐけげこごさざしじすずせぜそぞただちぢっつづてでとどなにぬねの"
                    + "はばぱひびぴふぶぷへべぺほぼぽまみむめもゃやゅゆょよらりるれろゎわゐゑをんゔ";

    private static final String[] ROMAJI = {
            "a", "a", "i", "i", "u", "u", "e", "e", "o", "o", "ka", "ga", "ki", "gi", "ku", "gu",
            "ke", "ge", "ko", "go", "sa", "za", "shi", "ji", "su", "zu", "se", "ze", "so", "zo",
            "ta", "da", "chi", "ji", "tsu", "tsu", "zu", "te", "de", "to", "do", "na", "ni", "nu",
            "ne", "no", "ha", "ba", "pa", "hi", "bi", "pi", "fu", "bu", "pu", "he", "be", "pe",
            "ho", "bo", "po", "ma", "mi", "mu", "me", "mo", "ya", "ya", "yu", "yu", "yo", "yo",
            "ra", "ri", "ru", "re", "ro", "wa", "wa", "wi", "we", "o", "n", "vu",
    };

    /** The syllables two kana spell together. */
    private static final String[] DIGRAPHS = {
            "きゃ", "きゅ", "きょ", "しゃ", "しゅ", "しょ", "ちゃ", "ちゅ", "ちょ", "にゃ", "にゅ", "にょ",
            "ひゃ", "ひゅ", "ひょ", "みゃ", "みゅ", "みょ", "りゃ", "りゅ", "りょ", "ぎゃ", "ぎゅ", "ぎょ",
            "じゃ", "じゅ", "じょ", "びゃ", "びゅ", "びょ", "ぴゃ", "ぴゅ", "ぴょ", "てぃ", "でぃ",
            "ふぁ", "ふぃ", "ふぇ", "ふぉ", "うぃ", "うぇ", "うぉ", "ゔぁ", "ゔぃ", "ゔぇ", "ゔぉ",
            "しぇ", "ちぇ", "じぇ", "つぁ", "つぃ", "つぇ", "つぉ", "いぇ", "きぇ", "ぎぇ", "くぁ",
            "くぃ", "くぇ", "くぉ", "ぐぁ", "すぃ", "ずぃ", "とぅ", "どぅ", "にぇ", "ひぇ", "びぇ",
            "ぴぇ", "みぇ", "りぇ",
    };

    private static final String[] DIGRAPH_ROMAJI = {
            "kya", "kyu", "kyo", "sha", "shu", "sho", "cha", "chu", "cho", "nya", "nyu", "nyo",
            "hya", "hyu", "hyo", "mya", "myu", "myo", "rya", "ryu", "ryo", "gya", "gyu", "gyo",
            "ja", "ju", "jo", "bya", "byu", "byo", "pya", "pyu", "pyo", "ti", "di",
            "fa", "fi", "fe", "fo", "wi", "we", "wo", "va", "vi", "ve", "vo",
            "she", "che", "je", "tsa", "tsi", "tse", "tso", "ye", "kye", "gye", "kwa",
            "kwi", "kwe", "kwo", "gwa", "si", "zi", "tu", "du", "nye", "hye", "bye",
            "pye", "mye", "rye",
    };

    private static final Map<Character, String> SINGLE = new HashMap<>(256);
    private static final Map<String, String> PAIRS = new HashMap<>(128);

    static {
        if (KANA.length() != ROMAJI.length) {
            throw new IllegalStateException("kana table " + KANA.length() + " against " + ROMAJI.length);
        }
        for (int i = 0; i < KANA.length(); i++) {
            SINGLE.put(KANA.charAt(i), ROMAJI[i]);
        }
        for (int i = 0; i < DIGRAPHS.length; i++) {
            PAIRS.put(DIGRAPHS[i], DIGRAPH_ROMAJI[i]);
        }
    }

    private KanaRomaji() {
    }

    /**
     * The reading in Latin letters. Kana it does not know - a rare small kana, a half-width
     * character, a kanji that reached here by accident - is kept as it came.
     */
    public static String romanize(String kana) {
        if (kana == null || kana.isEmpty()) return "";
        StringBuilder out = new StringBuilder(kana.length() * 2);
        boolean geminate = false;
        boolean nasal = false;
        int i = 0;
        while (i < kana.length()) {
            char c = hiragana(kana.charAt(i));
            if (c == 'っ') {
                geminate = true;
                i++;
                continue;
            }
            if (c == 'ん') {
                // Held until the next syllable: it is n' before a vowel or a y, n everywhere else.
                nasal = true;
                i++;
                continue;
            }
            if (c == 'ー') {
                longVowel(out);
                i++;
                continue;
            }
            String syllable = null;
            if (i + 1 < kana.length()) {
                syllable = PAIRS.get(new String(new char[]{c, hiragana(kana.charAt(i + 1))}));
            }
            int used = 2;
            if (syllable == null) {
                syllable = SINGLE.get(c);
                used = 1;
            }
            if (syllable == null) {
                // Not kana: written as it is, and it does not join the syllable before it.
                out.append(kana.charAt(i));
                geminate = false;
                nasal = false;
                i++;
                continue;
            }
            if (geminate) {
                syllable = geminated(syllable);
                geminate = false;
            }
            if (nasal) {
                char first = syllable.charAt(0);
                boolean vowel = "aiueoy".indexOf(first) >= 0;
                out.append(vowel ? "n'" : "n");
                nasal = false;
            }
            out.append(syllable);
            i += used;
        }
        if (nasal) out.append('n');
        return out.toString();
    }

    private static boolean isKana(char c) {
        return SINGLE.containsKey(c) || c == 'っ' || c == 'ー';
    }

    /** Katakana folded onto hiragana, so one table reads both. */
    private static char hiragana(char c) {
        return c >= 0x30A1 && c <= 0x30F6 ? (char) (c - 0x60) : c;
    }

    /** まっちゃ is matcha, not maccha: the t before ch is the doubled consonant. */
    private static String geminated(String syllable) {
        if (syllable.startsWith("ch")) return "t" + syllable;
        char first = syllable.charAt(0);
        if ("aiueo".indexOf(first) >= 0) return syllable;
        return first + syllable;
    }

    private static void longVowel(StringBuilder out) {
        for (int i = out.length() - 1; i >= 0; i--) {
            char c = out.charAt(i);
            if ("aiueo".indexOf(c) >= 0) {
                out.append(c);
                return;
            }
            if (Character.isLetter(c)) return;
        }
    }

    /** A handful of readings that must come out exactly so; run with plain java, no Android. */
    public static void main(String[] args) {
        check("だから", "dakara");
        check("あたま", "atama");
        check("わるい", "warui");
        check("いって", "itte");
        check("いわれる", "iwareru");
        check("しゃしん", "shashin");
        check("きょう", "kyou");
        check("がっこう", "gakkou");
        check("まっちゃ", "matcha");
        check("しんぶん", "shinbun");
        check("しんいち", "shin'ichi");
        check("トーキョー", "tookyoo");
        check("ヌカシ", "nukashi");
        check("ツベコベ", "tsubekobe");
        check("「おい」", "「oi」");
        check("YARARARA", "YARARARA");
        System.out.println("KanaRomaji self-check passed");
    }

    private static void check(String kana, String want) {
        String got = romanize(kana);
        if (!want.equals(got)) {
            throw new AssertionError(kana + " -> " + got + ", wanted " + want);
        }
    }
}
