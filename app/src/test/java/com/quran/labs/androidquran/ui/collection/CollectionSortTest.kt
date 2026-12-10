package com.quran.labs.androidquran.ui.collection

import com.google.common.truth.Truth.assertThat
import com.quran.mobile.collection.model.AyahCollectionEntry
import org.junit.Test

class CollectionSortTest {
  private val entries = listOf(
    AyahCollectionEntry(
      id = 1L,
      collectionId = 10L,
      name = "Al-Qasas 28:24",
      startSura = 28,
      startAyah = 24,
      endSura = 28,
      endAyah = 24,
      position = 0
    ),
    AyahCollectionEntry(
      id = 2L,
      collectionId = 10L,
      name = "Ali Imran 3:38",
      startSura = 3,
      startAyah = 38,
      endSura = 3,
      endAyah = 38,
      position = 1
    ),
    AyahCollectionEntry(
      id = 3L,
      collectionId = 10L,
      name = "Al-Baqarah 2:255-256",
      startSura = 2,
      startAyah = 255,
      endSura = 2,
      endAyah = 256,
      position = 2
    )
  )

  @Test
  fun `manual preserves saved position order`() {
    val result = sortCollectionEntries(entries, CollectionEntrySort.MANUAL)
    assertThat(result.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
  }

  @Test
  fun `location asc sorts Al-Fatihah to An-Nas`() {
    val result = sortCollectionEntries(entries, CollectionEntrySort.LOCATION_ASC)
    assertThat(result.map { it.id }).containsExactly(3L, 2L, 1L).inOrder()
  }

  @Test
  fun `location desc sorts An-Nas to Al-Fatihah`() {
    val result = sortCollectionEntries(entries, CollectionEntrySort.LOCATION_DESC)
    assertThat(result.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
  }
}
