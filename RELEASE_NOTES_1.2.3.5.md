# HyperChanger v1.2.3.5

**HyperChanger 1.2.3.5 fork build**

A fork build on top of 1.2.3.4, adding per-song lyric timing offsets, lock-screen lyric browsing with live playback, and timing-tier ranking for online lyric catalogues, along with startup ANR fixes for SystemUI and the module settings app.

**Added**

* `Feature` Per-song lyric offset page, opened from `系统界面` → `歌词偏移` directly below `锁屏` with an align-left text icon. The entry is shown only while lock-screen lyrics are enabled; turning the switch off hides it, blocks navigation to the page, and closes the page if it is already open. The old entry under `音乐锁屏` → `锁屏歌词` is removed so the setting has one home.
* `Feature` The offset page lists songs with cached lyrics, lets each song pick its provider (online sources plus AMLL, TTML Hub, Lyricon, local file and session), and adjusts the offset from -5000 to +5000 ms with a slider and ±10/±100 ms buttons. Positive values delay lyrics and negative values advance them; changes apply immediately, the saved offsets can be selected again or removed, and the setting is covered by remote preference sync and preset import/export.
* `Feature` Lock-screen lyrics can be browsed by dragging vertically on the lyric band. Until the finger passes touch slop, taps and two-finger taps keep their existing behavior. The whole page follows the finger with a fling on release, the active line keeps following live playback underneath, and the page returns to the live line three seconds after release; lines stay sharp while browsing.

**Fixes And Refactoring**

* `Fix` Romanisation now reads the kanji iteration mark 々 with the word before it when Kuromoji splits a word beside brackets, joins every borrowed reading timed inside one of our lines instead of only the nearest one, and always runs the local Japanese dictionary over remaining bare lines instead of stopping once a quarter of the gaps is left.
* `Fix` Online lyrics ask every enabled catalogue together and pick by what the renderer can draw: duet word timings first, then word timings, then line timings, with the earlier catalogue in the settings order winning ties. A top-tier answer settles early once every catalogue ahead of it has finished, and the whole race keeps a 12-second budget.
* `Fix` Catalogue title and artist matching now works on word boundaries instead of substrings, so a single-letter title or artist such as `i` no longer matches inside `Alright` or matches the wrong song. Host regression tests cover title boundaries, catalogue score thresholds and timing-tier selection.
* `Fix` While browsing, lines outside the live window are no longer pulled back to their scrolling target before they enter view, which caused overlapping or gapped rows on screen.
* `Fix` On a track change the lyric page now steps back to a sharp cover while the next lookup runs instead of holding the previous song's lyrics, and cached lyrics still go up directly without flashing the cover. The cover blur follows whether lyrics are actually on screen.

**Performance**

* `Fix` Settings app startup no longer runs roughly ninety remote-preference syncs on the main thread; they now run on the IO dispatcher. Native home, dock, widget and gallery config staging is serialized and coalesced on a background worker (`NativeConfigStager`), so settings updates no longer block on root-shell reads on the main thread while save and restart callbacks keep their results.
* `Fix` SystemUI and music-cover hook installation, plugin shortcut hook binding, and framework/module log writes for those paths are deferred off the main thread, so startup and plugin loading are not blocked by hook registration or LSPosed log calls.
* `Fix` The lockscreen ClassLoad guard intercepts only the public `ClassLoader.loadClass(String)` entry instead of also stacking a bridge on protected `loadClass(String, boolean)`, stopping parent-delegation lookups from re-entering the guard chain during AOD and screen-off transitions.

**Commits Included After v1.2.3.4**

* `Fix Split Readings And Read Every Leftover Locally`
* `Defer SystemUI Hook Installation and Logging to Prevent Startup ANR`
* `Restrict ClassLoad Guard to Public loadClass to Prevent Lockscreen ANR`
* `Add Per-Song Lyric Offset Settings and Menu`
* `Add Lock Screen Lyric Browse with Live Playback`
* `Fix Overlapping And Gapped Lyrics While Browsing`
* `Rank Online Lyrics By Timing Tier And Reject Substring Names`
* `Show Cover While Next Track Lyrics Load`
* `Prevent Settings Startup ANR and Add System UI Lyric Offset Entry`

**Upstream Changes**

* No additional upstream commits are included in this build; it carries this fork's own commits after v1.2.3.4. For earlier upstream history, see the [HyperChanger v1.2.3 release notes](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.3).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`446ad0997e3b8bab44b972a907a19549a40657af9a9a946fe08228b3bd757969`
