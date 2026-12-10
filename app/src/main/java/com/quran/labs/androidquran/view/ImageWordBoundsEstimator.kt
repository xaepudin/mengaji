package com.quran.labs.androidquran.view

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import com.quran.data.model.QuranText
import com.quran.data.model.SuraAyah
import com.quran.page.common.data.AyahBounds
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Estimates per-word [AyahBounds] rows for image-based mushaf databases whose `ayahinfo` table
 * only contains line-level ayah bounds (such as Madani Mushaf 1421, Madani 1440, Shemerly, and
 * Tajweed).
 *
 * Uses each ayah's Arabic words (weighted by base-letter width) combined with optional ink-valley
 * snapping from the mushaf page image so word-by-word and first-N-words Hifz modes work across
 * every mushaf page type.
 */
internal object ImageWordBoundsEstimator {

  private const val DEFAULT_WORD_WIDTH_FRACTION = 0.105f
  private const val MARKER_WIDTH_FRACTION = 0.048f

  data class LineInkProfile(
    val profile: IntArray,
    val pageWidthPx: Int
  )

  fun estimate(
    ayahCoordinates: Map<String, List<AyahBounds>>,
    verses: List<QuranText>,
    lineInkProfiles: Map<Int, LineInkProfile> = emptyMap(),
    firstAyahContinuedFromPrevPage: Boolean = false,
    lastAyahContinuesToNextPage: Boolean = false
  ): Map<String, List<AyahBounds>> {
    if (ayahCoordinates.isEmpty()) return emptyMap()

    val pageLineBounds = HafizRevealBounds.computePageLineBounds(ayahCoordinates)
    val typicalLineWidth = pageLineBounds.values
      .map { it.width() }
      .filter { it > 1f }
      .maxOrNull() ?: return emptyMap()

    val parsedAyahs = ayahCoordinates.keys
      .mapNotNull { key -> parseKey(key)?.let { key to it } }
      .sortedBy { it.second }
    if (parsedAyahs.isEmpty()) return emptyMap()

    val wordWeightsByKey = HashMap<String, List<Float>>(verses.size * 2)
    for (verse in verses) {
      val tokens = tokenizeArabicWords(verse.text)
      if (tokens.isNotEmpty()) {
        wordWeightsByKey["${verse.sura}:${verse.ayah}"] = tokens.map(::wordVisualWeight)
      }
    }

    // Average pixel width per word across complete ayahs with Arabic text on this page
    var totalCompleteWidth = 0f
    var totalCompleteWords = 0
    parsedAyahs.forEachIndexed { idx, (key, _) ->
      val isSplit = (idx == 0 && firstAyahContinuedFromPrevPage) ||
        (idx == parsedAyahs.lastIndex && lastAyahContinuesToNextPage)
      val weights = wordWeightsByKey[key]
      if (!isSplit && !weights.isNullOrEmpty()) {
        val segs = ayahCoordinates[key].orEmpty()
        val width = segs.sumOf { it.bounds.width().toDouble() }.toFloat()
        if (width > 1f) {
          totalCompleteWidth += width
          totalCompleteWords += weights.size
        }
      }
    }
    val avgWordWidth = if (totalCompleteWords > 0) {
      (totalCompleteWidth / totalCompleteWords).coerceIn(
        typicalLineWidth * 0.055f,
        typicalLineWidth * 0.18f
      )
    } else {
      typicalLineWidth * DEFAULT_WORD_WIDTH_FRACTION
    }
    val defaultMarkerWidth = typicalLineWidth * MARKER_WIDTH_FRACTION

    val result = HashMap<String, List<AyahBounds>>(parsedAyahs.size * 2)
    parsedAyahs.forEachIndexed { idx, (key, _) ->
      val rawSegs = ayahCoordinates[key].orEmpty()
        .filter { it.bounds.width() > 0f && it.bounds.height() > 0f }
        .sortedWith(compareBy<AyahBounds> { it.line }.thenByDescending { it.bounds.right })
      if (rawSegs.isEmpty()) return@forEachIndexed

      val isFirstContinued = idx == 0 && firstAyahContinuedFromPrevPage
      val isLastContinues = idx == parsedAyahs.lastIndex && lastAyahContinuesToNextPage
      val isSplit = isFirstContinued || isLastContinues

      // Reserve the ayah-end medallion at the left edge of the last segment when the ayah ends here
      val lastSeg = rawSegs.last()
      val markerWidth = if (!isLastContinues && lastSeg.bounds.width() > defaultMarkerWidth * 1.4f) {
        defaultMarkerWidth
      } else {
        0f
      }
      val textSegs = rawSegs.mapIndexed { sIdx, seg ->
        if (sIdx == rawSegs.lastIndex && markerWidth > 0f) {
          RectF(seg.bounds.left + markerWidth, seg.bounds.top, seg.bounds.right, seg.bounds.bottom)
        } else {
          RectF(seg.bounds)
        }
      }
      val totalTextWidth = textSegs.sumOf { it.width().toDouble() }.toFloat()
      val exactWeights = wordWeightsByKey[key]

      val pageWordWeights: List<Float> = when {
        !isSplit && !exactWeights.isNullOrEmpty() -> exactWeights
        isSplit && !exactWeights.isNullOrEmpty() && totalTextWidth > 1f -> {
          val estimatedCount = (totalTextWidth / avgWordWidth)
            .roundToInt()
            .coerceIn(1, max(1, exactWeights.size - 1))
          if (isFirstContinued) {
            exactWeights.takeLast(estimatedCount)
          } else {
            exactWeights.take(estimatedCount)
          }
        }
        totalTextWidth > 1f -> {
          val estimatedCount = (totalTextWidth / avgWordWidth).roundToInt().coerceAtLeast(1)
          List(estimatedCount) { 1f }
        }
        else -> listOf(1f)
      }

      val segmentWeightGroups = partitionWeightsAcrossSegments(textSegs, pageWordWeights)
      val rows = ArrayList<AyahBounds>(pageWordWeights.size + 1)
      var position = 1
      for (sIdx in rawSegs.indices) {
        val line = rawSegs[sIdx].line
        val segRect = textSegs[sIdx]
        val segWeights = segmentWeightGroups[sIdx]
        if (segWeights.isEmpty()) continue
        val slices = splitSegmentRtl(segRect, segWeights, lineInkProfiles[line])
        for (rect in slices) {
          rows.add(AyahBounds(line, position++, rect))
        }
      }

      // Append final ayah-number marker row to match HafizRevealBounds's convention:
      // when showAyahNumbers=true, the last row is left uncovered; when false, it is covered.
      val markerRect = if (markerWidth > 0f) {
        RectF(lastSeg.bounds.left, lastSeg.bounds.top, lastSeg.bounds.left + markerWidth, lastSeg.bounds.bottom)
      } else {
        RectF(lastSeg.bounds.left, lastSeg.bounds.top, lastSeg.bounds.left, lastSeg.bounds.bottom)
      }
      rows.add(AyahBounds(lastSeg.line, position, markerRect))
      result[key] = rows
    }

    return result
  }

  /**
   * Decodes the mushaf page image at reduced resolution off the main thread and computes column
   * ink density profiles for each line band in [ayahCoordinates].
   */
  fun computeLineInkProfiles(
    pageImageFile: File?,
    ayahCoordinates: Map<String, List<AyahBounds>>
  ): Map<Int, LineInkProfile> {
    if (pageImageFile == null || !pageImageFile.isFile || ayahCoordinates.isEmpty()) {
      return emptyMap()
    }
    val lineBounds = HafizRevealBounds.computePageLineBounds(ayahCoordinates)
    if (lineBounds.isEmpty()) return emptyMap()

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(pageImageFile.absolutePath, boundsOpts)
    val origW = boundsOpts.outWidth
    val origH = boundsOpts.outHeight
    if (origW <= 0 || origH <= 0) return emptyMap()

    val sampleSize = if (max(origW, origH) >= 1000) 2 else 1
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = try {
      BitmapFactory.decodeFile(pageImageFile.absolutePath, decodeOpts)
    } catch (_: OutOfMemoryError) {
      null
    } ?: return emptyMap()

    try {
      val bmpW = bitmap.width
      val bmpH = bitmap.height
      if (bmpW <= 0 || bmpH <= 0) return emptyMap()
      val scaleY = bmpH.toFloat() / origH
      val rowPixels = IntArray(bmpW)
      val profiles = HashMap<Int, LineInkProfile>(lineBounds.size * 2)

      for ((line, rect) in lineBounds) {
        val lineTopPx = (rect.top * scaleY).toInt().coerceIn(0, bmpH - 1)
        val lineBottomPx = (rect.bottom * scaleY).toInt().coerceIn(lineTopPx + 1, bmpH)
        val lineH = lineBottomPx - lineTopPx
        val yStart = (lineTopPx + lineH * 0.25f).toInt().coerceIn(0, bmpH - 1)
        val yEnd = (lineTopPx + lineH * 0.78f).toInt().coerceIn(yStart + 1, bmpH)
        val profile = IntArray(bmpW)
        var y = yStart
        while (y < yEnd) {
          bitmap.getPixels(rowPixels, 0, bmpW, 0, y, bmpW, 1)
          for (x in 0 until bmpW) {
            val p = rowPixels[x]
            val a = (p ushr 24) and 0xFF
            if (a > 32) {
              val r = (p ushr 16) and 0xFF
              val g = (p ushr 8) and 0xFF
              val b = p and 0xFF
              val lum = (r * 3 + g * 4 + b * 3) / 10
              val darkness = (255 - lum) * a / 255
              if (darkness > 24) {
                profile[x] += darkness
              }
            }
          }
          y += 2
        }
        profiles[line] = LineInkProfile(profile = profile, pageWidthPx = origW)
      }
      return profiles
    } finally {
      bitmap.recycle()
    }
  }

  internal fun tokenizeArabicWords(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    return text.trim()
      .split(WHITESPACE_REGEX)
      .filter { token -> token.any(::isArabicBaseLetter) }
  }

  internal fun wordVisualWeight(word: String): Float {
    var wt = 0f
    for (ch in word) {
      val code = ch.code
      if (code in 0x064B..0x065F || code == 0x0670 || code in 0x06D6..0x06ED) {
        continue
      }
      if (!isArabicBaseLetter(ch)) continue
      wt += when (ch) {
        'ا', 'أ', 'إ', 'آ', 'ٱ', 'ل' -> 0.65f
        'س', 'ش', 'ص', 'ض', 'ط', 'ظ' -> 1.35f
        else -> 1.0f
      }
    }
    return max(1.0f, wt) + 0.5f
  }

  private fun isArabicBaseLetter(ch: Char): Boolean {
    val code = ch.code
    return (code in 0x0621..0x063A) || (code in 0x0641..0x064A) || code == 0x0671
  }

  private fun partitionWeightsAcrossSegments(
    segs: List<RectF>,
    weights: List<Float>
  ): List<List<Float>> {
    val segCount = segs.size
    if (segCount == 1) return listOf(weights)
    val wordCount = weights.size
    val widths = FloatArray(segCount) { segs[it].width().coerceAtLeast(1f) }
    val totalWidth = widths.sum()

    val counts = IntArray(segCount)
    if (wordCount <= segCount) {
      val byWidth = (0 until segCount).sortedByDescending { widths[it] }
      for (i in 0 until wordCount) {
        counts[byWidth[i]] = 1
      }
    } else {
      val totalWeight = weights.sum().coerceAtLeast(1f)
      var assigned = 0
      var wIdx = 0
      for (s in 0 until segCount) {
        if (s == segCount - 1) {
          counts[s] = wordCount - assigned
        } else {
          val remainingSegs = segCount - 1 - s
          val maxForSeg = wordCount - assigned - remainingSegs
          val targetWeight = totalWeight * (widths[s] / totalWidth)
          var acc = 0f
          var taken = 0
          while (taken < maxForSeg && wIdx + taken < wordCount) {
            val nextW = weights[wIdx + taken]
            if (taken > 0 && abs((acc + nextW) - targetWeight) > abs(acc - targetWeight)) {
              break
            }
            acc += nextW
            taken++
          }
          counts[s] = max(1, taken)
          assigned += counts[s]
          wIdx += counts[s]
        }
      }
    }

    val groups = ArrayList<List<Float>>(segCount)
    var cursor = 0
    for (c in counts) {
      groups.add(weights.subList(cursor, (cursor + c).coerceAtMost(wordCount)))
      cursor += c
    }
    return groups
  }

  private fun splitSegmentRtl(
    seg: RectF,
    weights: List<Float>,
    inkProfile: LineInkProfile?
  ): List<RectF> {
    val count = weights.size
    if (count <= 1 || seg.width() <= 0f) {
      return listOf(RectF(seg))
    }

    val span = seg.width()
    val totalWeight = weights.sum().coerceAtLeast(1f)
    val smooth = inkProfile?.let { smoothProfile(it.profile) }
    val bmpW = inkProfile?.profile?.size ?: 0
    val origW = inkProfile?.pageWidthPx ?: 0

    val cuts = FloatArray(count - 1)
    var accWeight = 0f
    var prevRight = seg.right
    for (i in 0 until count - 1) {
      val curW = weights[i]
      val nextW = weights[i + 1]
      accWeight += curW
      val target = seg.right - span * (accWeight / totalWeight)
      val curSpan = span * (curW / totalWeight)
      val nextSpan = span * (nextW / totalWeight)
      val minAllowed = max(seg.left + nextSpan * 0.25f, target - nextSpan * 0.36f)
      val maxAllowed = min(prevRight - curSpan * 0.25f, target + curSpan * 0.36f)

      val cut = if (smooth != null && bmpW > 0 && origW > 0 && maxAllowed > minAllowed) {
        findBestValleyPageX(smooth, bmpW, origW, target, minAllowed, maxAllowed)
      } else {
        target.coerceIn(seg.left, prevRight)
      }
      cuts[i] = cut
      prevRight = cut
    }

    val rects = ArrayList<RectF>(count)
    var currentRight = seg.right
    for (cut in cuts) {
      rects.add(RectF(cut, seg.top, currentRight, seg.bottom))
      currentRight = cut
    }
    rects.add(RectF(seg.left, seg.top, currentRight, seg.bottom))
    return rects
  }

  private fun smoothProfile(profile: IntArray): IntArray {
    val n = profile.size
    val out = IntArray(n)
    for (x in 0 until n) {
      var sum = 0
      val lo = max(0, x - 2)
      val hi = min(n - 1, x + 2)
      for (k in lo..hi) {
        sum += profile[k]
      }
      out[x] = sum
    }
    return out
  }

  private fun findBestValleyPageX(
    smooth: IntArray,
    bmpW: Int,
    origW: Int,
    targetX: Float,
    minX: Float,
    maxX: Float
  ): Float {
    val scale = bmpW.toFloat() / origW
    val lo = (minX * scale).toInt().coerceIn(0, bmpW - 1)
    val hi = (maxX * scale).toInt().coerceIn(lo, bmpW - 1)
    val targetPx = (targetX * scale).toInt().coerceIn(lo, hi)

    var bestInk = Int.MAX_VALUE
    var bestPx = targetPx
    for (x in lo..hi) {
      val ink = smooth[x]
      if (ink < bestInk || (ink == bestInk && abs(x - targetPx) < abs(bestPx - targetPx))) {
        bestInk = ink
        bestPx = x
      }
    }

    if (bestInk == 0) {
      var gapL = bestPx
      while (gapL > lo && smooth[gapL - 1] == 0) gapL--
      var gapR = bestPx
      while (gapR < hi && smooth[gapR + 1] == 0) gapR++
      bestPx = (gapL + gapR) / 2
    }

    return (bestPx + 0.5f) / scale
  }

  private fun parseKey(key: String): SuraAyah? {
    val colon = key.indexOf(':')
    if (colon <= 0 || colon >= key.length - 1) return null
    val sura = key.substring(0, colon).toIntOrNull() ?: return null
    val ayah = key.substring(colon + 1).toIntOrNull() ?: return null
    return SuraAyah(sura, ayah)
  }

  private val WHITESPACE_REGEX = Regex("\\s+")
}
