package com.quran.mobile.collection

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightColor
import com.quran.mobile.collection.model.HifzPageStatus
import java.util.Properties
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

class AyahCollectionDaoTest {

  private lateinit var driver: SqlDriver
  private lateinit var dao: AyahCollectionDao

  @Before
  fun setUp() {
    driver = JdbcSqliteDriver(
      JdbcSqliteDriver.IN_MEMORY,
      Properties(),
      CollectionsDatabase.Schema
    )
    dao = AyahCollectionDao(CollectionsDatabase(driver))
  }

  @After
  fun tearDown() {
    driver.close()
  }

  @Test
  fun `creates a collection and appends entries in order`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Doa-doa")
    dao.addEntry(collectionId, "Pembuka", SuraAyah(1, 1), SuraAyah(1, 7))
    dao.addEntry(collectionId, "Ikhlas", SuraAyah(112, 1), SuraAyah(112, 4))

    val collections = dao.collections()
    assertThat(collections).hasSize(1)
    assertThat(collections.first().name).isEqualTo("Doa-doa")
    assertThat(collections.first().entryCount).isEqualTo(2)

    val entries = dao.entries(collectionId)
    assertThat(entries.map { it.name }).containsExactly("Pembuka", "Ikhlas").inOrder()
    assertThat(entries.map { it.position }).containsExactly(0, 1).inOrder()
    assertThat(entries.first().start).isEqualTo(SuraAyah(1, 1))
    assertThat(entries.first().end).isEqualTo(SuraAyah(1, 7))
  }

  @Test
  fun `reorders entries and persists their new positions`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Doa-doa")
    val pembuka = dao.addEntry(collectionId, "Pembuka", SuraAyah(1, 1), SuraAyah(1, 7))
    val ikhlas = dao.addEntry(collectionId, "Ikhlas", SuraAyah(112, 1), SuraAyah(112, 4))

    dao.reorderEntries(listOf(ikhlas, pembuka))

    val entries = dao.entries(collectionId)
    assertThat(entries.map { it.name }).containsExactly("Ikhlas", "Pembuka").inOrder()
    assertThat(entries.map { it.position }).containsExactly(0, 1).inOrder()
  }

  @Test
  fun `renames and deletes collections and entries`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Doa-doa")
    val entryId = dao.addEntry(collectionId, "Pembuka", SuraAyah(1, 1), SuraAyah(1, 7))

    dao.renameCollection(collectionId, "Doa Harian")
    dao.renameEntry(entryId, "Al-Fatihah")

    assertThat(dao.collection(collectionId)?.name).isEqualTo("Doa Harian")
    assertThat(dao.entries(collectionId).single().name).isEqualTo("Al-Fatihah")

    dao.deleteEntry(entryId)
    assertThat(dao.entries(collectionId)).isEmpty()

    dao.deleteCollection(collectionId)
    assertThat(dao.collections()).isEmpty()
    assertThat(dao.entries(collectionId)).isEmpty()
  }

  @Test
  fun `collection flows emit the current data`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Doa-doa")
    dao.addEntry(collectionId, "Pembuka", SuraAyah(1, 1), SuraAyah(1, 7))

    val collection = dao.collectionFlow(collectionId).first()
    val entries = dao.entriesFlow(collectionId).first()

    assertThat(collection?.name).isEqualTo("Doa-doa")
    assertThat(collection?.entryCount).isEqualTo(1)
    assertThat(entries.map { it.name }).containsExactly("Pembuka")
  }

  @Test
  fun `allCollections reports zero entryCount for empty collections`() = runBlocking<Unit> {
    dao.createCollection("Empty")
    val populated = dao.createCollection("Filled")
    dao.addEntry(populated, "Fatihah", SuraAyah(1, 1), SuraAyah(1, 7))

    val collections = dao.collections()
    assertThat(collections.map { it.name to it.entryCount })
      .containsExactly("Empty" to 0, "Filled" to 1)
      .inOrder()
  }

  @Test
  fun `updates entry range and queries collections containing an ayah`() = runBlocking<Unit> {
    val first = dao.createCollection("First")
    val second = dao.createCollection("Second")
    val entryId = dao.addEntry(first, "Baqarah", SuraAyah(2, 1), SuraAyah(2, 5))
    dao.addEntry(second, "Cross Sura", SuraAyah(1, 5), SuraAyah(2, 10))

    assertThat(dao.collectionIdsContaining(SuraAyah(2, 3))).containsExactly(first, second)
    assertThat(dao.collectionIdsContaining(SuraAyah(1, 6))).containsExactly(second)
    assertThat(dao.collectionIdsContaining(SuraAyah(3, 1))).isEmpty()

    dao.updateEntryRange(entryId, "Baqarah Updated", SuraAyah(2, 10), SuraAyah(2, 20))
    val updated = dao.entries(first).single()
    assertThat(updated.name).isEqualTo("Baqarah Updated")
    assertThat(updated.start).isEqualTo(SuraAyah(2, 10))
    assertThat(updated.end).isEqualTo(SuraAyah(2, 20))
    assertThat(dao.collectionIdsContaining(SuraAyah(2, 3))).containsExactly(second)
  }

  @Test
  fun `restores a deleted entry at its original position`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Wird")
    dao.addEntry(collectionId, "One", SuraAyah(1, 1), SuraAyah(1, 7))
    val twoId = dao.addEntry(collectionId, "Two", SuraAyah(112, 1), SuraAyah(112, 4))
    dao.addEntry(collectionId, "Three", SuraAyah(113, 1), SuraAyah(113, 5))

    dao.deleteEntry(twoId)
    assertThat(dao.entries(collectionId).map { it.name }).containsExactly("One", "Three").inOrder()

    dao.restoreEntry(collectionId, "Two", SuraAyah(112, 1), SuraAyah(112, 4), position = 1)
    assertThat(dao.entries(collectionId).map { it.name })
      .containsExactly("One", "Two", "Three")
      .inOrder()
  }

  @Test
  fun `persists and updates collection and entry notes`() = runBlocking<Unit> {
    val collectionId = dao.createCollection("Morning Wird", note = "Read after Fajr")
    val entryId = dao.addEntry(
      collectionId = collectionId,
      name = "Al-Ikhlas",
      start = SuraAyah(112, 1),
      end = SuraAyah(112, 4),
      note = "Repeat 3x"
    )

    assertThat(dao.collection(collectionId)?.note).isEqualTo("Read after Fajr")
    assertThat(dao.entries(collectionId).single().note).isEqualTo("Repeat 3x")

    dao.updateCollection(collectionId, "Daily Wird", "Morning and evening")
    dao.updateEntryDetails(entryId, "Ikhlas", "Repeat 3x slowly")
    assertThat(dao.collection(collectionId)?.note).isEqualTo("Morning and evening")
    assertThat(dao.entries(collectionId).single().note).isEqualTo("Repeat 3x slowly")

    dao.updateEntryRange(entryId, "Qul", SuraAyah(112, 1), SuraAyah(114, 6), note = "All three")
    val updated = dao.entries(collectionId).single()
    assertThat(updated.note).isEqualTo("All three")

    dao.deleteEntry(entryId)
    dao.restoreEntry(
      collectionId = collectionId,
      name = updated.name,
      start = updated.start,
      end = updated.end,
      position = 0,
      note = updated.note
    )
    assertThat(dao.entries(collectionId).single().note).isEqualTo("All three")
  }

  @Test
  fun `persists collection colors and streams highlighted entries`() = runBlocking<Unit> {
    val yellowId = dao.createCollection("Du'a", color = HighlightColor.YELLOW, showOnPage = true)
    dao.addEntry(yellowId, "Baqarah 201", SuraAyah(2, 201), SuraAyah(2, 201))

    val hiddenBlueId = dao.createCollection("Notes", color = HighlightColor.BLUE, showOnPage = false)
    dao.addEntry(hiddenBlueId, "Baqarah 255", SuraAyah(2, 255), SuraAyah(2, 255))

    val highlighted = dao.highlightedEntriesFlow().first()
    assertThat(highlighted).hasSize(1)
    assertThat(highlighted.single().color).isEqualTo(HighlightColor.YELLOW)
    assertThat(highlighted.single().entry.start).isEqualTo(SuraAyah(2, 201))
    assertThat(dao.collectionByColor(HighlightColor.YELLOW)?.id).isEqualTo(yellowId)
  }

  @Test
  fun `tracks hifz memorized pages and spaced review intervals`() = runBlocking<Unit> {
    val hifzDao = HifzProgressDao(CollectionsDatabase(driver))
    val now = 1_700_000_000_000L

    hifzDao.logReview(page = 1, strength = 3, nowMillis = now)
    val first = hifzDao.page(1)!!
    assertThat(first.status).isEqualTo(HifzPageStatus.MEMORIZED)
    assertThat(first.reviewCount).isEqualTo(1)
    assertThat(first.isDue(now)).isFalse()
    assertThat(first.nextReviewAt).isEqualTo(now + 7L * 24 * 60 * 60 * 1000)

    hifzDao.logReview(page = 1, strength = 1, nowMillis = now)
    val weak = hifzDao.page(1)!!
    assertThat(weak.reviewCount).isEqualTo(2)
    assertThat(weak.nextReviewAt).isEqualTo(now + 1L * 24 * 60 * 60 * 1000)

    hifzDao.markPages(listOf(2, 3, 4), HifzPageStatus.LEARNING, nowMillis = now)
    assertThat(hifzDao.pages()).hasSize(4)

    hifzDao.clearPages(listOf(2, 3))
    assertThat(hifzDao.pages().map { it.page }).containsExactly(1, 4).inOrder()
  }
}
