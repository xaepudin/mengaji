package com.quran.mobile.collection

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.SuraAyah
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class HifzEntryDaoTest {
  private lateinit var dao: HifzEntryDao

  @Before
  fun setUp() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    CollectionsDatabase.Schema.create(driver)
    dao = HifzEntryDao(CollectionsDatabase(driver))
  }

  @Test
  fun `add, query by page, review, mark learning, and delete entries`() = runTest {
    val t0 = 1_700_000_000_000L
    val surahId = dao.addEntry(
      title = "Al-Mulk",
      targetType = HifzTargetType.SURAH,
      start = SuraAyah(67, 1),
      end = SuraAyah(67, 30),
      startPage = 562,
      endPage = 564,
      status = HifzPageStatus.LEARNING,
      note = "First 10 ayahs solid",
      nowMillis = t0
    )
    val ayahId = dao.addEntry(
      title = "Ayat al-Kursi",
      targetType = HifzTargetType.AYAH_RANGE,
      start = SuraAyah(2, 255),
      end = SuraAyah(2, 257),
      startPage = 42,
      endPage = 42,
      status = HifzPageStatus.MEMORIZED,
      nowMillis = t0 + 1000L
    )

    val all = dao.entries()
    assertThat(all).hasSize(2)
    assertThat(all.map { it.id }).containsExactly(ayahId, surahId).inOrder()

    val covering563 = dao.entriesCoveringPageFlow(563).first()
    assertThat(covering563.map { it.id }).containsExactly(surahId)

    dao.logReview(surahId, strength = 3, nowMillis = t0 + 2000L)
    val reviewed = dao.entry(surahId)!!
    assertThat(reviewed.status).isEqualTo(HifzPageStatus.MEMORIZED)
    assertThat(reviewed.strength).isEqualTo(3)
    assertThat(reviewed.reviewCount).isEqualTo(1)
    assertThat(reviewed.nextReviewAt).isEqualTo(t0 + 2000L + TimeUnit.DAYS.toMillis(7))

    dao.markLearning(surahId)
    val learningAgain = dao.entry(surahId)!!
    assertThat(learningAgain.status).isEqualTo(HifzPageStatus.LEARNING)
    assertThat(learningAgain.nextReviewAt).isEqualTo(0L)

    dao.updateDetails(surahId, "Surah Al-Mulk", "Daily night review")
    val edited = dao.entry(surahId)!!
    assertThat(edited.title).isEqualTo("Surah Al-Mulk")
    assertThat(edited.note).isEqualTo("Daily night review")

    dao.deleteEntry(ayahId)
    assertThat(dao.entries().map { it.id }).containsExactly(surahId)
  }

  @Test
  fun `add and query juz target entry`() = runTest {
    val juzId = dao.addEntry(
      title = "Juz 30",
      targetType = HifzTargetType.JUZ,
      start = SuraAyah(78, 1),
      end = SuraAyah(114, 6),
      startPage = 582,
      endPage = 604,
      status = HifzPageStatus.LEARNING
    )

    val loaded = dao.entry(juzId)!!
    assertThat(loaded.targetType).isEqualTo(HifzTargetType.JUZ)
    assertThat(loaded.start).isEqualTo(SuraAyah(78, 1))
    assertThat(loaded.end).isEqualTo(SuraAyah(114, 6))
    assertThat(loaded.startPage).isEqualTo(582)
    assertThat(loaded.endPage).isEqualTo(604)

    val covering600 = dao.entriesCoveringPageFlow(600).first()
    assertThat(covering600.map { it.id }).containsExactly(juzId)
  }
}
