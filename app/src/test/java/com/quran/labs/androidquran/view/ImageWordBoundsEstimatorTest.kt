package com.quran.labs.androidquran.view

import android.app.Application
import android.graphics.RectF
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.QuranText
import com.quran.data.model.SuraAyah
import com.quran.page.common.data.AyahBounds
import com.quran.page.common.data.AyahCoordinates
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = Application::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ImageWordBoundsEstimatorTest {

  @Test
  fun `estimates RTL word rows and marker slot compatible with HafizRevealBounds`() {
    val lineBounds = mapOf(
      "1:2" to listOf(AyahBounds(6, 1, RectF(100f, 500f, 900f, 580f)))
    )
    val verses = listOf(
      QuranText(1, 2, "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", null)
    )

    val estimated = ImageWordBoundsEstimator.estimate(
      ayahCoordinates = lineBounds,
      verses = verses
    )

    val rows = estimated["1:2"]!!
    // 4 words + 1 ayah-marker row at the end
    assertThat(rows).hasSize(5)
    assertThat(HafizRevealBounds.hasWordLevelRows(estimated)).isTrue()

    val coords = AyahCoordinates(1, lineBounds, null, wordCoordinates = estimated)
    assertThat(HafizRevealBounds.wordCount(coords, SuraAyah(1, 2), showAyahNumber = true))
      .isEqualTo(4)

    // Words strictly progress right-to-left
    for (i in 0 until 3) {
      assertThat(rows[i].bounds.left).isGreaterThan(rows[i + 1].bounds.left)
    }
    // Marker sits at the leftmost edge
    assertThat(rows.last().bounds.left).isEqualTo(100f)
    assertThat(rows.last().bounds.right).isEqualTo(rows[3].bounds.left)
  }

  @Test
  fun `snaps cuts to zero-ink valleys when ink profile is supplied`() {
    val lineBounds = mapOf(
      "1:3" to listOf(AyahBounds(7, 1, RectF(100f, 600f, 900f, 680f)))
    )
    val verses = listOf(QuranText(1, 3, "الرَّحْمَٰنِ الرَّحِيمِ", null))
    // 500px sampled profile for 1000px wide page (scale = 0.5). Put clean ink valley at page x=520 (bmp x=260)
    val profile = IntArray(500) { 100 }
    for (x in 256..264) profile[x] = 0

    val estimated = ImageWordBoundsEstimator.estimate(
      ayahCoordinates = lineBounds,
      verses = verses,
      lineInkProfiles = mapOf(7 to ImageWordBoundsEstimator.LineInkProfile(profile, pageWidthPx = 1000))
    )

    val rows = estimated["1:3"]!!
    assertThat(rows).hasSize(3) // 2 words + marker
    assertThat(rows[0].bounds.left).isWithin(8f).of(520f)
  }

  @Test
  fun `filters standalone waqf symbols when tokenizing Arabic text`() {
    val tokens = ImageWordBoundsEstimator.tokenizeArabicWords("ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى")
    assertThat(tokens).hasSize(6)
  }
}
