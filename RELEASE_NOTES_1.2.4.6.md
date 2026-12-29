# HyperChanger v1.2.4.6

**HyperChanger 1.2.4.6 fork build**

A fork build merging upstream 1.2.4 into the fork and fixing the focus super island disappearing and blinking while the media cover is open.

**Fixes And Refactoring**

* `Fix` With a media island and a focus super island (for example the Hotspot "1 device" island), expanding the media card into the cover no longer drops the focus island after it fills the media gap, and collapsing the media back to the pill no longer makes the island blink. The cover gate hid every notification row, including focus notifications, so the extra cover rebuild dropped the focus note from the lockscreen island list. `LockIslands.consider()` now reads focus notes while the cover is up and keeps them in the island list; ordinary notification rows remain hidden while the cover holds the lock screen.

**Commits Included After v1.2.3.6**

* `Merge commit '420db1f6410514ca1166402366eb2cdbefcfdb91'`
* `Preserve Focus Islands When Media Cover Rebuilds Notifications`

**Upstream Changes**

* Merged upstream [HyperChanger v1.2.4](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.4) (`420db1f`), including the new immersive notification center, Liquid Glass and 3D Tilt lockscreen clock, interactive wallpaper library, launcher solidification, custom status-bar clock layouts, and Leica Essential adjustments. For details, see the [1.2.4 release notes](RELEASE_NOTES_1.2.4.md).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`28655b0941cd75686fcb214ddbaf9f329fe962bb29237b90269e1fe7c7b6f924`
