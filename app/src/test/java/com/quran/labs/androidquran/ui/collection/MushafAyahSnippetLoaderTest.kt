package com.quran.labs.androidquran.ui.collection

import com.google.common.truth.Truth.assertThat
import com.quran.labs.androidquran.ui.collection.MushafAyahSnippetLoader.ImageLineBand
import com.quran.labs.androidquran.ui.collection.MushafAyahSnippetLoader.Interval
import org.junit.Test

class MushafAyahSnippetLoaderTest {

  @Test
  fun `collection reading mode resolves keys and defaults safely`() {
    assertThat(CollectionReadingMode.fromKey("cards")).isEqualTo(CollectionReadingMode.CARDS)
    assertThat(CollectionReadingMode.fromKey("CARDS")).isEqualTo(CollectionReadingMode.CARDS)
    assertThat(CollectionReadingMode.fromKey("continuous")).isEqualTo(CollectionReadingMode.CONTINUOUS)
    assertThat(CollectionReadingMode.fromKey(null)).isEqualTo(CollectionReadingMode.CONTINUOUS)
    assertThat(CollectionReadingMode.fromKey("unknown")).isEqualTo(CollectionReadingMode.CONTINUOUS)
  }

  @Test
  fun `collection arabic style resolves keys and defaults safely`() {
    assertThat(CollectionArabicStyle.fromKey("me_quran")).isEqualTo(CollectionArabicStyle.ME_QURAN)
    assertThat(CollectionArabicStyle.fromKey("text")).isEqualTo(CollectionArabicStyle.ME_QURAN)
    assertThat(CollectionArabicStyle.fromKey("mushaf")).isEqualTo(CollectionArabicStyle.MUSHAF)
    assertThat(CollectionArabicStyle.fromKey("MUSHAF")).isEqualTo(CollectionArabicStyle.MUSHAF)
    assertThat(CollectionArabicStyle.fromKey(null)).isEqualTo(CollectionArabicStyle.MUSHAF)
    assertThat(CollectionArabicStyle.fromKey("unknown")).isEqualTo(CollectionArabicStyle.MUSHAF)
  }

  @Test
  fun `complementIntervals returns non-overlapping ghost regions around target cutouts`() {
    val middle = MushafAyahSnippetLoader.complementIntervals(
      minBound = 0f,
      maxBound = 1f,
      cutouts = listOf(Interval(0.25f, 0.70f))
    )
    assertThat(middle).hasSize(2)
    assertThat(middle[0].start).isWithin(0.0001f).of(0f)
    assertThat(middle[0].end).isWithin(0.0001f).of(0.25f)
    assertThat(middle[1].start).isWithin(0.0001f).of(0.70f)
    assertThat(middle[1].end).isWithin(0.0001f).of(1.0f)

    val fullCovered = MushafAyahSnippetLoader.complementIntervals(
      minBound = 0f,
      maxBound = 1f,
      cutouts = listOf(Interval(0f, 1f))
    )
    assertThat(fullCovered).isEmpty()

    val emptyCutouts = MushafAyahSnippetLoader.complementIntervals(
      minBound = 10f,
      maxBound = 200f,
      cutouts = emptyList()
    )
    assertThat(emptyCutouts).containsExactly(Interval(10f, 200f))

    val multiple = MushafAyahSnippetLoader.complementIntervals(
      minBound = 0f,
      maxBound = 100f,
      cutouts = listOf(Interval(0f, 20f), Interval(50f, 80f))
    )
    assertThat(multiple).containsExactly(Interval(20f, 50f), Interval(80f, 100f)).inOrder()
  }

  @Test
  fun `mergeIntervals combines overlapping and adjacent horizontal segments with clamping`() {
    val merged = MushafAyahSnippetLoader.mergeIntervals(
      intervals = listOf(
        Interval(0.60f, 0.99f),
        Interval(0.30f, 0.595f),
        Interval(0.02f, 0.15f)
      ),
      padding = 0.01f,
      minBound = 0f,
      maxBound = 1f
    )
    assertThat(merged).hasSize(2)
    assertThat(merged[0].start).isWithin(0.0001f).of(0.01f)
    assertThat(merged[0].end).isWithin(0.0001f).of(0.16f)
    assertThat(merged[1].start).isWithin(0.0001f).of(0.29f)
    assertThat(merged[1].end).isWithin(0.0001f).of(1.0f)
  }

  @Test
  fun `computeSingleLineRightShift shifts partial single-line RTL snippet to right margin`() {
    assertThat(MushafAyahSnippetLoader.computeSingleLineRightShift(0.62f, 1.0f))
      .isWithin(0.0001f).of(0.38f)
    assertThat(MushafAyahSnippetLoader.computeSingleLineRightShift(1.0f, 1.0f))
      .isWithin(0.0001f).of(0f)
    assertThat(MushafAyahSnippetLoader.computeSingleLineRightShift(1.05f, 1.0f))
      .isWithin(0.0001f).of(0f)
  }

  @Test
  fun `adjustVerticalBands resolves overlapping padded line bands at midpoint`() {
    val adjusted = MushafAyahSnippetLoader.adjustVerticalBands(
      listOf(
        ImageLineBand(line = 1, top = 100, bottom = 210, intervals = emptyList()),
        ImageLineBand(line = 2, top = 200, bottom = 310, intervals = emptyList()),
        ImageLineBand(line = 3, top = 320, bottom = 420, intervals = emptyList())
      )
    )
    assertThat(adjusted[0].bottom).isEqualTo(205)
    assertThat(adjusted[1].top).isEqualTo(205)
    assertThat(adjusted[1].bottom).isEqualTo(310)
    assertThat(adjusted[2].top).isEqualTo(320)
  }
}
