# HyperChanger v1.2.3.6

**HyperChanger 1.2.3.6 fork hotfix**

A hotfix on top of 1.2.3.5, bringing the expanded physical-key volume panel onto the global soft-glass recipe and fixing live lockscreen notification offset updates.

**Fixes And Refactoring**

* `Fix` When the physical-key volume panel is set to use global soft-glass parameters, the expanded panel now applies the same unified glass material, blur radius scaling, and blend path as the global/collapsed surfaces. Expanded-only flat-color, bypass, and legacy blur calls are redirected, and the expanded ringer button and content view keep their glass material. Collapsed, Control Center, and non-global volume modes are unchanged.
* `Fix` Lockscreen notification offset now updates live: the FOD position hooks are installed at the start of SystemUI hook setup and the lock-offset combine wakes on setting changes instead of stopping after the first value.

**Commits Included After v1.2.3.5**

* `Fix Lockscreen Notification Offset Not Updating Live`
* `Prepare HyperChanger 1.2.3.6 Fork Hotfix`

**Upstream Changes**

* No additional upstream commits are included in this build; it carries this fork's own commits after v1.2.3.5. For earlier upstream history, see the [HyperChanger v1.2.3.5 release notes](https://github.com/Satoxyan/HyperChanger/releases/tag/v1.2.3.5).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`9d6fbaf6a181882f36763e4d6f659603b2e1db0b81ef9865e1dfb663520cc28d`
