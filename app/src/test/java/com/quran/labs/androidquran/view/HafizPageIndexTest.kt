package com.quran.labs.androidquran.view

import android.app.Application
import android.graphics.RectF
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.SuraAyah
import com.quran.page.common.data.AyahBounds
import com.quran.page.common.data.AyahCoordinates
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = Application::class, sdk = [33], qualifiers = "en")
@RunWith(RobolectricTestRunner::class)
class HafizPageIndexTest {

  @Test
  fun `precomputed word counts and wordsBefore match sorted reading order`() {
    val rows = mapOf(
      "1:2" to listOf(
        AyahBounds(2, 1, RectF(100f, 60f, 200f, 110f)),
        AyahBounds(2, 2, RectF(50f, 60f, 90f, 110f)),
        AyahBounds(2, 3, RectF(10f, 60f, 40f, 110f))
      ),
      "1:1" to listOf(
        AyahBounds(1, 1, RectF(100f, 0f, 200f, 50f)),
        AyahBounds(1, 2, RectF(10f, 0f, 90f, 50f))
      )
    )
    val merged = mapOf(
      "1:1" to listOf(AyahBounds(1, 1, RectF(10f, 0f, 200f, 50f))),
      "1:2" to listOf(AyahBounds(2, 1, RectF(10f, 60f, 200f, 110f)))
    )
    val coordinates = AyahCoordinates(1, merged, null, wordCoordinates = rows)

    val index = HafizPageIndex.build(coordinates)

    assertThat(index.entries.map { it.suraAyah })
      .containsExactly(SuraAyah(1, 1), SuraAyah(1, 2))
      .inOrder()
    assertThat(index.totalWords(showAyahNumbers = true)).isEqualTo(3)
    assertThat(index.totalWords(showAyahNumbers = false)).isEqualTo(5)
    assertThat(index.entry(1, 2)?.wordsBefore(showAyahNumbers = true)).isEqualTo(1)
    assertThat(index.entry(1, 2)?.wordsBefore(showAyahNumbers = false)).isEqualTo(2)

    val indexBounds = ArrayList<RectF>()
    index.appendCoveredBounds(index.entry(1, 2)!!, 1, true, indexBounds)
    val referenceBounds = HafizRevealBounds.coveredBounds(coordinates, SuraAyah(1, 2), 1, true)
    assertThat(indexBounds).isEqualTo(referenceBounds)
  }

  @Test
  fun `scoping to a single surah on a multi-surah page only hides that surah`() {
    val merged = mapOf(
      "112:1" to listOf(AyahBounds(1, 1, RectF(0f, 0f, 100f, 30f))),
      "113:1" to listOf(AyahBounds(4, 1, RectF(0f, 90f, 100f, 120f))),
      "113:2" to listOf(AyahBounds(5, 1, RectF(0f, 130f, 100f, 160f))),
      "114:1" to listOf(AyahBounds(8, 1, RectF(0f, 210f, 100f, 240f)))
    )
    val coordinates = AyahCoordinates(604, merged, null)

    val scoped = HafizPageIndex.build(
      coordinates = coordinates,
      scopeStart = SuraAyah(113, 1),
      scopeEnd = SuraAyah(113, 5)
    )

    assertThat(scoped.entries.map { it.suraAyah })
      .containsExactly(SuraAyah(113, 1), SuraAyah(113, 2))
      .inOrder()
    assertThat(scoped.entry(112, 1)).isNull()
    assertThat(scoped.entry(114, 1)).isNull()
  }
}
