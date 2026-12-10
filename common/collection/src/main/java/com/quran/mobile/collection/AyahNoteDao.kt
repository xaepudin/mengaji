package com.quran.mobile.collection

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.mobile.collection.model.AyahNote
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Local persistence for personal Ayah Notes / Tadabbur Journal entries.
 */
@SingleIn(AppScope::class)
class AyahNoteDao @Inject constructor(
  private val database: CollectionsDatabase
) {
  private val queries
    get() = database.ayahNoteQueries

  fun notesFlow(): Flow<List<AyahNote>> {
    return queries.allNotes()
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  fun noteCountFlow(): Flow<Int> {
    return queries.noteCount()
      .asFlow()
      .mapToOne(Dispatchers.IO)
      .map { it.toInt() }
      .distinctUntilChanged()
  }

  fun notesForAyahFlow(sura: Int, ayah: Int): Flow<List<AyahNote>> {
    return queries.notesForAyah(sura.toLong(), ayah.toLong())
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  suspend fun notes(): List<AyahNote> = withContext(Dispatchers.IO) {
    queries.allNotes().executeAsList().map { it.toModel() }
  }

  suspend fun notesForAyah(sura: Int, ayah: Int): List<AyahNote> = withContext(Dispatchers.IO) {
    queries.notesForAyah(sura.toLong(), ayah.toLong()).executeAsList().map { it.toModel() }
  }

  suspend fun addNote(
    start: SuraAyah,
    end: SuraAyah,
    title: String = "",
    body: String,
    nowMillis: Long = System.currentTimeMillis()
  ): Long = withContext(Dispatchers.IO) {
    val cleanTitle = title.trim()
    val cleanBody = body.trim()
    val orderedStart = minOf(start, end)
    val orderedEnd = maxOf(start, end)
    queries.transactionWithResult {
      queries.insertNote(
        start_sura = orderedStart.sura.toLong(),
        start_ayah = orderedStart.ayah.toLong(),
        end_sura = orderedEnd.sura.toLong(),
        end_ayah = orderedEnd.ayah.toLong(),
        title = cleanTitle,
        body = cleanBody,
        created_at = nowMillis,
        updated_at = nowMillis
      )
      queries.lastInsertedNoteId().executeAsOne()
    }
  }

  suspend fun updateNote(
    id: Long,
    title: String,
    body: String,
    nowMillis: Long = System.currentTimeMillis()
  ) = withContext(Dispatchers.IO) {
    queries.updateNote(
      title = title.trim(),
      body = body.trim(),
      updated_at = nowMillis,
      _id = id
    )
  }

  suspend fun deleteNote(id: Long) = withContext(Dispatchers.IO) {
    queries.deleteNote(id)
  }

  /**
   * Idempotently imports notes from a backup, skipping exact duplicates on range + title + body.
   */
  suspend fun importNotes(notes: List<AyahNote>) = withContext(Dispatchers.IO) {
    if (notes.isEmpty()) return@withContext
    queries.transaction {
      val existing = queries.allNotes().executeAsList()
        .mapTo(mutableSetOf()) { row ->
          NoteSignature(
            startSura = row.start_sura.toInt(),
            startAyah = row.start_ayah.toInt(),
            endSura = row.end_sura.toInt(),
            endAyah = row.end_ayah.toInt(),
            title = row.title.trim(),
            body = row.body.trim()
          )
        }
      val now = System.currentTimeMillis()
      for (note in notes) {
        val cleanTitle = note.title.trim()
        val cleanBody = note.body.trim()
        if (cleanBody.isEmpty()) continue
        if (note.startSura !in 1..114 || note.endSura !in 1..114 ||
          note.startAyah < 1 || note.endAyah < 1
        ) {
          continue
        }
        val orderedStart = minOf(note.start, note.end)
        val orderedEnd = maxOf(note.start, note.end)
        val sig = NoteSignature(
          startSura = orderedStart.sura,
          startAyah = orderedStart.ayah,
          endSura = orderedEnd.sura,
          endAyah = orderedEnd.ayah,
          title = cleanTitle,
          body = cleanBody
        )
        if (existing.add(sig)) {
          val created = if (note.createdAt > 0L) note.createdAt else now
          val updated = if (note.updatedAt > 0L) note.updatedAt else created
          queries.insertNote(
            start_sura = orderedStart.sura.toLong(),
            start_ayah = orderedStart.ayah.toLong(),
            end_sura = orderedEnd.sura.toLong(),
            end_ayah = orderedEnd.ayah.toLong(),
            title = cleanTitle,
            body = cleanBody,
            created_at = created,
            updated_at = updated
          )
        }
      }
    }
  }

  private data class NoteSignature(
    val startSura: Int,
    val startAyah: Int,
    val endSura: Int,
    val endAyah: Int,
    val title: String,
    val body: String
  )

  private fun Ayah_notes.toModel(): AyahNote = AyahNote(
    id = _id,
    startSura = start_sura.toInt(),
    startAyah = start_ayah.toInt(),
    endSura = end_sura.toInt(),
    endAyah = end_ayah.toInt(),
    title = title,
    body = body,
    createdAt = created_at,
    updatedAt = updated_at
  )
}
