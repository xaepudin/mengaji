package com.quran.labs.androidquran.ayahsearch

import com.google.common.truth.Truth.assertThat
import com.quran.mobile.translation.model.LocalTranslation
import org.junit.Test

class AyahSearchTranslationSelectionTest {

  @Test
  fun `uses the active translation`() {
    val selected = selectTranslation(
      activeTranslations = setOf("second.db"),
      downloadedTranslations = listOf(
        translation("first.db", displayOrder = 0),
        translation("second.db", displayOrder = 1)
      )
    )

    assertThat(selected?.filename).isEqualTo("second.db")
  }

  @Test
  fun `falls back to the first downloaded translation when none is active`() {
    val selected = selectTranslation(
      activeTranslations = emptySet(),
      downloadedTranslations = listOf(
        translation("second.db", displayOrder = 1),
        translation("first.db", displayOrder = 0)
      )
    )

    assertThat(selected?.filename).isEqualTo("first.db")
  }

  @Test
  fun `falls back to the first downloaded translation when no active translation is downloaded`() {
    val selected = selectTranslation(
      activeTranslations = setOf("missing.db"),
      downloadedTranslations = listOf(
        translation("other.db", displayOrder = 0)
      )
    )

    assertThat(selected?.filename).isEqualTo("other.db")
  }

  @Test
  fun `returns null when no translation is downloaded`() {
    val selected = selectTranslation(
      activeTranslations = setOf("first.db"),
      downloadedTranslations = emptyList()
    )

    assertThat(selected).isNull()
  }

  @Test
  fun `respects the display order when no translation is active`() {
    val selected = selectTranslation(
      activeTranslations = emptySet(),
      downloadedTranslations = listOf(
        translation("third.db", displayOrder = 2),
        translation("first.db", displayOrder = 0),
        translation("second.db", displayOrder = 1)
      )
    )

    assertThat(selected?.filename).isEqualTo("first.db")
  }

  private fun translation(filename: String, displayOrder: Int): LocalTranslation {
    return LocalTranslation(filename = filename, displayOrder = displayOrder)
  }
}
