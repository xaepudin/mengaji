package com.quran.labs.androidquran.ayahsearch

/**
 * One ayah returned by the Lafzi style ayah search or shown in collection reading.
 *
 * [highlightRanges] are inclusive character ranges in [arabicText]. [translation] is optional and
 * is filled in by the screen when the user has a translation selected and the corresponding
 * preference is enabled. [translationSpanned] may hold the pre-parsed HTML text built off the
 * main thread to avoid jank during scrolling.
 */
data class AyahSearchResult(
  val ayahId: Int,
  val sura: Int,
  val ayah: Int,
  val arabicText: String,
  val highlightRanges: List<IntRange>,
  val relevance: Int,
  val translation: String? = null,
  val translationSpanned: CharSequence? = null
)
