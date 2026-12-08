package com.quran.mobile.collection.model

enum class HifzPageStatus {
  LEARNING,
  MEMORIZED;

  companion object {
    fun fromKey(raw: String): HifzPageStatus =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEARNING
  }
}

/**
 * Memorization state and lightweight spaced-review schedule for one mushaf page.
 *
 * [strength]: 1 = needs work, 2 = hesitated/okay, 3 = solid.
 */
data class MemorizedPage(
  val page: Int,
  val status: HifzPageStatus,
  val strength: Int = 2,
  val reviewCount: Int = 0,
  val lastReviewedAt: Long = 0L,
  val nextReviewAt: Long = 0L,
  val updatedAt: Long = 0L
) {
  fun isDue(nowMillis: Long): Boolean {
    return status == HifzPageStatus.MEMORIZED && nextReviewAt <= nowMillis
  }
}
