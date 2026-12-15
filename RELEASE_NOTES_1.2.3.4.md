# HyperChanger v1.2.3.4

**HyperChanger 1.2.3.4 fork build — hotfix for 1.2.3.3**

A hotfix on top of 1.2.3.3 for the offline lyric romanisation. The local dictionary read only kana lines, so a Japanese song's kanji-only lines, a Korean line and a Mandarin line were all left without a reading. Every CJK script is now read in the script it is written in.

**Fixes And Refactoring**

* `Fix` Hangul lyrics are now romanised, through Revised Romanization computed from the syllable blocks themselves - no dictionary. The liaison every singer makes is applied: a final consonant moves onto a following vowel, a double final keeps its first half, and ㅎ, ㄶ and ㅀ drop it (숨어라 is `sumeora`, 읽어 `ilgeo`, 좋아 `joa`, 꼭 꼭 숨어라 `kkok kkok sumeora`). Consonant assimilations that need the word rather than the letters (국물 → gungmul, 신라 → silla) are not applied.
* `Fix` Hanzi lyrics are now romanised as pinyin, syllable by syllable through the ICU `Han-Latin` transliterator this Android build ships, with the tone marks stripped for a lyric row. This only runs when the lyric is not Japanese.
* `Fix` A line of kanji alone is now read as Japanese when the song around it is - kana anywhere in the lyric - so `大丈夫？`, `開幕` and `永久的` get `daijoobu？`, `kaimaku` and `eikyuuteki` instead of no reading at all. A Mandarin lyric, with no kana anywhere, is never read as Japanese.
* `Fix` The 32 MB IPADIC dictionary is only built when a line would actually use it, so a Korean or Mandarin lyric no longer pays for a Japanese dictionary.
* `Fix` A line that mixes scripts is read script by script. Hangul beside kana is romanised after the Japanese dictionary has read the line, so `あのね 꼭 꼭 숨어라` is `ano ne kkok kkok sumeora` (PPPP by TAK, 00:23). A line of hangul and hanzi is walked run by run - hangul through Revised Romanization, hanzi through pinyin, or the Japanese dictionary when the song around it is Japanese.
* `Change` Each voice's reading now sits directly under the voice it reads: the line, its reading, the backing vocal, that one's reading, then the translation. Before, both readings trailed the pair, so a line's own reading sat below the backing vocal.
* `Fix` A reading now wears its own line's colours - colour mode, custom colour, opacity and HDR headroom. The backing vocal's reading and the held-note halos had been drawn with the lead's palette and the lead's full opacity, which left them brighter than the voice above them.

Measured on *Execution Clap (feat. 重音テト)* by TRAP CHICK (lrc.red, 63 lines): 57 of 63 lines had a local reading before this build, 62 after it - the one left is an English line that needs none.

**Commits Included After v1.2.3.3**

* `Romanise Hangul and Hanzi in the Local Fallback`
* `Glow the Romanisation With the Line's Held Notes`
* `Romanise the Hangul in a Mixed Japanese Line`
* `Split a Hangul and Hanzi Line by Script`
* `Draw Each Voice's Reading Under Its Own Line`
* `Colour the Reading With Its Own Voice`

**Upstream Changes**

* No additional upstream commits are included in this build; it carries this fork's own commits after v1.2.3.3. For earlier upstream history, see the [HyperChanger v1.2.3 release notes](https://github.com/ColdP/HyperChanger/releases/tag/v1.2.3).

---

## Reporting Issues

Bug reports and suggestions are welcome. For crashes, errors, blank screens or features that do not work, include full **logcat logs**, device model, Android/HyperOS version, framework and version, enabled scopes, and reproduction steps. Module log ZIPs can also be exported from the "Module Safety" page.

> 🚨 **NO LOG, NO FIX.**
>
> Issues with no log, no reproduction steps and only a one-line description will be closed without action.

**Signature**

This build is signed with the Android Debug key (the same key used by this repository's previous release builds), not the official upstream signature. Moving from the official upstream build requires uninstalling it first; upgrading from this repository's earlier builds can be installed over the top.

**APK SHA-256**

`03b0e1fd619f4e5772fdf0d558cc6130243786412a7d22856dd6729a8c6084a8`
