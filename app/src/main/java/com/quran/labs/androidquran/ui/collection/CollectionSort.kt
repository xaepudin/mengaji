package com.quran.labs.androidquran.ui.collection

import com.quran.mobile.collection.model.AyahCollectionEntry

enum class CollectionEntrySort {
  /** User's saved custom order (supports explicit drag reordering). */
  MANUAL,

  /** Mushaf order from Al-Fatihah to An-Nas. */
  LOCATION_ASC,

  /** Reverse mushaf order from An-Nas to Al-Fatihah. */
  LOCATION_DESC;

  companion object {
    fun fromKey(raw: String?): CollectionEntrySort =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
  }
}

fun sortCollectionEntries(
  entries: List<AyahCollectionEntry>,
  sort: CollectionEntrySort
): List<AyahCollectionEntry> = when (sort) {
  CollectionEntrySort.MANUAL -> entries
  CollectionEntrySort.LOCATION_ASC -> entries.sortedWith(
    compareBy<AyahCollectionEntry>({ it.start }, { it.end }, { it.position }, { it.id })
  )

  CollectionEntrySort.LOCATION_DESC -> entries.sortedWith(
    compareByDescending<AyahCollectionEntry>({ it.start })
      .thenByDescending { it.end }
      .thenBy { it.position }
      .thenBy { it.id }
  )
}
