// Imported from HyperMusicCover snapshot 2026-10-30; adapted for HyperChanger.
// Original licenses/notices: see NOTICE and docs/hypermusiccover-source-manifest.json.
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;
import btm.m.os4.systemuihook.hypermusiccover.next.Gen;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * The by-name catalogues, in the order HyperLyrics Enhanced asks them, and the one answer taken.
 *
 * Its order is by player: a NetEase player's song is looked for on NetEase first and a QQ
 * Music player's on QQ first, because a player's own catalogue is the one whose entry is that
 * recording; everything else starts with QQ, the bigger catalogue, then NetEase. HyperLyrics
 * Enhanced stops there. This goes on to Kuwo, KuGou and LrcLib, one after another, for a song
 * neither of the two had - with KuGou and Kuwo moved to the front for their own players.
 *
 * The first two are asked together and the earlier one in the order is preferred - an answer
 * from the second waits for the first to finish, so the choice is the order's and not the
 * network's - which costs one catalogue's latency rather than two. The rest are asked one at a
 * time: this is the path for a song the first two could not place, and it should not spend
 * five requests on every one that could.
 */
public final class OnlineLyrics {

    private OnlineLyrics() {
    }

    enum Src { QQ, NETEASE, MUSIXMATCH, LRCRED, YOULYPLUS, UNISON, PAXSENIX, BETTERLYRIC,
            KUWO, KUGOU, LRCLIB }

    /** One catalogue's answer, in the shape LyricSource parses. */
    static final class Found {
        final Src src;
        final String id;
        final String body;
        final String translation;
        final String roma;
        final boolean words;

        Found(Src src, String id, String body, String translation, String roma, boolean words) {
            this.src = src;
            this.id = id;
            this.body = body;
            this.translation = translation;
            this.roma = roma;
            this.words = words;
        }

        int source() {
            switch (src) {
                case QQ:
                    return LyricSource.SRC_QQ;
                case NETEASE:
                    return LyricSource.SRC_NETEASE;
                case KUWO:
                    return LyricSource.SRC_KUWO;
                case KUGOU:
                    return LyricSource.SRC_KUGOU;
                case MUSIXMATCH:
                    return LyricSource.SRC_MUSIXMATCH;
                case LRCRED:
                    return LyricSource.SRC_LRCRED;
                case YOULYPLUS:
                    return LyricSource.SRC_YOULYPLUS;
                case UNISON:
                    return LyricSource.SRC_UNISON;
                case PAXSENIX:
                    return LyricSource.SRC_PAXSENIX;
                case BETTERLYRIC:
                    return LyricSource.SRC_BETTERLYRIC;
                default:
                    return LyricSource.SRC_LRCLIB;
            }
        }

        String who() {
            switch (src) {
                case QQ:
                    return "QQ Music";
                case NETEASE:
                    return "NetEase";
                case KUWO:
                    return "Kuwo";
                case KUGOU:
                    return "KuGou";
                case MUSIXMATCH:
                    return "Musixmatch";
                case LRCRED:
                    return "lrc.red";
                case YOULYPLUS:
                    return "YouLyPlus";
                case UNISON:
                    return "Unison";
                case PAXSENIX:
                    return "Paxsenix";
                case BETTERLYRIC:
                    return "BetterLyric";
                default:
                    return "LrcLib";
            }
        }
    }

    /**
     * The catalogues in the user's order, minus the ones switched off.
     *
     * One list for every player, from the settings page's draggable rows (LockLyrics.sSources).
     * It used to be built per player - a player's own catalogue first - which a single ordered
     * list cannot express; the user asked for the list to win. An id this build does not know is
     * dropped, and a list in which no id is recognised - a setting written before any catalogue
     * existed - is read as the built-in order rather than as "no online lyrics at all". All of
     * them switched off is a real answer: the lookup then has nowhere to go, which is what the
     * user asked for.
     */
    static List<Src> order(String pkg) {
        List<Src> out = new ArrayList<>(7);
        String off = LockLyrics.sSourcesOff;
        boolean known = false;
        for (String id : LockLyrics.sSources.split(",")) {
            Src src = of(id);
            if (src == null) {
                continue;
            }
            known = true;
            if (!listed(off, id)) {
                out.add(src);
            }
        }
        if (!known) {
            out.addAll(DEFAULT);
        }
        return out;
    }

    /** An id from the settings list, or null when this build has no such catalogue. */
    private static Src of(String id) {
        switch (id.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "qq": return Src.QQ;
            case "netease": return Src.NETEASE;
            case "musixmatch": return Src.MUSIXMATCH;
            case "lrcred": return Src.LRCRED;
            case "youlyplus": return Src.YOULYPLUS;
            case "unison": return Src.UNISON;
            case "paxsenix": return Src.PAXSENIX;
            case "betterlyric": return Src.BETTERLYRIC;
            case "kuwo": return Src.KUWO;
            case "kugou": return Src.KUGOU;
            case "lrclib": return Src.LRCLIB;
            default: return null;
        }
    }

    private static boolean listed(String list, String id) {
        for (String item : list.split(",")) {
            if (item.trim().equalsIgnoreCase(id.trim())) {
                return true;
            }
        }
        return false;
    }

    /** What a setting written before the list existed means, and what the page resets to. */
    static final List<Src> DEFAULT = Arrays.asList(Src.QQ, Src.NETEASE, Src.MUSIXMATCH,
            Src.LRCRED, Src.YOULYPLUS, Src.UNISON, Src.PAXSENIX, Src.BETTERLYRIC,
            Src.KUWO, Src.KUGOU, Src.LRCLIB);

    /** The whole lookup's budget, the same as the race it runs in. */
    private static final long BUDGET_MS = 8000L;

    /**
     * How long a line-timed answer waits for another catalogue to bring word timings.
     *
     * The list is the user's order, so the earlier catalogue still decides - unless its lyric
     * marks lines only and the other one is still out, in which case a few seconds of the budget
     * are spent on the chance of a karaoke sweep. Past that the line-timed lyric is shown: one
     * that arrives late is worse than one without a sweep.
     */
    private static final long WORD_WAIT_MS = 3000L;

    /** The first two in the order, together. Null when neither placed the song. */
    static Found first(final String pkg, final NcmLyrics.Query q) {
        final List<Src> order = order(pkg);
        final Found[] got = new Found[2];
        final int asking = Math.min(2, order.size());
        final BlockingQueue<Integer> done = new LinkedBlockingQueue<>();
        for (int i = 0; i < asking; i++) {
            final int slot = i;
            Gen.thread("MCLyric" + order.get(i), new Runnable() {
                @Override
                public void run() {
                    try {
                        got[slot] = ask(order.get(slot), q);
                    } finally {
                        done.offer(slot);
                    }
                }
            }, () -> done.offer(slot));
        }
        long deadline = android.os.SystemClock.uptimeMillis() + BUDGET_MS;
        boolean[] finished = new boolean[2];
        boolean narrowed = false;
        int answered = 0;
        while (answered < asking) {
            long left = deadline - android.os.SystemClock.uptimeMillis();
            if (left <= 0) break;
            Integer slot;
            try {
                slot = done.poll(left, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            if (slot == null) break;
            finished[slot] = true;
            answered++;
            // The first in the order decides as soon as it answers with word timings.
            if (finished[0] && got[0] != null && got[0].words) return got[0];
            if (finished[0] && finished[1]) break;
            // A line-timed first answer holds the turn open only briefly, in case the other
            // catalogue has this same song with a sweep.
            if (!narrowed && finished[0] && got[0] != null) {
                narrowed = true;
                deadline = Math.min(deadline,
                        android.os.SystemClock.uptimeMillis() + WORD_WAIT_MS);
            }
        }
        // Out of time for the first, or both done: word timings win over the order, and between
        // like answers the earlier catalogue does.
        return better(got[0], got[1]);
    }

    /** Word timings win over the order; between like answers, the earlier catalogue. */
    private static Found better(Found a, Found b) {
        if (a != null && a.words) return a;
        if (b != null && b.words) return b;
        return a != null ? a : b;
    }

    /** The tail's own budget. Every catalogue there is asked at once now, so this is the wait. */
    private static final long TAIL_BUDGET_MS = 20000L;

    /**
     * How long the tail is given to beat a line-timed answer with word timings before that
     * answer is the one shown. The first stage already spent up to three seconds on the same
     * question, and the whole lookup has eight.
     */
    private static final long WORD_UPGRADE_MS = 3000L;

    /** The rest of the order, all at once. Null when none of them had it. */
    static Found rest(String pkg, NcmLyrics.Query q) {
        return tail(pkg, q, TAIL_BUDGET_MS, false);
    }

    /** The rest of the order, asked only for word timings: null when none of them has any. */
    static Found words(String pkg, NcmLyrics.Query q) {
        return tail(pkg, q, WORD_UPGRADE_MS, true);
    }

    /**
     * Everything after the first two, in parallel, and the best answer among them.
     *
     * The tail used to be asked one catalogue at a time and stopped at the first answer, which
     * meant a line-timed catalogue placed ahead of a word-timed one ended the search before the
     * word-timed one was even asked: with lrc.red's line-timed "Menit Tambahan" first in the
     * user's order, Musixmatch's richsync never ran. Asked together, a word-timed answer is
     * taken as soon as every catalogue ahead of it has answered - so the order still decides
     * between two word-timed answers - and a line-timed one is only the fallback.
     */
    private static Found tail(String pkg, NcmLyrics.Query q, long budgetMs, boolean wordsOnly) {
        final List<Src> order = order(pkg);
        final int from = 2;
        if (order.size() <= from) return null;
        final Found[] got = new Found[order.size()];
        final boolean[] finished = new boolean[order.size()];
        final BlockingQueue<Integer> done = new LinkedBlockingQueue<>();
        for (int i = from; i < order.size(); i++) {
            final int slot = i;
            Gen.thread("MCLyric" + order.get(i), new Runnable() {
                @Override
                public void run() {
                    try {
                        got[slot] = ask(order.get(slot), q);
                    } finally {
                        done.offer(slot);
                    }
                }
            }, () -> done.offer(slot));
        }
        long deadline = android.os.SystemClock.uptimeMillis() + budgetMs;
        int pending = order.size() - from;
        while (pending > 0) {
            long left = deadline - android.os.SystemClock.uptimeMillis();
            if (left <= 0) break;
            Integer slot;
            try {
                slot = done.poll(left, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            if (slot == null) break;
            pending--;
            finished[slot] = true;
            Found ready = settled(got, finished, from, pending == 0, wordsOnly);
            if (ready != null) return ready;
        }
        return last(got, from, wordsOnly);
    }

    /**
     * The answer the order has settled on, or null while a better-placed one may still arrive.
     *
     * A word-timed answer is only final once every catalogue ahead of it has spoken, which is
     * what keeps the list the user arranged in charge when two of them have word timings.
     */
    private static Found settled(Found[] got, boolean[] finished, int from,
                                 boolean allDone, boolean wordsOnly) {
        Found line = null;
        for (int i = from; i < got.length; i++) {
            if (!finished[i]) break;
            Found f = got[i];
            if (f == null) continue;
            if (f.words) return f;
            if (line == null) line = f;
        }
        return allDone && !wordsOnly ? line : null;
    }

    /** At the deadline: the best word-timed answer anywhere, else the earliest line-timed one. */
    private static Found last(Found[] got, int from, boolean wordsOnly) {
        Found line = null;
        for (int i = from; i < got.length; i++) {
            Found f = got[i];
            if (f == null) continue;
            if (f.words) return f;
            if (line == null) line = f;
        }
        return wordsOnly ? null : line;
    }

    /** Where a catalogue's answer is said to be from, as LyricSource numbers its sources. */
    static int sourceOf(Src src) {
        return new Found(src, null, null, null, null, false).source();
    }

    /** One catalogue's answer for the song, or null. */
    static Found ask(Src src, NcmLyrics.Query q) {
        try {
            switch (src) {
                case QQ: {
                    QqLyrics.Found f = QqLyrics.load(q);
                    return f == null ? null
                            : new Found(src, f.id, f.body, f.translation, f.roma, f.words);
                }
                case NETEASE: {
                    NcmLyrics.Found f = NcmLyrics.load(q);
                    return f == null ? null
                            : new Found(src, f.id, f.body, f.translation, f.roma, f.words);
                }
                case YOULYPLUS:
                    return YouLyPlusLyrics.load(q);
                case UNISON:
                    return UnisonLyrics.load(q);
                case PAXSENIX:
                    return PaxsenixLyrics.load(q);
                case BETTERLYRIC:
                    return BetterLyricLyrics.load(q);
                case KUWO: {
                    KuwoLyrics.Found f = KuwoLyrics.load(q);
                    return f == null ? null
                            : new Found(src, f.id, f.body, f.translation, f.roma, f.words);
                }
                case KUGOU:
                case LRCLIB: {
                    // A KRC carries its translation and romanisation inside the body.
                    WebLyrics.Found f = WebLyrics.load(q, src == Src.KUGOU, src == Src.LRCLIB);
                    return f == null ? null : new Found(src, f.id, f.body, null, null, f.words);
                }
                case MUSIXMATCH:
                    // Richsync, rewritten as yrc - the format the pipeline reads word timings in.
                    return MusixmatchLyrics.load(q);
                case LRCRED:
                    // TTML, which LyricParse's AutoParser already reads.
                    return CommunityLyrics.load(q);
                default:
                    return null;
            }
        } catch (Throwable t) {
            Xp.w("[MCLyric] " + src + " failed: " + t);
            return null;
        }
    }

    /** For op ncm: the order, and what QQ Music and Kuwo make of the song. */
    public static String probe(String pkg, NcmLyrics.Query q) {
        StringBuilder sb = new StringBuilder("\n  order: ").append(describe(pkg));
        if (q == null) return sb.toString();
        for (Src s : new Src[]{Src.QQ, Src.KUWO}) {
            Found f = ask(s, q);
            sb.append("\n  ").append(s == Src.QQ ? "QQ Music" : "Kuwo").append(": ");
            if (f == null) {
                sb.append("no match");
                continue;
            }
            List<LyricLine> lines = LyricParse.parse(f.body, f.translation, f.roma);
            int tr = 0;
            for (LyricLine l : lines) if (l.translation != null) tr++;
            sb.append(f.id).append(' ').append(f.words ? "word-timed" : "line-timed").append(' ')
                    .append(lines.size()).append(" lines, ").append(tr).append(" with a translation")
                    .append(f.roma != null ? " (romanised)" : "");
        }
        return sb.toString();
    }

    /** For probes: the order a player's songs are looked for in. */
    static String describe(String pkg) {
        List<String> names = new ArrayList<>();
        for (Src s : order(pkg)) names.add(s.name().toLowerCase(java.util.Locale.ROOT));
        return String.join(">", names);
    }
}
