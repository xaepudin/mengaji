package com.quran.labs.androidquran.mutashabihat

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MutashabihatEngineTest {

  private val sampleVerses = listOf(
    VerseRecord(
      2, 58,
      "وَإِذْ قُلْنَا ٱدْخُلُوا۟ هَـٰذِهِ ٱلْقَرْيَةَ فَكُلُوا۟ مِنْهَا حَيْثُ شِئْتُمْ رَغَدًا"
    ),
    VerseRecord(
      7, 161,
      "وَإِذْ قِيلَ لَهُمُ ٱسْكُنُوا۟ هَـٰذِهِ ٱلْقَرْيَةَ وَكُلُوا۟ مِنْهَا حَيْثُ شِئْتُمْ"
    ),
    VerseRecord(
      55, 13,
      "فَبِأَىِّ ءَالَآءِ رَبِّكُمَا تُكَذِّبَانِ"
    ),
    VerseRecord(
      55, 16,
      "فَبِأَىِّ ءَالَآءِ رَبِّكُمَا تُكَذِّبَانِ"
    ),
    VerseRecord(
      112, 1,
      "قُلْ هُوَ ٱللَّهُ أَحَدٌ"
    )
  )

  @Test
  fun `finds classic mutashabih pair and highlights differing words`() {
    val engine = MutashabihatEngine(sampleVerses)
    val result = engine.findSimilar(2, 58)!!

    assertThat(result.matches).hasSize(1)
    val match = result.matches.single()
    assertThat(match.sura).isEqualTo(7)
    assertThat(match.ayah).isEqualTo(161)
    assertThat(match.similarityPercent).isIn(50..90)

    // Shared words ("هذه القرية منها حيث شئتم") are not marked different; "فكلوا" / "وكلوا" are
    val sourceDiffNorms = match.sourceDiff
      .filter { it.isDifferent }
      .map { MutashabihatEngine.normalizeWord(it.text) }
    val candDiffNorms = match.candidateDiff
      .filter { it.isDifferent }
      .map { MutashabihatEngine.normalizeWord(it.text) }

    assertThat(sourceDiffNorms).contains("فكلوا")
    assertThat(candDiffNorms).contains("وكلوا")
    assertThat(sourceDiffNorms).doesNotContain("القريه")
    assertThat(candDiffNorms).doesNotContain("القريه")
  }

  @Test
  fun `detects identical refrain verses as 100 percent match with zero diffs`() {
    val engine = MutashabihatEngine(sampleVerses)
    val result = engine.findSimilar(55, 13)!!

    assertThat(result.matches).hasSize(1)
    val match = result.matches.single()
    assertThat(match.sura).isEqualTo(55)
    assertThat(match.ayah).isEqualTo(16)
    assertThat(match.similarityPercent).isEqualTo(100)
    assertThat(match.sourceDiff.none { it.isDifferent }).isTrue()
    assertThat(match.candidateDiff.none { it.isDifferent }).isTrue()
  }

  @Test
  fun `returns empty matches for unrelated unique verse`() {
    val engine = MutashabihatEngine(sampleVerses)
    val result = engine.findSimilar(112, 1)!!
    assertThat(result.matches).isEmpty()
  }
}
