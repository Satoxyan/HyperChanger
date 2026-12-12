# HyperChanger v1.2.3.2

**HyperChanger 1.2.3.2 fork build**

A fork build on top of 1.2.3.1, adding the online lyric source catalogue plus this fork's lockscreen lyric, notification and SystemUI responsiveness fixes.

**Added**

* `Feature` New online lyric source page with the whole order in one place: Musixmatch, lrc.red, YouLyPlus, Unison, Paxsenix and BetterLyric. A word-timed answer is preferred within a three second window, a line-timed answer is upgraded from the rest of the catalogue, and results whose title, artist or span does not match the playing song are rejected. The lockscreen lyric band draws a dim source hint, and the new setting is covered by remote preference sync and preset import/export.
* `Feature` Lockscreen lyrics are drawn in the module's bundled display font instead of the system face, on a 400–900 weight ladder (800 by default), with the translation and backing-vocal rows at 700.

**Fixes And Refactoring**

* `Fix` Musixmatch requests never left the process: signed URLs were parsed as JSON. Requests now go through the HTTP helper, the guid and token are kept on disk, and richsync word spacing is carried to the next word so words no longer run together.
* `Fix` Interlude dots now dim together, all three at once, instead of dimming last-first. They also hold that dim over the line they led into instead of vanishing until the next scroll.
* `Fix` Ordinary notifications stay out of the lockscreen stack while the media cover holds the lock screen, and the list is rebuilt when the cover comes and goes so they return with it.
* `Fix` The first frame with lyrics no longer parses two 2 MB font cuts on the main thread; the faces are built off the main thread when the host boots.
* `Fix` The proximity keep-screen listener is gone from the lockscreen lyrics, so the display no longer stays awake for lyrics.

**Performance**

* `Fix` SystemUI no longer spends its screen-off frames inside stacked `ClassLoader.loadClass` hooks: three intercepts became one per arity, boot-classpath classes skip the discovery fan-out, control-center discovery runs once per loaded class instead of on every load, and a failed control-center method lookup no longer throws a stack trace on every retry. This removes the module's share of the AOD and plugin-load ANRs reported after the media cover came up.

**Commits Included After v1.2.3.1**

* `Add Lyric Source Priority Page, Word-Timed Preference, And Song Validation`
* `Fix Musixmatch Requests, Bundle Lyric Display Font, And Tune Lyric Fallbacks`

**Upstream Changes**

* No additional upstream commits are included in this build; it carries this fork's own commits after v1.2.3.1. For earlier upstream history, see the [HyperChanger v1.2.3 release notes](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.3).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`bdc2ab786024809a1424a1bc7620d2a9b02afb091f24aa7108b6e1844c483a3a`
