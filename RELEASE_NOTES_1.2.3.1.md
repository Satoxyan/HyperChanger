# HyperChanger v1.2.3.1

**HyperChanger 1.2.3.1 fork build**

A fork build of the official 1.2.3 release, carrying the upstream commits merged after v1.2.3 plus this fork's lockscreen fixes.

**Added**

* `Feature` New optional "Force depth" switch for the lockscreen clock (off by default) under Lockscreen → Appearance → Depth. While it is on, the clock keeps its wallpaper cut-out depth effect when media controls or the lockscreen capsule are shown, and the wallpaper depth support check reports available. This also fixes the depth hooks being skipped entirely after the `updateAvoidStatus` method signature changed.

**Fixes And Refactoring**

* `Fix` Corrected the English language pack nesting and filled in the missing entries, so the English UI no longer falls back to Chinese strings.
* `Fix` Lockscreen widget now matches the in-app editor preview: the battery card uses a 13.6sp regular device name, a 6dp capsule bar and corrected top spacing; the material pipeline was removed from the battery track, fixing the square right end of the bar.
* `Fix` The lockscreen alarm widget shows the time only (for example `03:10`) instead of folding a weekday prefix into a second line, restoring the single-line icon-to-time spacing.

**Upstream Commits Included After v1.2.3**

* Interface element and icon catalogs, gallery font, media editor colors, multi small island and other HyperOS customization extensions (upstream `26b17d9`).
* Camera and gallery bottom navigation adjustments (upstream `02bcbef`).

**Upstream Changes**

* For the full changelog of upstream 1.2.3 and earlier versions, see the [HyperChanger v1.2.3 release notes](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.3).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`391721b60ea0b3d58c6049da465362d8361b62069675e084ed7f2edec6ab3a94`
