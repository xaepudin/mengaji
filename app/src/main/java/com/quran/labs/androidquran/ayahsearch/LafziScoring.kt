package com.quran.labs.androidquran.ayahsearch

import java.util.Arrays

/**
 * Scoring helpers ported from Lafzi's `SearchUtil` and `HighlightUtil` (lafzi-android, GPL-3.0).
 *
 * Lafzi ranks ayahs by finding the longest run of matched phonetic trigram positions and then
 * rewarding matches whose positions are close together. The same numbers are used here so that
 * results keep the ordering users expect from Lafzi.
 */
object LafziScoring {

  /**
   * Finds the longest contiguous (within [maxGap]) subsequence of [sequence].
   *
   * Port of `SearchUtil.longestContiguousSubsequence`. The input is not mutated.
   */
  fun longestContiguousSubsequence(sequence: List<Int>, maxGap: Int): List<Int> {
    if (sequence.isEmpty()) {
      return emptyList()
    }
    val arr = IntArray(sequence.size) { sequence[it] }
    val result = longestContiguousSubsequenceInPlace(arr, arr.size, maxGap)
    return result.asList()
  }

  /**
   * Primitive fast path operating on `sequence[0 until size]`. Sorts the slice in-place and
   * returns the longest contiguous subsequence as an [IntArray].
   */
  internal fun longestContiguousSubsequenceInPlace(
    sequence: IntArray,
    size: Int,
    maxGap: Int
  ): IntArray {
    if (size <= 0) return IntArray(0)
    Arrays.sort(sequence, 0, size)
    var start = 0
    var length = 0
    var maxStart = 0
    var maxLength = 0

    for (index in 0 until size - 1) {
      if (sequence[index + 1] - sequence[index] > maxGap) {
        length = 0
        start = index + 1
      } else {
        length++
        if (length > maxLength) {
          maxLength = length
          maxStart = start
        }
      }
    }

    maxLength++
    val end = (maxStart + maxLength).coerceAtMost(size)
    return sequence.copyOfRange(maxStart, end)
  }

  /**
   * Port of `SearchUtil.reciprocalDiffAverage`: the closer the positions, the higher the score.
   */
  fun reciprocalDiffAverage(positions: List<Int>): Double {
    val size = positions.size
    if (size == 1) {
      return 1.0
    }
    if (size < 2) {
      return 0.0
    }

    var total = 0.0
    for (index in 0 until size - 1) {
      val diff = positions[index + 1] - positions[index]
      if (diff > 0) {
        total += 1.0 / diff
      }
    }
    return total / (size - 1)
  }

  internal fun reciprocalDiffAverage(positions: IntArray): Double {
    val size = positions.size
    if (size == 1) return 1.0
    if (size < 2) return 0.0

    var total = 0.0
    for (index in 0 until size - 1) {
      val diff = positions[index + 1] - positions[index]
      if (diff > 0) {
        total += 1.0 / diff
      }
    }
    return total / (size - 1)
  }

  /**
   * Port of `HighlightUtil.longestHighlightLookforward`.
   *
   * The returned ranges are inclusive, matching Lafzi's `HighlightPosition` (whose end value is
   * passed to `Spannable.setSpan` after adding one).
   */
  fun longestHighlightLookforward(
    highlightSequences: List<Int>,
    minLength: Int
  ): List<IntRange> {
    if (highlightSequences.isEmpty()) {
      return emptyList()
    }
    val arr = IntArray(highlightSequences.size) { highlightSequences[it] }
    return longestHighlightLookforwardInPlace(arr, arr.size, minLength)
  }

  internal fun longestHighlightLookforwardInPlace(
    highlightSequences: IntArray,
    size: Int,
    minLength: Int
  ): List<IntRange> {
    if (size <= 0) return emptyList()
    Arrays.sort(highlightSequences, 0, size)
    if (size == 1) {
      return listOf(highlightSequences[0]..(highlightSequences[0] + minLength))
    }

    val results = ArrayList<IntRange>()
    var index = 0
    var next = 1
    while (index < size) {
      while (next < size && highlightSequences[next] - highlightSequences[next - 1] <= minLength + 1) {
        next++
      }

      results += highlightSequences[index]..highlightSequences[next - 1]
      index = next
      next++
    }
    return results
  }
}
