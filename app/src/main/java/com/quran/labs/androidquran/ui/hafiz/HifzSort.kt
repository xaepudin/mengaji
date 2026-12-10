package com.quran.labs.androidquran.ui.hafiz

import com.quran.mobile.collection.model.HifzEntry

enum class HifzSortBy(val defaultAscending: Boolean) {
  /** Review deadline / urgency (Asc = soonest/overdue first, Desc = latest due first). */
  DEADLINE(defaultAscending = true),

  /** Mushaf order (Asc = Al-Fatihah → An-Nas, Desc = An-Nas → Al-Fatihah). */
  LOCATION(defaultAscending = true),

  /** Creation time (Desc = newest first, Asc = oldest first). */
  DATE_ADDED(defaultAscending = false),

  /** Memorization strength (Asc = learning / weakest first, Desc = solid first). */
  STRENGTH(defaultAscending = true),

  /** Most recent Muraja'ah review timestamp (Asc = longest ago / never first, Desc = most recent first). */
  LAST_REVIEWED(defaultAscending = true),

  /** Alphabetical entry title (Asc = A → Z, Desc = Z → A). */
  TITLE(defaultAscending = true);

  companion object {
    fun fromKey(raw: String?): HifzSortBy =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEADLINE
  }
}

fun sortHifzEntries(
  entries: List<HifzEntry>,
  sortBy: HifzSortBy,
  ascending: Boolean,
  nowMillis: Long = System.currentTimeMillis()
): List<HifzEntry> {
  val comparator: Comparator<HifzEntry> = when (sortBy) {
    HifzSortBy.DEADLINE -> {
      val asc = compareBy<HifzEntry>(
        {
          when {
            it.isDue(nowMillis) -> 0
            it.isLearning -> 1
            else -> 2
          }
        },
        { if (it.isMemorized && it.nextReviewAt > 0L) it.nextReviewAt else Long.MAX_VALUE },
        { -it.createdAt },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }

    HifzSortBy.LOCATION -> {
      val asc = compareBy<HifzEntry>(
        { it.start },
        { it.end },
        { it.startPage },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }

    HifzSortBy.DATE_ADDED -> {
      val asc = compareBy<HifzEntry>(
        { it.createdAt },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }

    HifzSortBy.STRENGTH -> {
      val asc = compareBy<HifzEntry>(
        { if (it.isLearning) 0 else it.strength.coerceIn(1, 3) },
        { it.reviewCount },
        { it.start },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }

    HifzSortBy.LAST_REVIEWED -> {
      val asc = compareBy<HifzEntry>(
        { it.lastReviewedAt },
        { it.createdAt },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }

    HifzSortBy.TITLE -> {
      val asc = compareBy<HifzEntry>(
        { it.title.lowercase() },
        { it.start },
        { it.id }
      )
      if (ascending) asc else asc.reversed()
    }
  }
  return entries.sortedWith(comparator)
}
