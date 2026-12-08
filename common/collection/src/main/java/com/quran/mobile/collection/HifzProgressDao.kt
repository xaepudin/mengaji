package com.quran.mobile.collection

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.quran.data.di.AppScope
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.MemorizedPage
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Local persistence for page-level Hifz memorization tracking and spaced Muraja'ah review dates.
 */
@SingleIn(AppScope::class)
class HifzProgressDao @Inject constructor(
  private val database: CollectionsDatabase
) {
  private val queries
    get() = database.hifzProgressQueries

  fun pagesFlow(): Flow<List<MemorizedPage>> {
    return queries.allMemorizedPages()
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  fun pageFlow(page: Int): Flow<MemorizedPage?> {
    return queries.memorizedPageByNumber(page.toLong())
      .asFlow()
      .mapToOneOrNull(Dispatchers.IO)
      .map { row -> row?.toModel() }
      .distinctUntilChanged()
  }

  suspend fun pages(): List<MemorizedPage> = withContext(Dispatchers.IO) {
    queries.allMemorizedPages().executeAsList().map { it.toModel() }
  }

  suspend fun page(page: Int): MemorizedPage? = withContext(Dispatchers.IO) {
    queries.memorizedPageByNumber(page.toLong()).executeAsOneOrNull()?.toModel()
  }

  /**
   * Records a Muraja'ah review for [page] at [strength] (`1` = needs work, `2` = hesitated,
   * `3` = solid), marking it memorized and scheduling the next review date.
   */
  suspend fun logReview(
    page: Int,
    strength: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    val clampedStrength = strength.coerceIn(1, 3)
    queries.transaction {
      val existing = queries.memorizedPageByNumber(page.toLong()).executeAsOneOrNull()
      val nextCount = (existing?.review_count?.toInt() ?: 0) + 1
      val intervalDays = computeReviewIntervalDays(clampedStrength, nextCount)
      val nextReview = nowMillis + TimeUnit.DAYS.toMillis(intervalDays.toLong())
      queries.upsertMemorizedPage(
        page = page.toLong(),
        status = HifzPageStatus.MEMORIZED.name,
        strength = clampedStrength.toLong(),
        review_count = nextCount.toLong(),
        last_reviewed_at = nowMillis,
        next_review_at = nextReview,
        updated_at = nowMillis
      )
    }
  }

  /** Bulk-marks [pages] with [status]. Newly memorized pages start due in 3 days by default. */
  suspend fun markPages(
    pages: Collection<Int>,
    status: HifzPageStatus,
    strength: Int = 2,
    nowMillis: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    if (pages.isEmpty()) return@withContext
    val clampedStrength = strength.coerceIn(1, 3)
    val defaultNextReview = if (status == HifzPageStatus.MEMORIZED) {
      nowMillis + TimeUnit.DAYS.toMillis(computeReviewIntervalDays(clampedStrength, 1).toLong())
    } else {
      0L
    }
    queries.transaction {
      for (page in pages) {
        val existing = queries.memorizedPageByNumber(page.toLong()).executeAsOneOrNull()
        val reviewCount = existing?.review_count ?: 0L
        val lastReviewed = existing?.last_reviewed_at ?: nowMillis
        val nextReview = if (status == HifzPageStatus.MEMORIZED) {
          existing?.next_review_at?.takeIf { it > 0L } ?: defaultNextReview
        } else {
          0L
        }
        queries.upsertMemorizedPage(
          page = page.toLong(),
          status = status.name,
          strength = clampedStrength.toLong(),
          review_count = reviewCount,
          last_reviewed_at = lastReviewed,
          next_review_at = nextReview,
          updated_at = nowMillis
        )
      }
    }
  }

  suspend fun upsertPages(pages: List<MemorizedPage>) = withContext(Dispatchers.IO) {
    if (pages.isEmpty()) return@withContext
    queries.transaction {
      for (item in pages) {
        queries.upsertMemorizedPage(
          page = item.page.toLong(),
          status = item.status.name,
          strength = item.strength.coerceIn(1, 3).toLong(),
          review_count = item.reviewCount.coerceAtLeast(0).toLong(),
          last_reviewed_at = item.lastReviewedAt,
          next_review_at = item.nextReviewAt,
          updated_at = item.updatedAt
        )
      }
    }
  }

  suspend fun clearPages(pages: Collection<Int>) = withContext(Dispatchers.IO) {
    if (pages.isEmpty()) return@withContext
    queries.transaction {
      for (page in pages) {
        queries.deleteMemorizedPage(page.toLong())
      }
    }
  }

  private fun Memorized_pages.toModel() = MemorizedPage(
    page = page.toInt(),
    status = HifzPageStatus.fromKey(status),
    strength = strength.toInt(),
    reviewCount = review_count.toInt(),
    lastReviewedAt = last_reviewed_at,
    nextReviewAt = next_review_at,
    updatedAt = updated_at
  )

  companion object {
    fun computeReviewIntervalDays(strength: Int, reviewCount: Int): Int {
      return when (strength) {
        1 -> 1
        2 -> 3
        else -> when {
          reviewCount <= 1 -> 7
          reviewCount == 2 -> 14
          else -> 30
        }
      }
    }
  }
}
