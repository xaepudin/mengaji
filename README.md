<div align="center">

<img src="app/src/madani/res/drawable-xxxhdpi/icon.png" width="120" alt="Mengaji"/>

# Mengaji

**A quiet, focused Quran app for reading, memorization, and study.**

Mengaji is a free, open-source Android Quran app forked from
[Quran for Android](https://github.com/quran/quran_android). It keeps the calm
reading experience of the original app while adding dedicated tools for **Hifz
practice**, **phonetic & translation search**, and **ayah collections**.

</div>

<p align="center">
  <img src="docs/screenshots/hifz-mode.png" width="30%" alt="Hifz mode with covered ayahs and floating control bar"/>
  <img src="docs/screenshots/ayah-search.png" width="30%" alt="Unified phonetic and translation search"/>
  <img src="docs/screenshots/collections.png" width="30%" alt="Collection reading view with continuous Arabic and translation"/>
</p>

<p align="center">
  <sub><b>Hifz mode</b> · <b>Unified search</b> · <b>Collections</b></sub>
</p>

## Highlights

### Memorize with Hifz mode

Cover the text on any mushaf page so you can recite from memory and check
yourself without leaving the page.

- **Distraction-free layout:** entering Hifz mode hides the top bar and audio
  bar automatically, leaving a collapsible floating control bar with your page
  progress (e.g. `2/4`), quick hide/reveal controls, first-word prompts, and
  options.
- **Two reveal modes:**
  - **Top to bottom** — reveal ayahs progressively from the start of the page,
    with optional swipe up/down gestures.
  - **Any ayah** — tap any ayah independently to reveal or hide it.
- **Customizable gestures with live previews:** configure short-press,
  long-press (including word-by-word and continuous word-by-word reveal), and
  swipe behavior independently for each reveal mode.
- **Appearance & prompts:** choose between **Blank paper** or **Subtle tint**
  for hidden text, show the first 1–4+ words of every ayah as memory cues, keep
  ayah number markers visible, and optionally pin the audio bar or system
  navigation bar while memorizing.

Tap the eye icon in the reader toolbar to enter Hifz mode, and tap the tune
icon on the floating bar to adjust Hifz options live.

### Unified search (Phonetic + Translation)

One search bar from the home screen or reader lets you find ayahs whether you
remember how they sound, their Arabic wording, or their meaning.

- **Phonetic mode** (powered by [Lafzi](https://github.com/lafzi/lafzi-android)):
  type how an ayah sounds (such as `bismillah` or `alhamdulillah`) or search in
  Arabic, with live results, matched-word highlights, strict or flexible vowel
  matching, optional match percentages, and inline translations.
- **Translation mode:** switch with one tap to search keywords across your
  downloaded translations, paired with each matching Arabic verse.
- **Built for action:** filter results by surah, copy ayahs, save directly into
  a collection, or tap any result to jump straight to that ayah in the reader.

### Study with Collections

Organize verses into named lists for daily wird, lessons, dua compilations, or
memorization plans.

- **Single or multi-ayah ranges:** add individual ayahs or multi-ayah ranges
  (including cross-surah ranges) from the reader, search results, or the
  collection detail screen.
- **Effortless organization:** drag handles to reorder entries, edit ranges or
  names anytime, swipe to remove with Undo, and launch reading right from the
  **Bookmarks** tab.
- **Dedicated reading view:** read an entire collection cleanly as **Cards** or
  a **Continuous** mushaf-style block, toggle translations, adjust text size
  (`A−` / `A+`), jump between entries, or open any entry in the reader with its
  full ayah range highlighted.
- **Works alongside bookmarks, highlights, and tags** in the **Bookmarks** tab.

### Everyday reading & listening

- Crisp Madani mushaf pages with light, dark, and sepia page themes.
- Translations and tafsir in many languages with adjustable text sizes.
- Audio recitations from multiple reciters with repeat, playback speed, and
  offline downloads.
- English and Indonesian interface support, reading bookmarks, recent pages,
  five highlight colors, and volume-key page navigation.

## Download

Get the latest APK from the
[releases page](https://github.com/xaepudin/mengaji/releases/latest).

Requires Android 7.0 (API 24) or newer.

## A note on the original project

Mengaji exists because of the wonderful work of the
[Quran for Android](https://github.com/quran/quran_android) team and its
contributors. All credit for the original app, its data, translations, and
infrastructure belongs to them.

The main additions in this fork are **Hifz mode**, **Lafzi-powered phonetic
search** (unified with translation search), and **collections**.

## Credits

- Original project: [Quran for Android](https://github.com/quran/quran_android)
  by the Quran.com team and its
  [contributors](https://github.com/quran/quran_android/blob/main/CONTRIBUTORS.md).
- Ayah search index from [Lafzi](https://github.com/lafzi/lafzi-android) and
  [lafzi-indexer](https://github.com/lafzi/lafzi-indexer).
- `me_quran.ttf`, used for search results and collection reading text, comes
  from the [Lafzi](https://github.com/lafzi/lafzi-android) project.
- Madani images from the
  [quran images project](https://github.com/quran/quran.com-images) on GitHub.
- Qaloon images used with permission of Nous Memes Editions Et Diffusion
  (Tunisia).
- Naskh images used with permission of SHL Info Systems.
- Translation, tafsir, and Arabic data come from
  [quranenc](https://quranenc.com) and
  [King Saud University](https://quran.ksu.edu.sa). A small number of
  translations also come from [tanzil](http://tanzil.net).

May Allah reward all the awesome contributors and translators of the original
project.

## Contributing

Bug reports and feature ideas are welcome in
[Issues](https://github.com/xaepudin/mengaji/issues).

For build, testing, and release instructions, see [DEVELOPING.md](DEVELOPING.md).

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE).

Please keep use of this code for non-profit purposes only. The data is licensed
under the licenses of the data's authors (typically
[CC BY-NC-ND](https://creativecommons.org/licenses/by-nc-nd/2.0/), but may
differ depending on the source of the data).
