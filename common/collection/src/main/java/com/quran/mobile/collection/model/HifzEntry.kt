package com.quran.mobile.collection.model

import com.quran.data.model.SuraAyah

enum class HifzTargetType {
  SURAH,
  JUZ,
  PAGE,
  AYAH_RANGE;

  companion object {
    fun fromKey(raw: String?): HifzTargetType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AYAH_RANGE
  }
}

/**
 * An explicit Hifz memorization target added by the user (a surah, juz, page/page range, or custom
 * ayah range) along with its learning/memorized state and spaced Muraja'ah review schedule.
 */
data class HifzEntry(
  val id: Long,
  val title: String,
  val targetType: HifzTargetType,
  val start: SuraAyah,
  val end: SuraAyah,
  val startPage: Int,
  val endPage: Int,
  val status: HifzPageStatus,
  val strength: Int,
  val reviewCount: Int,
  val lastReviewedAt: Long,
  val nextReviewAt: Long,
  val createdAt: Long,
  val note: String = ""
) {
  val isMemorized: Boolean get() = status == HifzPageStatus.MEMORIZED
  val isLearning: Boolean get() = status == HifzPageStatus.LEARNING

  fun isDue(nowMillis: Long = System.currentTimeMillis()): Boolean =
    isMemorized && nextReviewAt > 0L && nextReviewAt <= nowMillis

  fun coversPage(page: Int): Boolean = page in startPage..endPage
}
