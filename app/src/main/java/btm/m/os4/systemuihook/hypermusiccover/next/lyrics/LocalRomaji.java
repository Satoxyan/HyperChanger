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
 * The reading comes from IPADIC through Kuromoji: the line is segmented and each word's reading
 * is its pronunciation in katakana, which KanaRomaji turns into modified Hepburn. A kanji is
 * never romanised by guessing at it - the dictionary says how it is read, or the token is not
 * romanised at all.
 *
 * The tokenizer is built on first need and kept: the dictionary is eight files and 32MB of
 * assets, and rebuilding it per song would be a second a song. The first build measures the
 * heap it leaves itself with, and gives up rather than crowd SystemUI out of memory - a lyric
 * with no romanisation is where this feature started, a SystemUI killed for it is worse.
 */
public final class LocalRomaji {

    private static final String TAG = "MCLyric";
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
        Tokenizer t = tokenizer(ctx);
        if (t == null) return lines;
        List<LyricLine> out = new ArrayList<>(lines.size());
        int filled = 0;
        for (LyricLine line : lines) {
            LyricLine copy = line;
            if (copy.roma == null && kana(copy)) {
                String roma = LyricParse.romaOf(reading(t, copy.text), copy.text);
                if (roma != null) {
                    copy = LyricParse.withRoma(copy, roma);
                    filled++;
                }
            }
            // The backing vocal gets its own, under the line's reading and smaller: the voice
            // sings in kana too, and a catalogue never carries one - it is part of this file.
            LyricLine bg = copy.bg;
            if (bg != null && bg.roma == null && kana(bg)) {
                String roma = LyricParse.romaOf(reading(t, bg.text), bg.text);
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

    /** One line's reading, words spaced, the punctuation tight against what it belongs to. */
    private static String reading(Tokenizer t, String text) {
        StringBuilder sb = new StringBuilder(text.length() * 3);
        for (Token token : t.tokenize(text)) {
            String reading = token.getPronunciation();
            if (!usable(reading)) reading = token.getReading();
            if (!usable(reading)) reading = token.getSurface();
            String piece = KanaRomaji.romanize(reading);
            if (piece.isEmpty()) continue;
            if (sb.length() > 0 && spaced(sb.charAt(sb.length() - 1), piece.charAt(0))) {
                sb.append(' ');
            }
            sb.append(piece);
        }
        return sb.toString()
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
     * Whether the line is written with kana in it, so the dictionary reads it as Japanese.
     *
     * Kanji alone is not enough: IPADIC would read a Chinese line - or a Japanese one of nothing
     * but kanji - as Japanese whatever it is, and a wrong reading in the wrong language is worse
     * than none. Kana means the line is Japanese, and it is kana the dictionary turns into Latin.
     */
    private static boolean kana(LyricLine line) {
        String text = line.text;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x3041 && c <= 0x30ff) return true;
        }
        return false;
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
