package com.quran.labs.androidquran.extra.feature.linebyline.presenter

import com.google.common.truth.Truth.assertThat
import com.quran.mobile.linebyline.data.dao.AyahHighlight
import com.quran.mobile.linebyline.data.dao.AyahMarkerInfo
import com.quran.mobile.mapper.imlaei.data.WordAlignment
import org.junit.Test

class LineWordBoundsEstimatorTest {

  @Test
  fun `splits single-line ayah into RTL words snapped to ink valleys`() {
    // 100-px wide line with 3 distinct ink blocks (words) separated by zero-ink gaps at x=40 and x=68
    val profile = IntArray(100)
    for (x in 15..36) profile[x] = 100 // word 3 (leftmost)
    for (x in 44..64) profile[x] = 100 // word 2 (middle)
    for (x in 72..90) profile[x] = 100 // word 1 (rightmost)

    val ayahBounds = listOf(AyahHighlight(1, 1, 1, 2, lineId = 5, left = 0.10f, right = 0.95f))
    val alignments = listOf(
      WordAlignment(1, 2, 1, listOf(1)),
      WordAlignment(1, 2, 2, listOf(2)),
      WordAlignment(1, 2, 3, listOf(3))
    )

    val words = LineWordBoundsEstimator.estimate(
      page = 1,
      ayahBounds = ayahBounds,
      ayahMarkers = emptyList(),
      wordAlignments = alignments,
      lineInkProfiles = mapOf(5 to profile)
    )

    assertThat(words).hasSize(3)
    // RTL reading order: word 1 is rightmost, word 3 is leftmost
    assertThat(words[0].left).isWithin(0.03f).of(0.68f)
    assertThat(words[0].right).isAtLeast(0.89f)
    assertThat(words[1].left).isWithin(0.03f).of(0.40f)
    assertThat(words[1].right).isEqualTo(words[0].left)
    assertThat(words[2].right).isEqualTo(words[1].left)
    assertThat(words[2].left).isAtMost(0.16f)
  }

  @Test
  fun `distributes words across multi-line ayah in top-to-bottom RTL order`() {
    val ayahBounds = listOf(
      AyahHighlight(1, 2, 2, 5, lineId = 3, left = 0.10f, right = 0.90f),
      AyahHighlight(2, 2, 2, 5, lineId = 4, left = 0.50f, right = 0.90f)
    )
    val alignments = (1..6).map { WordAlignment(2, 5, it, listOf(it)) }

    val words = LineWordBoundsEstimator.estimate(
      page = 2,
      ayahBounds = ayahBounds,
      ayahMarkers = listOf(
        AyahMarkerInfo(
          ayahId = 1,
          page = 2,
          sura = 2,
          ayah = 5,
          lineId = 4,
          codePoint = "5",
          centerX = 0.52f,
          centerY = 0.5f
        )
      ),
      wordAlignments = alignments,
      lineInkProfiles = emptyMap()
    )

    assertThat(words).hasSize(6)
    // First line is wider (0.80 vs ~0.36) so it gets 4 words, second line gets 2 words
    assertThat(words.take(4).all { it.line == 3 }).isTrue()
    assertThat(words.drop(4).all { it.line == 4 }).isTrue()
    // Words within line 3 strictly move right-to-left
    for (i in 0 until 3) {
      assertThat(words[i].left).isGreaterThan(words[i + 1].left)
    }
  }
}
