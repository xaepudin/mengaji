package com.quran.mobile.collection

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.SuraAyah
import com.quran.mobile.collection.model.AyahNote
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Properties

class AyahNoteDaoTest {
  private lateinit var driver: JdbcSqliteDriver
  private lateinit var dao: AyahNoteDao

  @Before
  fun setUp() {
    driver = JdbcSqliteDriver(
      JdbcSqliteDriver.IN_MEMORY,
      Properties(),
      CollectionsDatabase.Schema
    )
    dao = AyahNoteDao(CollectionsDatabase(driver))
  }

  @After
  fun tearDown() {
    driver.close()
  }

  @Test
  fun `adds updates queries by ayah range and deletes notes`() = runTest {
    val id = dao.addNote(
      start = SuraAyah(2, 255),
      end = SuraAyah(2, 257),
      title = "Ayat al-Kursi",
      body = "Reflection on Al-Hayy Al-Qayyum",
      nowMillis = 1000L
    )

    assertThat(dao.notes()).hasSize(1)
    assertThat(dao.notesForAyah(2, 256).map { it.id }).containsExactly(id)
    assertThat(dao.notesForAyah(2, 254)).isEmpty()

    dao.updateNote(id, "Ayat al-Kursi (Updated)", "Updated reflection", nowMillis = 2000L)
    val updated = dao.notes().single()
    assertThat(updated.title).isEqualTo("Ayat al-Kursi (Updated)")
    assertThat(updated.body).isEqualTo("Updated reflection")
    assertThat(updated.updatedAt).isEqualTo(2000L)

    dao.deleteNote(id)
    assertThat(dao.notes()).isEmpty()
  }

  @Test
  fun `importNotes is idempotent and skips duplicates`() = runTest {
    val sample = listOf(
      AyahNote(0L, 1, 1, 1, 1, "Opening", "Start with Bismillah", 100L, 100L),
      AyahNote(0L, 2, 58, 2, 58, "Mutashabihat", "Baqarah uses fa-kulu", 200L, 200L)
    )

    dao.importNotes(sample)
    assertThat(dao.notes()).hasSize(2)

    // Importing the exact same list again must not duplicate rows
    dao.importNotes(sample)
    assertThat(dao.notes()).hasSize(2)
  }
}
