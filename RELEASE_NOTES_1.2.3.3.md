# HyperChanger v1.2.3.3

**HyperChanger 1.2.3.3 fork build**

A fork build on top of 1.2.3.2, finishing this fork's lockscreen lyric work: the romanisation now fills the lines no online catalogue romanised, is sung along with the line, and has its own row for a backing vocal.

**Added**

* `Feature` Romanisation is now counted line by line instead of all or nothing. A lyric whose verses a catalogue romanised and whose chorus it left bare keeps asking the catalogues that ship readings (QQ Music, NetEase, Kuwo) until only a quarter of the gaps is left, and a copy whose entries are timed elsewhere is matched by its words instead of its times - including several of its lines against one of ours.
* `Feature` A line no copy romanised is read by an offline Japanese dictionary: Kuromoji 0.9.0 with the IPADIC 2.7.0 dictionary it ships, read out of the module's own assets. Only lines carrying kana are read, so a Chinese or kanji-only line is not forced through a Japanese dictionary, and the fallback is asked last of all, after every catalogue copy. Apache-2.0, attributed in `NOTICE` and `app/src/main/assets/licenses/kuromoji-NOTICE.txt`.
* `Feature` The romanisation is drawn as its own row and filled with the line's singing - dim at the start, white as the words are sung - instead of sitting in the translation's block as static caption text.

* `Feature` A backing vocal gets a romanisation of its own, hung under the line's reading at a step smaller and above the translation. It starts at the inactive level and whitens as the voice sings it, so it never appears out of nothing when its turn comes.

**Fixes And Refactoring**

* `Fix` "Delete cached lyric" always answered that SystemUI was not running. The button sent the upstream HyperMusicCover app's probe action, which no receiver in this module answers; the unclaimed receipt was read as a dead SystemUI. It now sends the module's own action, shared with the runtime bridge so the two cannot drift apart.
* `Fix` A backing vocal's romanisation vanished once its line scrolled away: the frozen picture the scroll blurs for distant lines was composed from the line, its vocal and one under-text block, which held the line's reading and the translation but not the vocal's. The picture is now composed row by row, at the same sizes and gaps the live line uses.

**Commits Included After v1.2.3.2**

* `Fill Romanisation Gaps a Line at a Time and Read Them by Text`
* `Animate the Romanisation with the Line's Own Singing`
* `Romanise Lines No Catalogue Has with a Local Dictionary`
* `Clear Cached Lyrics Through the Module's Own Probe Action`
* `Show the Backing Vocal's Reading Under the Line`

**Upstream Changes**

* No additional upstream commits are included in this build; it carries this fork's own commits after v1.2.3.2. For earlier upstream history, see the [HyperChanger v1.2.3 release notes](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.3).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`57e3a75b1992fcbd05f2d71714fab78a45bb77bf87cffcdf93e7d0552ade101b`
