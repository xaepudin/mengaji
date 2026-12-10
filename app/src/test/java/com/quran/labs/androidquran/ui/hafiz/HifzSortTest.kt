package com.quran.labs.androidquran.ui.hafiz

import com.google.common.truth.Truth.assertThat
import com.quran.data.model.SuraAyah
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import org.junit.Test
import java.util.concurrent.TimeUnit

class HifzSortTest {
  private val now = 1_700_000_000_000L
  private val day = TimeUnit.DAYS.toMillis(1)

  private val overdueEntry = HifzEntry(
    id = 1L,
    title = "Al-Mulk",
    targetType = HifzTargetType.SURAH,
    start = SuraAyah(67, 1),
    end = SuraAyah(67, 30),
    startPage = 562,
    endPage = 564,
    status = HifzPageStatus.MEMORIZED,
    strength = 1,
    reviewCount = 3,
    lastReviewedAt = now - 5 * day,
    nextReviewAt = now - 2 * day,
    createdAt = now - 10 * day
  )

  private val learningEntry = HifzEntry(
    id = 2L,
    title = "Juz 30",
    targetType = HifzTargetType.JUZ,
    start = SuraAyah(78, 1),
    end = SuraAyah(114, 6),
    startPage = 582,
    endPage = 604,
    status = HifzPageStatus.LEARNING,
    strength = 2,
    reviewCount = 0,
    lastReviewedAt = 0L,
    nextReviewAt = 0L,
    createdAt = now - 2 * day
  )

  private val upcomingEntry = HifzEntry(
    id = 3L,
    title = "Al-Fatihah",
    targetType = HifzTargetType.SURAH,
    start = SuraAyah(1, 1),
    end = SuraAyah(1, 7),
    startPage = 1,
    endPage = 1,
    status = HifzPageStatus.MEMORIZED,
    strength = 3,
    reviewCount = 8,
    lastReviewedAt = now - 1 * day,
    nextReviewAt = now + 6 * day,
    createdAt = now - 30 * day
  )

  private val allEntries = listOf(upcomingEntry, learningEntry, overdueEntry)

  @Test
  fun `deadline sorts soonest due first when ascending and reverses when descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.DEADLINE, ascending = true, nowMillis = now)
    assertThat(asc.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.DEADLINE, ascending = false, nowMillis = now)
    assertThat(desc.map { it.id }).containsExactly(3L, 2L, 1L).inOrder()
  }

  @Test
  fun `location sorts by Quran order ascending and descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.LOCATION, ascending = true, nowMillis = now)
    assertThat(asc.map { it.id }).containsExactly(3L, 1L, 2L).inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.LOCATION, ascending = false, nowMillis = now)
    assertThat(desc.map { it.id }).containsExactly(2L, 1L, 3L).inOrder()
  }

  @Test
  fun `date added sorts oldest first when ascending and newest first when descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.DATE_ADDED, ascending = true, nowMillis = now)
    assertThat(asc.map { it.id }).containsExactly(3L, 1L, 2L).inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.DATE_ADDED, ascending = false, nowMillis = now)
    assertThat(desc.map { it.id }).containsExactly(2L, 1L, 3L).inOrder()
  }

  @Test
  fun `strength sorts learning and weakest first when ascending and solid first when descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.STRENGTH, ascending = true, nowMillis = now)
    assertThat(asc.map { it.id }).containsExactly(2L, 1L, 3L).inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.STRENGTH, ascending = false, nowMillis = now)
    assertThat(desc.map { it.id }).containsExactly(3L, 1L, 2L).inOrder()
  }

  @Test
  fun `last reviewed sorts never and longest ago first when ascending and most recent when descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.LAST_REVIEWED, ascending = true, nowMillis = now)
    assertThat(asc.map { it.id }).containsExactly(2L, 1L, 3L).inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.LAST_REVIEWED, ascending = false, nowMillis = now)
    assertThat(desc.map { it.id }).containsExactly(3L, 1L, 2L).inOrder()
  }

  @Test
  fun `title sorts alphabetically ascending and descending`() {
    val asc = sortHifzEntries(allEntries, HifzSortBy.TITLE, ascending = true, nowMillis = now)
    assertThat(asc.map { it.title }).containsExactly("Al-Fatihah", "Al-Mulk", "Juz 30").inOrder()

    val desc = sortHifzEntries(allEntries, HifzSortBy.TITLE, ascending = false, nowMillis = now)
    assertThat(desc.map { it.title }).containsExactly("Juz 30", "Al-Mulk", "Al-Fatihah").inOrder()
  }
}
