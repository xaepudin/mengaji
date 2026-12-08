package com.quran.mobile.collection

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Local persistence for user-curated Hifz targets (Surah, Page/Range, or Custom Ayah range).
 */
@SingleIn(AppScope::class)
class HifzEntryDao @Inject constructor(
  private val database: CollectionsDatabase
) {
  private val queries
    get() = database.hifzEntryQueries

  fun entriesFlow(): Flow<List<HifzEntry>> {
    return queries.allHifzEntries()
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  fun entryFlow(entryId: Long): Flow<HifzEntry?> {
    return queries.hifzEntryById(entryId)
      .asFlow()
      .mapToOneOrNull(Dispatchers.IO)
      .map { row -> row?.toModel() }
      .distinctUntilChanged()
  }

  fun entriesCoveringPageFlow(page: Int): Flow<List<HifzEntry>> {
    return queries.hifzEntriesCoveringPage(page.toLong(), page.toLong())
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  suspend fun entries(): List<HifzEntry> = withContext(Dispatchers.IO) {
    queries.allHifzEntries().executeAsList().map { it.toModel() }
  }

  suspend fun entry(entryId: Long): HifzEntry? = withContext(Dispatchers.IO) {
    queries.hifzEntryById(entryId).executeAsOneOrNull()?.toModel()
  }

  suspend fun addEntry(
    title: String,
    targetType: HifzTargetType,
    start: SuraAyah,
    end: SuraAyah,
    startPage: Int,
    endPage: Int,
    status: HifzPageStatus = HifzPageStatus.LEARNING,
    note: String = "",
    nowMillis: Long = System.currentTimeMillis()
  ): Long = withContext(Dispatchers.IO) {
    val cleanTitle = title.trim()
    val cleanNote = note.trim()
    val orderedStart = minOf(start, end)
    val orderedEnd = maxOf(start, end)
    val orderedStartPage = minOf(startPage, endPage)
    val orderedEndPage = maxOf(startPage, endPage)
    val initialNextReview = if (status == HifzPageStatus.MEMORIZED) {
      nowMillis + TimeUnit.DAYS.toMillis(HifzProgressDao.computeReviewIntervalDays(2, 1).toLong())
    } else {
      0L
    }
    val initialLastReviewed = if (status == HifzPageStatus.MEMORIZED) nowMillis else 0L
    queries.transactionWithResult {
      queries.insertHifzEntry(
        title = cleanTitle,
        target_type = targetType.name,
        start_sura = orderedStart.sura.toLong(),
        start_ayah = orderedStart.ayah.toLong(),
        end_sura = orderedEnd.sura.toLong(),
        end_ayah = orderedEnd.ayah.toLong(),
        start_page = orderedStartPage.toLong(),
        end_page = orderedEndPage.toLong(),
        status = status.name,
        strength = 2L,
        review_count = 0L,
        last_reviewed_at = initialLastReviewed,
        next_review_at = initialNextReview,
        created_at = nowMillis,
        note = cleanNote
      )
      queries.lastInsertedHifzEntryId().executeAsOne()
    }
  }

  suspend fun logReview(
    entryId: Long,
    strength: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    val clampedStrength = strength.coerceIn(1, 3)
    queries.transaction {
      val existing = queries.hifzEntryById(entryId).executeAsOneOrNull() ?: return@transaction
      val nextCount = existing.review_count.toInt() + 1
      val intervalDays = HifzProgressDao.computeReviewIntervalDays(clampedStrength, nextCount)
      val nextReview = nowMillis + TimeUnit.DAYS.toMillis(intervalDays.toLong())
      queries.updateHifzEntryReview(
        status = HifzPageStatus.MEMORIZED.name,
        strength = clampedStrength.toLong(),
        review_count = nextCount.toLong(),
        last_reviewed_at = nowMillis,
        next_review_at = nextReview,
        _id = entryId
      )
    }
  }

  suspend fun markLearning(entryId: Long) = withContext(Dispatchers.IO) {
    queries.transaction {
      val existing = queries.hifzEntryById(entryId).executeAsOneOrNull() ?: return@transaction
      queries.updateHifzEntryReview(
        status = HifzPageStatus.LEARNING.name,
        strength = existing.strength,
        review_count = existing.review_count,
        last_reviewed_at = existing.last_reviewed_at,
        next_review_at = 0L,
        _id = entryId
      )
    }
  }

  suspend fun updateDetails(entryId: Long, title: String, note: String) = withContext(Dispatchers.IO) {
    queries.updateHifzEntryDetails(
      title = title.trim(),
      note = note.trim(),
      _id = entryId
    )
  }

  suspend fun deleteEntry(entryId: Long) = withContext(Dispatchers.IO) {
    queries.deleteHifzEntry(entryId)
  }

  private fun Hifz_entries.toModel() = HifzEntry(
    id = _id,
    title = title,
    targetType = HifzTargetType.fromKey(target_type),
    start = SuraAyah(start_sura.toInt(), start_ayah.toInt()),
    end = SuraAyah(end_sura.toInt(), end_ayah.toInt()),
    startPage = start_page.toInt(),
    endPage = end_page.toInt(),
    status = HifzPageStatus.fromKey(status),
    strength = strength.toInt(),
    reviewCount = review_count.toInt(),
    lastReviewedAt = last_reviewed_at,
    nextReviewAt = next_review_at,
    createdAt = created_at,
    note = note
  )
}
