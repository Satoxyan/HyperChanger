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
 * The by-name catalogues in the user's order, asked together, and the one answer taken.
 *
 * Every enabled catalogue is asked at once and its answer is parsed before choosing. What the
 * renderer can draw beats the settings order: duet word timings, then word timings, then line
 * timings; inside a tier the earlier catalogue in the list wins. A top-tier answer may settle
 * early once every catalogue ahead of it has finished, so the order still decides between two
 * top-tier answers.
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

    /** How long the whole provider race waits for answers. */
    static final long BUDGET_MS = 12000L;

    /** A chosen catalogue answer with its parsed rows and capability tier. */
    static final class Pick {
        final Found found;
        final List<LyricLine> lines;
        final int rank;

        Pick(Found found, List<LyricLine> lines, int rank) {
            this.found = found;
            this.lines = lines;
            this.rank = rank;
        }

        String kind() {
            if (rank == LyricPick.DUET_WORD) return "word-timed duet";
            if (rank == LyricPick.WORD) return "word-timed";
            return "line-timed";
        }
    }

    private static final class Candidate {
        final Found found;
        final List<LyricLine> lines;
        final int rank;

        Candidate(Found found, List<LyricLine> lines, int rank) {
            this.found = found;
            this.lines = lines;
            this.rank = rank;
        }
    }

    /**
     * Ask every enabled catalogue at once and keep the best answer.
     *
     * The caller is a lookup thread. A top-tier answer returns as soon as every earlier
     * catalogue has finished; otherwise all answers are waited for up to the budget.
     */
    static Pick best(final String pkg, final NcmLyrics.Query q) {
        final List<Src> order = order(pkg);
        final int n = order.size();
        if (n == 0) return null;
        final Candidate[] got = new Candidate[n];
        final int[] ranks = new int[n];
        final boolean[] finished = new boolean[n];
        final BlockingQueue<Integer> done = new LinkedBlockingQueue<>();
        for (int i = 0; i < n; i++) {
            final int slot = i;
            Gen.thread("MCLyric" + order.get(i), new Runnable() {
                @Override
                public void run() {
                    try {
                        Found f = ask(order.get(slot), q);
                        if (f != null) {
                            List<LyricLine> lines;
                            try {
                                lines = LyricParse.parse(f.body, f.translation, f.roma);
                            } catch (Throwable t) {
                                Xp.w("[MCLyric] " + order.get(slot) + " parse failed: " + t);
                                lines = java.util.Collections.emptyList();
                            }
                            boolean words = false;
                            boolean duet = false;
                            for (LyricLine line : lines) {
                                if (line.hasWords()) words = true;
                                if (line.opposite) duet = true;
                                if (words && duet) break;
                            }
                            int rank = LyricPick.rank(lines.size(), words, duet);
                            got[slot] = new Candidate(f, lines, rank);
                            ranks[slot] = rank;
                        }
                    } finally {
                        done.offer(slot);
                    }
                }
            }, () -> done.offer(slot));
        }
        long deadline = android.os.SystemClock.uptimeMillis() + BUDGET_MS;
        int pending = n;
        while (pending > 0) {
            int ready = LyricPick.settled(ranks, finished);
            if (ready >= 0) {
                Candidate c = got[ready];
                return new Pick(c.found, c.lines, c.rank);
            }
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
            pending--;
        }
        int best = LyricPick.best(ranks);
        if (best >= 0) {
            Candidate c = got[best];
            return new Pick(c.found, c.lines, c.rank);
        }
        // Every answer parsed to nothing: return the earliest one so its shape reaches the log.
        for (int i = 0; i < n; i++) {
            if (got[i] != null) {
                Candidate c = got[i];
                return new Pick(c.found, c.lines, c.rank);
            }
        }
        return null;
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
