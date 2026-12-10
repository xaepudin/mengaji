package com.quran.labs.androidquran.khatam

enum class KhatamGoalType(val key: String) {
  FINISH_IN_DAYS("days"),
  PAGES_PER_DAY("pages");

  companion object {
    fun fromKey(key: String?): KhatamGoalType =
      entries.firstOrNull { it.key == key } ?: FINISH_IN_DAYS
  }
}

/**
 * Immutable snapshot of the user's active (or inactive) Khatam / Daily Reading Plan.
 */
data class KhatamPlanState(
  val isActive: Boolean = false,
  val goalType: KhatamGoalType = KhatamGoalType.FINISH_IN_DAYS,
  val targetDays: Int = 30,
  val fixedDailyPages: Int = 20,
  val totalPages: Int = 604,
  val currentPage: Int = 1,
  val pagesCompletedInCycle: Int = 0,
  val todayDateKey: String = "",
  val todayPagesRead: Int = 0,
  val todayLoggedPages: Set<Int> = emptySet(),
  val streakDays: Int = 0,
  val lastGoalMetDateKey: String = "",
  val startedAtMillis: Long = 0L,
  val completedKhatams: Int = 0
) {
  val remainingPages: Int
    get() = (totalPages - pagesCompletedInCycle).coerceAtLeast(0)

  val isCycleComplete: Boolean
    get() = isActive && pagesCompletedInCycle >= totalPages

  /**
   * Target pages for today.
   * For [KhatamGoalType.FINISH_IN_DAYS], dynamically adjusts to keep the user on schedule based
   * on pages remaining at the start of today and days remaining.
   */
  fun dailyTargetPages(nowMillis: Long = System.currentTimeMillis()): Int = when (goalType) {
    KhatamGoalType.PAGES_PER_DAY -> fixedDailyPages.coerceIn(1, totalPages.coerceAtLeast(1))
    KhatamGoalType.FINISH_IN_DAYS -> {
      val elapsedDays = if (startedAtMillis > 0L) {
        ((nowMillis - startedAtMillis) / MILLIS_PER_DAY).toInt().coerceAtLeast(0)
      } else {
        0
      }
      val daysLeft = (targetDays - elapsedDays).coerceAtLeast(1)
      val remainingAtStartOfToday = (remainingPages + todayPagesRead).coerceAtMost(totalPages)
      ((remainingAtStartOfToday + daysLeft - 1) / daysLeft).coerceAtLeast(1)
    }
  }

  fun isDailyGoalMet(nowMillis: Long = System.currentTimeMillis()): Boolean =
    isActive && todayPagesRead >= dailyTargetPages(nowMillis)

  val overallProgressFraction: Float
    get() = if (totalPages > 0) (pagesCompletedInCycle.toFloat() / totalPages).coerceIn(0f, 1f) else 0f

  fun todayProgressFraction(nowMillis: Long = System.currentTimeMillis()): Float {
    val target = dailyTargetPages(nowMillis)
    return if (target > 0) (todayPagesRead.toFloat() / target).coerceIn(0f, 1f) else 0f
  }

  fun estimatedDaysRemaining(nowMillis: Long = System.currentTimeMillis()): Int {
    if (remainingPages <= 0) return 0
    val pace = dailyTargetPages(nowMillis).coerceAtLeast(1)
    return (remainingPages + pace - 1) / pace
  }

  val nextPageToRead: Int
    get() = currentPage.coerceIn(1, totalPages.coerceAtLeast(1))

  companion object {
    private const val MILLIS_PER_DAY = 86_400_000L
  }
}
