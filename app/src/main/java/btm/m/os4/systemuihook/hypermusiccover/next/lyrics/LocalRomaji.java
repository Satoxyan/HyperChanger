// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.SystemClock;

import com.atilika.kuromoji.dict.CharacterDefinitions;
import com.atilika.kuromoji.dict.ConnectionCosts;
import com.atilika.kuromoji.dict.InsertedDictionary;
import com.atilika.kuromoji.dict.TokenInfoDictionary;
import com.atilika.kuromoji.dict.UnknownDictionary;
import com.atilika.kuromoji.ipadic.Token;
import com.atilika.kuromoji.ipadic.Tokenizer;
import com.atilika.kuromoji.trie.DoubleArrayTrie;
import com.atilika.kuromoji.util.ResourceResolver;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import btm.m.os4.systemuihook.hypermusiccover.next.Main;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

/**
 * A romanisation for a line no catalogue gave one for.
 *
 * The last resort, asked only after every copy of the song has been tried: a reading of our own
 * is better than no reading, but a catalogue's is better than ours - it was made by someone who
 * knew the song, and this knows only the dictionary. So nothing here runs while a lender still
 * has the line.
 *
 * The line is read in the script it is written in, so every CJK lyric gets a reading:
 *
 * - kana, and kanji in a Japanese song: IPADIC through Kuromoji segments the line and gives each
 *   word its reading in katakana, which KanaRomaji turns into modified Hepburn. A kanji is never
 *   romanised by guessing at it - the dictionary says how it is read, or it is left alone.
 * - hangul: HangulRomaji reads the syllable blocks with Revised Romanization, no dictionary.
 * - hanzi in a Chinese song: pinyin, through the ICU transliterator this Android build ships.
 *   A line of kanji alone is Japanese when the song around it is (kana anywhere in the lyric)
 *   and Chinese when it is not, so a Mandarin lyric is never read as Japanese.
 *
 * The tokenizer is built on first need and kept: the dictionary is eight files and 32MB of
 * assets, and rebuilding it per song would be a second a song. It is only built when a line
 * would actually be read by it - a Korean lyric pays nothing for a Japanese dictionary. The
 * first build measures the heap it leaves itself with, and gives up rather than crowd SystemUI
 * out of memory - a lyric with no romanisation is where this feature started, a SystemUI killed
 * for it is worse.
 */
public final class LocalRomaji {

    private static final String TAG = "MCLyric";
    /** The kanji iteration mark: a word the dictionary gave us on its own, saying itself twice. */
    private static final String ITERATION = "々";
    private static final String MODULE = "btm.m.os4.systemuihook";
    private static final String DIR = "kuromoji/";
    /** Enough left free for SystemUI itself after the dictionary is in. */
    private static final long HEADROOM = 96L * 1024 * 1024;

    private static Tokenizer tokenizer;
    private static boolean failed;

    private LocalRomaji() {
    }

    /**
     * The lines with our own readings on the ones that still have none, or the same list when
     * nothing could be filled. Never called on the main thread: building the dictionary is a
     * second's work.
     */
    public static List<LyricLine> fill(Context ctx, List<LyricLine> lines) {
        if (lines.isEmpty()) return lines;
        int gaps = LyricParse.romaGaps(lines);
        int bgGaps = LyricParse.bgRomaGaps(lines);
        if (gaps == 0 && bgGaps == 0) return lines;
        // The song is Japanese when it is written with kana anywhere: only then is a line of
        // kanji alone read as Japanese rather than as Chinese.
        boolean japanese = japanese(lines);
        Tokenizer t = needsTokenizer(lines, japanese) ? tokenizer(ctx) : null;
        List<LyricLine> out = new ArrayList<>(lines.size());
        int filled = 0;
        for (LyricLine line : lines) {
            LyricLine copy = line;
            if (copy.roma == null) {
                String roma = LyricParse.romaOf(romanise(copy.text, japanese, t), copy.text);
                if (roma != null) {
                    copy = LyricParse.withRoma(copy, roma);
                    filled++;
                }
            }
            // The backing vocal gets its own, under the line's reading and smaller: the voice
            // sings the same scripts, and a catalogue never carries one - it is part of this file.
            LyricLine bg = copy.bg;
            if (bg != null && bg.roma == null) {
                String roma = LyricParse.romaOf(romanise(bg.text, japanese, t), bg.text);
                if (roma != null) {
                    copy = LyricParse.withBg(copy, LyricParse.withRoma(bg, roma));
                    filled++;
                }
            }
            out.add(copy);
        }
        if (filled == 0) return lines;
        Xp.log(TAG + " romanised " + filled + " lines locally ("
                + gaps + " lead, " + bgGaps + " backing)");
        return out;
    }

    /** The song is Japanese when any line of it is written with kana. */
    private static boolean japanese(List<LyricLine> lines) {
        for (LyricLine l : lines) {
            if (kana(l.text)) return true;
            if (l.bg != null && kana(l.bg.text)) return true;
        }
        return false;
    }

    /** The dictionary is only built when a line that still needs a reading would use it. */
    private static boolean needsTokenizer(List<LyricLine> lines, boolean japanese) {
        for (LyricLine l : lines) {
            if (l.roma == null && readsJapanese(l.text, japanese)) return true;
            if (l.bg != null && l.bg.roma == null && readsJapanese(l.bg.text, japanese)) return true;
        }
        return false;
    }

    private static boolean readsJapanese(String text, boolean japanese) {
        return kana(text) || (japanese && han(text));
    }

    /** One line's reading, by the script it is written in; null when nothing here can read it. */
    private static String romanise(String text, boolean japanese, Tokenizer t) {
        if (kana(text)) {
            // The kana and the kanji beside them are one Japanese word: the dictionary reads the
            // whole line. A line can also mix scripts - hiragana and hangul on one row (PPPP by
            // TAK, 00:23, 2026-12-15) - and the Japanese reader passes what it cannot read through
            // untouched, so the hangul it left behind is finished here. HangulRomaji touches
            // nothing else.
            String out = t == null ? null : reading(t, text);
            return out == null ? null : HangulRomaji.romanize(out);
        }
        if (HangulRomaji.hangul(text)) {
            // Hangul and hanzi on one row: each run goes to its own reader.
            return han(text) ? mixed(text, japanese, t) : HangulRomaji.romanize(text);
        }
        if (han(text)) return japanese ? (t == null ? null : reading(t, text)) : pinyin(text);
        return null;
    }

    /**
     * A line of hangul and hanzi: the hangul runs are Revised Romanization, the hanzi runs are
     * pinyin - or Japanese, when the song around the line is. Everything else passes through.
     *
     * A line with kana never comes here: the dictionary must see a Japanese word whole (食 and
     * べる on their own are shoku and beru, together taberu), so kana and kanji stay one line.
     */
    private static String mixed(String text, boolean japanese, Tokenizer t) {
        StringBuilder sb = new StringBuilder(text.length() * 3);
        int i = 0;
        while (i < text.length()) {
            char from = text.charAt(i);
            boolean ko = HangulRomaji.isSyllable(from);
            boolean cn = isHan(from);
            int j = i + 1;
            while (j < text.length()) {
                char c = text.charAt(j);
                if (ko ? !HangulRomaji.isSyllable(c) : cn ? !isHan(c)
                        : HangulRomaji.isSyllable(c) || isHan(c)) break;
                j++;
            }
            String run = text.substring(i, j);
            String read;
            if (ko) read = HangulRomaji.romanize(run);
            else if (cn) read = japanese ? (t == null ? null : reading(t, run)) : pinyin(run);
            else read = run;
            if (read == null) return null;
            if (!read.isEmpty()) {
                if (sb.length() > 0 && spaced(sb.charAt(sb.length() - 1), read.charAt(0))) {
                    sb.append(' ');
                }
                sb.append(read);
            }
            i = j;
        }
        return tidy(sb);
    }

    /** One line's reading, words spaced, the punctuation tight against what it belongs to. */
    private static String reading(Tokenizer t, String text) {
        StringBuilder sb = new StringBuilder(text.length() * 3);
        String said = null;
        for (Token token : t.tokenize(text)) {
            String reading = token.getPronunciation();
            if (!usable(reading)) reading = token.getReading();
            if (!usable(reading)) reading = token.getSurface();
            // The dictionary reads 上々 whole, but beside an ASCII bracket it sometimes splits
            // the word and hands the iteration mark over alone (雷雨 でも気分は(上々), 2026-12-17).
            // The mark says the word before it again, so it is read with that word's reading
            // rather than left standing as itself under the line.
            boolean repeat = ITERATION.equals(reading) && said != null;
            if (repeat) reading = said;
            else if (!reading.trim().isEmpty()) said = reading;
            String piece = KanaRomaji.romanize(reading);
            if (piece.isEmpty()) continue;
            if (sb.length() > 0 && !repeat && spaced(sb.charAt(sb.length() - 1), piece.charAt(0))) {
                sb.append(' ');
            }
            sb.append(piece);
        }
        return tidy(sb);
    }

    private static String tidy(CharSequence s) {
        return s.toString()
                .replaceAll("\\s+([」』）】、。，．！？!?,.;:])", "$1")
                .replaceAll("([「『（【])\\s+", "$1")
                .replaceAll("\\s{2,}", " ")
                .trim();
    }

    /** An apostrophe inside Let's is not a word of its own, and neither is a hyphen. */
    private static boolean spaced(char before, char after) {
        return "'’-".indexOf(before) < 0 && "'’-".indexOf(after) < 0;
    }

    /**
     * Whether the text is written with kana in it, so the dictionary reads it as Japanese.
     *
     * Kanji alone is not enough on its own: IPADIC would read a Chinese line - or a Japanese one
     * of nothing but kanji - as Japanese whatever it is, and a wrong reading in the wrong
     * language is worse than none. Kana means the line is Japanese, and it is kana the dictionary
     * turns into Latin; a line of kanji alone follows the song around it (see japanese()).
     */
    private static boolean kana(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x3041 && c <= 0x30ff) return true;
        }
        return false;
    }

    /** Whether the text is written with hanzi (kanji) in it. */
    private static boolean han(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isHan(text.charAt(i))) return true;
        }
        return false;
    }

    private static boolean isHan(char c) {
        return (c >= 0x3400 && c <= 0x4dbf) || (c >= 0x4e00 && c <= 0x9fff)
                || (c >= 0xf900 && c <= 0xfaff);
    }

    /** ICU's Han-Latin transliterator, made once; null while this build does not ship one. */
    private static android.icu.text.Transliterator hanLatin;
    private static boolean hanLatinTried;

    private static synchronized android.icu.text.Transliterator hanLatin() {
        if (hanLatin != null || hanLatinTried) return hanLatin;
        hanLatinTried = true;
        try {
            hanLatin = android.icu.text.Transliterator.getInstance("Han-Latin");
            Xp.log(TAG + " pinyin ready: " + hanLatin.getID());
        } catch (Throwable t) {
            Xp.w(TAG + " no Han-Latin transliterator for pinyin: " + t);
        }
        return hanLatin;
    }

    /**
     * Hanzi as pinyin, a syllable at a time and without the tone marks - a lyric row has no room
     * for them. Every other character passes through as it is, so a mixed line keeps its words.
     */
    private static synchronized String pinyin(String text) {
        android.icu.text.Transliterator tr = hanLatin();
        if (tr == null) return null;
        StringBuilder sb = new StringBuilder(text.length() * 4);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!isHan(c)) {
                sb.append(c);
                continue;
            }
            String p = tr.transliterate(String.valueOf(c));
            p = java.text.Normalizer.normalize(p, java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}+", "").trim();
            if (p.isEmpty()) continue;
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    /** "*" is Kuromoji's way of saying the dictionary has no reading for this token. */
    private static boolean usable(String reading) {
        return reading != null && !reading.isEmpty() && !"*".equals(reading);
    }

    /** The tokenizer, built once for the process; null while the dictionary cannot be had. */
    private static synchronized Tokenizer tokenizer(Context ctx) {
        if (tokenizer != null) return tokenizer;
        if (failed) return null;
        long start = SystemClock.uptimeMillis();
        try {
            Context base = ctx != null ? ctx : Main.sAppCtx;
            if (base == null) return null;
            AssetManager assets = base.createPackageContext(MODULE,
                    Context.CONTEXT_IGNORE_SECURITY).getAssets();
            String[] files = assets.list(DIR);
            if (files == null || files.length == 0) {
                failed = true;
                Xp.w(TAG + " no dictionary in " + DIR);
                return null;
            }
            Runtime rt = Runtime.getRuntime();
            long used = rt.totalMemory() - rt.freeMemory();
            if (rt.maxMemory() - used < HEADROOM) {
                failed = true;
                Xp.w(TAG + " no heap for the dictionary: "
                        + (rt.maxMemory() - used) / (1024 * 1024) + "MB free");
                return null;
            }
            tokenizer = new AssetBuilder(new AssetResolver(assets)).build();
            Xp.log(TAG + " local dictionary ready in " + (SystemClock.uptimeMillis() - start)
                    + "ms, heap " + (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024) + "MB");
            return tokenizer;
        } catch (Throwable t) {
            failed = true;
            Xp.w(TAG + " local dictionary unavailable: " + t);
            return null;
        }
    }

    /** The dictionary files, read out of this module's own assets. */
    private static final class AssetResolver implements ResourceResolver {
        private final AssetManager assets;

        AssetResolver(AssetManager assets) {
            this.assets = assets;
        }

        @Override
        public InputStream resolve(String name) throws IOException {
            return assets.open(DIR + name);
        }
    }

    /**
     * The IPADIC tokenizer with its dictionary read through the resolver above rather than off
     * the classpath. Upstream's loadDictionaries is copied rather than patched: the vendored
     * sources stay exactly as they shipped.
     */
    private static final class AssetBuilder extends Tokenizer.Builder {
        private final ResourceResolver source;

        AssetBuilder(ResourceResolver source) {
            this.source = source;
        }

        @Override
        protected void loadDictionaries() {
            // IPADIC's defaults, from the upstream Builder's own fields.
            penalties = Arrays.asList(2, 3000, 7, 1700);
            resolver = source;
            try {
                doubleArrayTrie = DoubleArrayTrie.newInstance(resolver);
                connectionCosts = ConnectionCosts.newInstance(resolver);
                tokenInfoDictionary = TokenInfoDictionary.newInstance(resolver);
                characterDefinitions = CharacterDefinitions.newInstance(resolver);
                unknownDictionary = UnknownDictionary.newInstance(
                        resolver, characterDefinitions, totalFeatures);
                insertedDictionary = new InsertedDictionary(totalFeatures);
            } catch (Exception e) {
                throw new RuntimeException("Could not load dictionaries.", e);
            }
        }
    }
}
