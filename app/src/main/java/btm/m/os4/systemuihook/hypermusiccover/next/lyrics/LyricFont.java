// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.systemuihook.hypermusiccover.next.lyrics;

import android.graphics.Typeface;

import btm.m.os4.systemuihook.hypermusiccover.next.Main;
import btm.m.os4.systemuihook.hypermusiccover.next.Xp;

/**
 * The face the lyrics are drawn in: the display font bundled with the module, one file per step.
 *
 * Six steps, 400 to 900, laid over the five cuts the module ships. The steps are the ones
 * BitChord's own family names, because the lyric weights are chosen against it - its lyrics are
 * ExtraBold, which climbs the same ladder to the bold cut and ends there. The asset is loaded
 * through the module's package rather than this process's own, because the lyrics are drawn
 * inside SystemUI: the same package-context route the lock screen's clock resources use.
 */
final class LyricFont {

    private LyricFont() {
    }

    private static final String TAG = "[MCLyric] ";
    private static final String MODULE = "btm.m.os4.systemuihook";
    /** One entry per step from [FIRST_STEP]: 400 regular, 500 regular, 600 medium, 700 semibold,
     *  800 bold, 900 heavy. */
    private static final String[] CUTS = {
            "fonts/font_display_regular.otf",
            "fonts/font_display_regular.otf",
            "fonts/font_display_medium.otf",
            "fonts/font_display_semibold.otf",
            "fonts/font_display_bold.otf",
            "fonts/font_display_heavy.otf",
    };
    private static final int FIRST_STEP = 400;

    /** One built face per cut; every lyric paint asks for one of a handful. */
    private static final Typeface[] CACHE = new Typeface[CUTS.length];
    /** Set when the assets cannot be opened at all, so the miss is logged once, not per line. */
    private static boolean sFallback;

    /** The lyric face at [weight], 400..900, or the system's nearest when it cannot be loaded. */
    static Typeface of(int weight) {
        int step = Math.round((weight - FIRST_STEP) / 100f);
        step = Math.max(0, Math.min(CUTS.length - 1, step));
        synchronized (CACHE) {
            Typeface cached = CACHE[step];
            if (cached != null) {
                return cached;
            }
        }
        Typeface made = build(step, weight);
        synchronized (CACHE) {
            CACHE[step] = made;
        }
        return made;
    }

    private static Typeface build(int step, int weight) {
        if (!sFallback) {
            try {
                android.content.Context ctx = Main.sAppCtx;
                if (ctx != null) {
                    android.content.Context module = ctx.createPackageContext(MODULE,
                            android.content.Context.CONTEXT_IGNORE_SECURITY);
                    return Typeface.createFromAsset(module.getAssets(), CUTS[step]);
                }
            } catch (Throwable t) {
                sFallback = true;
                Xp.w(TAG + "lyric font unavailable, using the system face: " + t);
            }
        }
        return Typeface.create(Typeface.DEFAULT, weight, false);
    }
}
