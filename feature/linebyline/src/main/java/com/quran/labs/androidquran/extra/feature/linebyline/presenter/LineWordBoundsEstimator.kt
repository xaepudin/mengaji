package com.quran.labs.androidquran.extra.feature.linebyline.presenter

import com.quran.data.model.SuraAyah
import com.quran.mobile.linebyline.data.dao.AyahHighlight
import com.quran.mobile.linebyline.data.dao.AyahMarkerInfo
import com.quran.mobile.linebyline.data.dao.WordHighlight
import com.quran.mobile.mapper.imlaei.data.WordAlignment
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Estimates per-word horizontal bounds for line-by-line mushaf databases whose `ayah_glyphs`
 * table is empty (such as `madani_1441_lines`).
 *
 * Uses each ayah's exact Uthmani word count from [WordAlignment] combined with the actual ink
 * density profile of each line bitmap so word boundaries snap cleanly to inter-word valleys.
 */
internal object LineWordBoundsEstimator {

  private const val DEFAULT_AVG_WORD_WIDTH = 0.105f
  private const val MARKER_HALF_WIDTH = 0.022f
  private const val INK_EDGE_PAD = 0.004f

  fun estimate(
    page: Int,
    ayahBounds: List<AyahHighlight>,
    ayahMarkers: List<AyahMarkerInfo>,
    wordAlignments: List<WordAlignment>,
    lineInkProfiles: Map<Int, IntArray>,
    firstAyahContinuedFromPrevPage: Boolean = false,
    lastAyahContinuesToNextPage: Boolean = false
  ): List<WordHighlight> {
    if (ayahBounds.isEmpty()) return emptyList()

    val boundsByAyah = LinkedHashMap<SuraAyah, MutableList<AyahHighlight>>()
    for (bound in ayahBounds) {
      boundsByAyah.getOrPut(SuraAyah(bound.sura, bound.ayah)) { mutableListOf() }.add(bound)
    }
    val orderedAyahs = boundsByAyah.keys.toList()
    val markersByAyah = ayahMarkers.groupBy { SuraAyah(it.sura, it.ayah) }
    val exactWordCounts = wordAlignments
      .groupBy { SuraAyah(it.sura, it.ayah) }
      .mapValues { (_, alignments) ->
        alignments.flatMap { it.glyphWordNumbers }.maxOrNull() ?: alignments.size
      }

    // Tighten each ayah's line segments to actual text ink (excluding outer margins and ayah marker)
    val cleanedByAyah = LinkedHashMap<SuraAyah, List<TextSegment>>(orderedAyahs.size)
    for (ayah in orderedAyahs) {
      val rawSegs = boundsByAyah[ayah].orEmpty()
        .sortedWith(compareBy<AyahHighlight> { it.lineId }.thenByDescending { it.right })
      val markers = markersByAyah[ayah].orEmpty()
      val cleaned = rawSegs.map { seg ->
        cleanSegment(seg, markers, lineInkProfiles[seg.lineId])
      }
      cleanedByAyah[ayah] = cleaned
    }

    // Average normalized word width across complete ayahs on this page (fallback for split-page ayahs)
    var totalCompleteWidth = 0f
    var totalCompleteWords = 0
    orderedAyahs.forEachIndexed { idx, ayah ->
      val isSplit = (idx == 0 && firstAyahContinuedFromPrevPage) ||
        (idx == orderedAyahs.lastIndex && lastAyahContinuesToNextPage)
      val exact = exactWordCounts[ayah] ?: 0
      if (!isSplit && exact > 0) {
        val span = cleanedByAyah[ayah].orEmpty().sumOf { (it.right - it.left).toDouble() }.toFloat()
        if (span > 0f) {
          totalCompleteWidth += span
          totalCompleteWords += exact
        }
      }
    }
    val avgWordWidth = if (totalCompleteWords > 0) {
      (totalCompleteWidth / totalCompleteWords).coerceIn(0.055f, 0.18f)
    } else {
      DEFAULT_AVG_WORD_WIDTH
    }

    val result = ArrayList<WordHighlight>()
    var nextId = 1
    orderedAyahs.forEachIndexed { idx, ayah ->
      val segs = cleanedByAyah[ayah].orEmpty()
      if (segs.isEmpty()) return@forEachIndexed
      val totalSpan = segs.sumOf { (it.right - it.left).toDouble() }.toFloat()
      val isSplit = (idx == 0 && firstAyahContinuedFromPrevPage) ||
        (idx == orderedAyahs.lastIndex && lastAyahContinuesToNextPage)
      val exact = exactWordCounts[ayah] ?: 0

      val wordCount = when {
        !isSplit && exact > 0 -> exact
        totalSpan > 0f -> {
          val estimated = (totalSpan / avgWordWidth).roundToInt().coerceAtLeast(1)
          if (exact > 1) estimated.coerceIn(1, exact - 1) else estimated
        }
        else -> 1
      }

      val countsPerSeg = distributeWordsAcrossSegments(segs, wordCount)
      var glyphPosition = 1
      for (sIdx in segs.indices) {
        val seg = segs[sIdx]
        val k = countsPerSeg[sIdx]
        if (k <= 0) continue
        val slices = splitSegmentRtl(seg, k, lineInkProfiles[seg.lineId])
        for ((wLeft, wRight) in slices) {
          result.add(
            WordHighlight(
              id = nextId++,
              page = page,
              line = seg.lineId,
              sura = ayah.sura,
              ayah = ayah.ayah,
              glyphPosition = glyphPosition++,
              left = wLeft,
              right = wRight
            )
          )
        }
      }
    }
    return result
  }

  private data class TextSegment(
    val lineId: Int,
    val left: Float,
    val right: Float
  )

  private fun cleanSegment(
    seg: AyahHighlight,
    markers: List<AyahMarkerInfo>,
    inkProfile: IntArray?
  ): TextSegment {
    var left = seg.left.coerceIn(0f, 1f)
    var right = seg.right.coerceIn(left, 1f)

    // Exclude ayah-end medallion if it sits at the left end of this segment
    val marker = markers.firstOrNull {
      it.lineId == seg.lineId && it.centerX in (left - 0.02f)..(right + 0.02f)
    }
    if (marker != null) {
      val afterMarker = marker.centerX + MARKER_HALF_WIDTH
      if (afterMarker < right - 0.02f && afterMarker > left) {
        left = afterMarker
      }
    }

    if (inkProfile != null && inkProfile.isNotEmpty() && right > left) {
      val w = inkProfile.size
      val pxLeft = (left * w).toInt().coerceIn(0, w - 1)
      val pxRight = (right * w).toInt().coerceIn(pxLeft, w - 1)
      var inkStart = -1
      var inkEnd = -1
      for (x in pxLeft..pxRight) {
        if (inkProfile[x] > 0) {
          if (inkStart == -1) inkStart = x
          inkEnd = x
        }
      }
      if (inkStart != -1 && inkEnd > inkStart) {
        left = max(left, (inkStart.toFloat() / w) - INK_EDGE_PAD)
        right = min(right, ((inkEnd + 1).toFloat() / w) + INK_EDGE_PAD)
      }
    }

    return TextSegment(seg.lineId, left, max(left, right))
  }

  private fun distributeWordsAcrossSegments(
    segs: List<TextSegment>,
    totalWords: Int
  ): IntArray {
    val n = segs.size
    val counts = IntArray(n)
    if (n == 1) {
      counts[0] = totalWords
      return counts
    }
    val widths = FloatArray(n) { (segs[it].right - segs[it].left).coerceAtLeast(0.001f) }
    val totalWidth = widths.sum()
    if (totalWords <= n) {
      // Assign 1 word to the widest segments
      val byWidth = (0 until n).sortedByDescending { widths[it] }
      for (i in 0 until totalWords) {
        counts[byWidth[i]] = 1
      }
      return counts
    }

    // Every segment gets at least 1 word; distribute remainder proportionally by width
    var assigned = 0
    val remainders = FloatArray(n)
    for (i in 0 until n) {
      val exact = totalWords * (widths[i] / totalWidth)
      val base = max(1, exact.toInt())
      counts[i] = base
      assigned += base
      remainders[i] = exact - base
    }
    while (assigned < totalWords) {
      var bestIdx = 0
      for (i in 1 until n) {
        if (remainders[i] > remainders[bestIdx]) bestIdx = i
      }
      counts[bestIdx]++
      remainders[bestIdx] -= 1f
      assigned++
    }
    while (assigned > totalWords) {
      var worstIdx = -1
      for (i in 0 until n) {
        if (counts[i] > 1 && (worstIdx == -1 || remainders[i] < remainders[worstIdx])) {
          worstIdx = i
        }
      }
      if (worstIdx == -1) break
      counts[worstIdx]--
      remainders[worstIdx] += 1f
      assigned--
    }
    return counts
  }

  /**
   * Splits [seg] into [wordCount] RTL slices (word 1 is rightmost, word [wordCount] is leftmost),
   * snapping each interior boundary to the lowest-ink valley near its expected position.
   */
  private fun splitSegmentRtl(
    seg: TextSegment,
    wordCount: Int,
    inkProfile: IntArray?
  ): List<Pair<Float, Float>> {
    if (wordCount <= 1 || seg.right <= seg.left) {
      return listOf(seg.left to seg.right)
    }

    val span = seg.right - seg.left
    val step = span / wordCount
    val cuts = FloatArray(wordCount - 1)
    val smooth = inkProfile?.let { smoothProfile(it) }
    val w = inkProfile?.size ?: 0

    var prevRight = seg.right
    for (i in 1 until wordCount) {
      val target = seg.right - step * i
      val minAllowed = max(seg.left + step * 0.25f, target - step * 0.36f)
      val maxAllowed = min(prevRight - step * 0.25f, target + step * 0.36f)
      val cut = if (smooth != null && w > 0 && maxAllowed > minAllowed) {
        findBestValleyNormalized(smooth, w, target, minAllowed, maxAllowed)
      } else {
        target.coerceIn(seg.left, prevRight)
      }
      cuts[i - 1] = cut
      prevRight = cut
    }

    val slices = ArrayList<Pair<Float, Float>>(wordCount)
    var currentRight = seg.right
    for (cut in cuts) {
      slices.add(cut to currentRight)
      currentRight = cut
    }
    slices.add(seg.left to currentRight)
    return slices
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

  private fun findBestValleyNormalized(
    smooth: IntArray,
    width: Int,
    targetNorm: Float,
    minNorm: Float,
    maxNorm: Float
  ): Float {
    val lo = (minNorm * width).toInt().coerceIn(0, width - 1)
    val hi = (maxNorm * width).toInt().coerceIn(lo, width - 1)
    val targetPx = (targetNorm * width).toInt().coerceIn(lo, hi)

    var bestInk = Int.MAX_VALUE
    var bestX = targetPx
    for (x in lo..hi) {
      val ink = smooth[x]
      if (ink < bestInk || (ink == bestInk && abs(x - targetPx) < abs(bestX - targetPx))) {
        bestInk = ink
        bestX = x
      }
    }

    // If best valley is part of a zero-ink plateau, pick the midpoint of that gap
    if (bestInk == 0) {
      var gapL = bestX
      while (gapL > lo && smooth[gapL - 1] == 0) gapL--
      var gapR = bestX
      while (gapR < hi && smooth[gapR + 1] == 0) gapR++
      bestX = (gapL + gapR) / 2
    }

    return bestX.toFloat() / width
  }
}
