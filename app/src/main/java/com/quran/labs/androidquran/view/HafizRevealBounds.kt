package com.quran.labs.androidquran.view

import android.graphics.RectF
import com.quran.data.model.AyahGlyph.AyahEndGlyph
import com.quran.data.model.AyahGlyph.WordGlyph
import com.quran.data.model.SuraAyah
import com.quran.page.common.data.AyahBounds
import com.quran.page.common.data.AyahCoordinates
import com.quran.page.common.data.coordinates.GlyphCoords
import com.quran.page.common.data.coordinates.PageGlyphsCoords

/**
 * Computes how much of an ayah still has to be covered while hafiz mode is revealing it.
 *
 * The ayahinfo database used by the Madani pages has one row per word (with the ayah number
 * marker as the last row) but no glyph data, so word bounds are taken from those rows when
 * glyph data is not available.
 */
object HafizRevealBounds {

  /**
   * Returns true when [wordCoordinates] contains genuine per-word rows (multiple rows sharing a
   * line within an ayah, as in Classic Madani) rather than line-level rows (at most one row per
   * line per ayah, as in some experimental mushaf databases such as Shemerly or Tajweed).
   */
  internal fun hasWordLevelRows(wordCoordinates: Map<String, List<AyahBounds>>): Boolean {
    return wordCoordinates.values.any { rows ->
      val seenLines = HashSet<Int>(rows.size)
      rows.any { !seenLines.add(it.line) }
    }
  }

  /**
   * Number of revealable words in the ayah, or 0 when there is no word data.
   *
   * When [showAyahNumber] is true the ayah number marker is left visible, so it does not count
   * as a word to reveal.
   */
  fun wordCount(
    coordinates: AyahCoordinates,
    ayah: SuraAyah,
    showAyahNumber: Boolean
  ): Int {
    val glyphWords = glyphWords(coordinates.glyphCoordinates, ayah)
    if (glyphWords.isNotEmpty()) {
      return glyphWords.size
    }
    if (!hasWordLevelRows(coordinates.wordCoordinates)) {
      return 0
    }
    val rows = coordinates.wordCoordinates[key(ayah)] ?: return 0
    return if (showAyahNumber && rows.isNotEmpty()) rows.size - 1 else rows.size
  }

  /**
   * Bounds that still have to be covered after [revealedWords] words of [ayah] were revealed.
   *
   * Passing 0 returns the bounds of the whole ayah (minus the ayah number marker when
   * [showAyahNumber] is true). Returns an empty list when the ayah is fully revealed.
   */
  fun coveredBounds(
    coordinates: AyahCoordinates,
    ayah: SuraAyah,
    revealedWords: Int,
    showAyahNumber: Boolean
  ): List<RectF> {
    val glyphs = coordinates.glyphCoordinates
    if (glyphs != null && glyphWords(glyphs, ayah).isNotEmpty()) {
      return glyphCoveredBounds(glyphs, ayah, revealedWords, showAyahNumber)
    }

    val rows = if (hasWordLevelRows(coordinates.wordCoordinates)) {
      coordinates.wordCoordinates[key(ayah)]
    } else {
      null
    }
    if (!rows.isNullOrEmpty()) {
      return wordCoveredBounds(coordinates, ayah, rows, revealedWords, showAyahNumber)
    }

    // without any word data only a full cover is possible
    if (revealedWords > 0) {
      return emptyList()
    }
    return coordinates.ayahCoordinates[key(ayah)]?.map { it.bounds } ?: emptyList()
  }

  private fun glyphWords(glyphs: PageGlyphsCoords?, ayah: SuraAyah): List<GlyphCoords> =
    glyphs?.glyphsByAyah?.get(ayah)
      ?.filter { it.glyph is WordGlyph }
      ?.sortedBy { it.glyph.position }
      .orEmpty()

  private fun glyphCoveredBounds(
    glyphs: PageGlyphsCoords,
    ayah: SuraAyah,
    revealedWords: Int,
    showAyahNumber: Boolean
  ): List<RectF> {
    val ayahGlyphs = glyphs.glyphsByAyah[ayah] ?: return emptyList()
    val words = glyphWords(glyphs, ayah)
    val out = ArrayList<RectF>()
    appendGlyphCoveredBounds(
      ayahGlyphs = ayahGlyphs,
      words = words,
      lineBounds = glyphs.lineBounds,
      revealedWords = revealedWords,
      showAyahNumber = showAyahNumber,
      out = out
    )
    return out
  }

  internal fun appendGlyphCoveredBounds(
    ayahGlyphs: List<GlyphCoords>,
    words: List<GlyphCoords>,
    lineBounds: Map<Int, RectF>,
    revealedWords: Int,
    showAyahNumber: Boolean,
    out: MutableList<RectF>
  ) {
    if (words.isEmpty() || revealedWords >= words.size) {
      return
    }

    // everything after the last revealed word (in reading order) is still hidden
    val lastRevealedPosition =
      if (revealedWords <= 0) -1 else words[revealedWords - 1].glyph.position
    val hiddenByLine = LinkedHashMap<Int, RectF>()
    for (glyph in ayahGlyphs) {
      if (glyph.glyph.position <= lastRevealedPosition) {
        continue
      }
      if (showAyahNumber && glyph.glyph is AyahEndGlyph) {
        continue
      }
      val existing = hiddenByLine[glyph.line]
      if (existing == null) {
        hiddenByLine[glyph.line] = RectF(glyph.bounds)
      } else {
        existing.union(glyph.bounds)
      }
    }

    for ((line, bounds) in hiddenByLine) {
      alignWithPageLines(lineBounds, line, bounds)
      out.add(bounds)
    }
  }

  private fun wordCoveredBounds(
    coordinates: AyahCoordinates,
    ayah: SuraAyah,
    rows: List<AyahBounds>,
    revealedWords: Int,
    showAyahNumber: Boolean
  ): List<RectF> {
    val out = ArrayList<RectF>()
    appendWordCoveredBounds(
      rows = rows,
      pageLineBounds = computePageLineBounds(coordinates.ayahCoordinates),
      revealedWords = revealedWords,
      showAyahNumber = showAyahNumber,
      out = out
    )
    return out
  }

  internal fun appendWordCoveredBounds(
    rows: List<AyahBounds>,
    pageLineBounds: Map<Int, RectF>,
    revealedWords: Int,
    showAyahNumber: Boolean,
    out: MutableList<RectF>
  ) {
    // the last row of an ayah in the ayahinfo database is its ayah number marker
    val limit = if (showAyahNumber) rows.size - 1 else rows.size
    val startIndex = maxOf(0, revealedWords)
    if (limit <= 0 || startIndex >= limit) {
      return
    }

    val hiddenByLine = LinkedHashMap<Int, RectF>()
    for (i in startIndex until limit) {
      val word = rows[i]
      val existing = hiddenByLine[word.line]
      if (existing == null) {
        hiddenByLine[word.line] = RectF(word.bounds)
      } else {
        existing.union(word.bounds)
      }
    }

    for ((line, bounds) in hiddenByLine) {
      alignWithPageLines(pageLineBounds, line, bounds)
      out.add(bounds)
    }
  }

  private fun alignWithPageLines(
    pageLineBounds: Map<Int, RectF>,
    line: Int,
    bounds: RectF
  ) {
    val lineBounds = pageLineBounds[line] ?: return
    bounds.top = lineBounds.top
    bounds.bottom = lineBounds.bottom
    val maxInterLineGap = lineBounds.height() * 0.6f
    // Expand vertically to immediately adjacent lines, but never bridge across a sura header
    // or Bismillah gap (where line numbers may still be consecutive in some ayahinfo DBs).
    pageLineBounds[line - 1]?.let { previous ->
      val gap = lineBounds.top - previous.bottom
      if (gap in 0f..maxInterLineGap) {
        bounds.top = previous.bottom + gap / 2f
      }
    }
    pageLineBounds[line + 1]?.let { next ->
      val gap = next.top - lineBounds.bottom
      if (gap in 0f..maxInterLineGap) {
        bounds.bottom = lineBounds.bottom + gap / 2f
      }
    }
  }

  internal fun computePageLineBounds(
    ayahCoordinates: Map<String, List<AyahBounds>>
  ): Map<Int, RectF> {
    val result = HashMap<Int, RectF>()
    ayahCoordinates.values.forEach { ayahBounds ->
      ayahBounds.forEach { bound ->
        val lineBounds = result[bound.line]
        if (lineBounds == null) {
          result[bound.line] = RectF(bound.bounds)
        } else {
          lineBounds.union(bound.bounds)
        }
      }
    }
    return result
  }

  private fun key(ayah: SuraAyah): String = "${ayah.sura}:${ayah.ayah}"
}
