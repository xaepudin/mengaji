package com.quran.labs.androidquran.ui.hafiz

import com.google.common.truth.Truth.assertThat
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import org.junit.Test

class HifzJuzBoundsTest {
  private val quranInfo = QuranInfo(MadaniDataSource())

  @Test
  fun `resolves exact ayah and page bounds for juz 1`() {
    val juz1 = resolveJuzBounds(quranInfo, 1)
    assertThat(juz1.juz).isEqualTo(1)
    assertThat(juz1.start).isEqualTo(SuraAyah(1, 1))
    assertThat(juz1.end).isEqualTo(SuraAyah(2, 141))
    assertThat(juz1.startPage).isEqualTo(1)
    assertThat(juz1.endPage).isEqualTo(21)
  }

  @Test
  fun `resolves exact ayah boundary between juz 6 and juz 7 on shared page 121`() {
    val juz6 = resolveJuzBounds(quranInfo, 6)
    val juz7 = resolveJuzBounds(quranInfo, 7)

    assertThat(juz6.end).isEqualTo(SuraAyah(5, 81))
    assertThat(juz7.start).isEqualTo(SuraAyah(5, 82))
    assertThat(juz6.endPage).isEqualTo(121)
    assertThat(juz7.startPage).isEqualTo(121)
  }

  @Test
  fun `resolves exact surah boundary between juz 29 and juz 30`() {
    val juz29 = resolveJuzBounds(quranInfo, 29)
    val juz30 = resolveJuzBounds(quranInfo, 30)

    assertThat(juz29.start).isEqualTo(SuraAyah(67, 1))
    assertThat(juz29.end).isEqualTo(SuraAyah(77, 50))
    assertThat(juz30.start).isEqualTo(SuraAyah(78, 1))
    assertThat(juz30.end).isEqualTo(SuraAyah(114, 6))
    assertThat(juz30.startPage).isEqualTo(582)
    assertThat(juz30.endPage).isEqualTo(604)
  }
}
