package com.quran.mobile.collection

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.quran.data.core.QuranInfo
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightColor
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
import com.quran.mobile.collection.model.HighlightedCollectionEntry
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Local persistence for user-created ayah collections (unifying named lists, tags, and colored
 * mushaf highlights).
 *
 * Entries are ordered by their [AyahCollectionEntry.position]. New entries are appended at the
 * end; drag-and-drop reordering rewrites the positions for the whole collection.
 */
@SingleIn(AppScope::class)
class AyahCollectionDao @Inject constructor(
  private val database: CollectionsDatabase
) {
  private val queries
    get() = database.collectionQueries

  fun collectionsFlow(): Flow<List<AyahCollection>> {
    return queries.allCollections()
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  fun collectionFlow(collectionId: Long): Flow<AyahCollection?> {
    return queries.collectionById(collectionId)
      .asFlow()
      .mapToOneOrNull(Dispatchers.IO)
      .map { row -> row?.toModel() }
      .distinctUntilChanged()
  }

  fun entriesFlow(collectionId: Long): Flow<List<AyahCollectionEntry>> {
    return queries.entriesForCollection(collectionId)
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.map { it.toModel() } }
      .distinctUntilChanged()
  }

  fun highlightedEntriesFlow(): Flow<List<HighlightedCollectionEntry>> {
    return queries.highlightedEntries()
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { rows -> rows.mapNotNull { it.toHighlightedModel() } }
      .distinctUntilChanged()
  }

  /** Emits the set of collection IDs that already contain at least one entry covering [ayah]. */
  fun collectionIdsContainingFlow(ayah: SuraAyah): Flow<Set<Long>> {
    return queries.collectionIdsContainingAyah(
      sura = ayah.sura.toLong(),
      ayah = ayah.ayah.toLong()
    )
      .asFlow()
      .mapToList(Dispatchers.IO)
      .map { it.toSet() }
      .distinctUntilChanged()
  }

  suspend fun collectionIdsContaining(ayah: SuraAyah): Set<Long> = withContext(Dispatchers.IO) {
    queries.collectionIdsContainingAyah(
      sura = ayah.sura.toLong(),
      ayah = ayah.ayah.toLong()
    ).executeAsList().toSet()
  }

  suspend fun collections(): List<AyahCollection> = withContext(Dispatchers.IO) {
    queries.allCollections().executeAsList().map { it.toModel() }
  }

  suspend fun collection(collectionId: Long): AyahCollection? = withContext(Dispatchers.IO) {
    queries.collectionById(collectionId).executeAsOneOrNull()?.toModel()
  }

  suspend fun collectionByColor(color: HighlightColor): AyahCollection? =
    withContext(Dispatchers.IO) {
      queries.collectionByColor(color.name).executeAsOneOrNull()?.toModel()
    }

  suspend fun entries(collectionId: Long): List<AyahCollectionEntry> =
    withContext(Dispatchers.IO) {
      queries.entriesForCollection(collectionId).executeAsList().map { it.toModel() }
    }

  suspend fun createCollection(
    name: String,
    note: String = "",
    color: HighlightColor? = null,
    showOnPage: Boolean = color != null
  ): Long = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val effectiveShowOnPage = if (color != null && showOnPage) 1L else 0L
    queries.transactionWithResult {
      queries.insertCollection(
        name = name,
        note = note,
        color = color?.name.orEmpty(),
        show_on_page = effectiveShowOnPage,
        created_at = now,
        updated_at = now
      )
      queries.lastInsertRowId().executeAsOne()
    }
  }

  suspend fun renameCollection(collectionId: Long, name: String) = withContext(Dispatchers.IO) {
    queries.renameCollection(name = name, updated_at = System.currentTimeMillis(), _id = collectionId)
  }

  suspend fun updateCollection(
    collectionId: Long,
    name: String,
    note: String,
    color: HighlightColor? = null,
    showOnPage: Boolean = color != null
  ) = withContext(Dispatchers.IO) {
    val effectiveShowOnPage = if (color != null && showOnPage) 1L else 0L
    queries.updateCollection(
      name = name,
      note = note,
      color = color?.name.orEmpty(),
      show_on_page = effectiveShowOnPage,
      updated_at = System.currentTimeMillis(),
      _id = collectionId
    )
  }

  suspend fun deleteCollection(collectionId: Long) = withContext(Dispatchers.IO) {
    queries.transaction {
      queries.deleteEntriesForCollection(collectionId)
      queries.deleteCollection(collectionId)
    }
  }

  suspend fun addEntry(
    collectionId: Long,
    name: String,
    start: SuraAyah,
    end: SuraAyah,
    note: String = ""
  ): Long = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    queries.transactionWithResult {
      val position = queries.nextEntryPosition(collectionId).executeAsOne()
      queries.insertEntry(
        collection_id = collectionId,
        name = name,
        note = note,
        start_sura = start.sura.toLong(),
        start_ayah = start.ayah.toLong(),
        end_sura = end.sura.toLong(),
        end_ayah = end.ayah.toLong(),
        position = position,
        created_at = now
      )
      queries.lastInsertRowId().executeAsOne()
    }
  }

  /**
   * Re-inserts a previously deleted entry at its original [position] (used for swipe-to-delete
   * undo), shifting subsequent positions down by 1 in a single transaction.
   */
  suspend fun restoreEntry(
    collectionId: Long,
    name: String,
    start: SuraAyah,
    end: SuraAyah,
    position: Int,
    note: String = ""
  ): Long = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val targetPos = position.coerceAtLeast(0).toLong()
    queries.transactionWithResult {
      queries.shiftPositionsFrom(collection_id = collectionId, position = targetPos)
      queries.insertEntry(
        collection_id = collectionId,
        name = name,
        note = note,
        start_sura = start.sura.toLong(),
        start_ayah = start.ayah.toLong(),
        end_sura = end.sura.toLong(),
        end_ayah = end.ayah.toLong(),
        position = targetPos,
        created_at = now
      )
      queries.lastInsertRowId().executeAsOne()
    }
  }

  suspend fun renameEntry(entryId: Long, name: String) = withContext(Dispatchers.IO) {
    queries.renameEntry(name = name, _id = entryId)
  }

  suspend fun updateEntryDetails(entryId: Long, name: String, note: String) =
    withContext(Dispatchers.IO) {
      queries.updateEntryDetails(name = name, note = note, _id = entryId)
    }

  suspend fun updateEntryRange(
    entryId: Long,
    name: String,
    start: SuraAyah,
    end: SuraAyah,
    note: String = ""
  ) = withContext(Dispatchers.IO) {
    queries.updateEntryRange(
      name = name,
      note = note,
      start_sura = start.sura.toLong(),
      start_ayah = start.ayah.toLong(),
      end_sura = end.sura.toLong(),
      end_ayah = end.ayah.toLong(),
      _id = entryId
    )
  }

  suspend fun deleteEntry(entryId: Long) = withContext(Dispatchers.IO) {
    queries.deleteEntry(entryId)
  }

  suspend fun reorderEntries(orderedEntryIds: List<Long>) =
    withContext(Dispatchers.IO) {
      queries.transaction {
        orderedEntryIds.forEachIndexed { index, entryId ->
          queries.updateEntryPosition(position = index.toLong(), _id = entryId)
        }
      }
    }

  /**
   * Highlights [ayah] with [color] by placing it into the matching colored collection (creating it
   * if needed, and extending an adjacent range when highlighting consecutive ayahs). Removes [ayah]
   * from any other mushaf-highlighted collection so the highlight color moves cleanly.
   */
  suspend fun setAyahHighlight(
    ayah: SuraAyah,
    color: HighlightColor,
    defaultCollectionName: String,
    entryLabel: (SuraAyah, SuraAyah) -> String,
    quranInfo: QuranInfo
  ) = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    queries.transaction {
      val existingTarget = queries.collectionByColor(color.name).executeAsOneOrNull()
      val targetCollectionId = if (existingTarget != null) {
        if (existingTarget.show_on_page == 0L) {
          queries.updateCollection(
            name = existingTarget.name,
            note = existingTarget.note,
            color = color.name,
            show_on_page = 1L,
            updated_at = now,
            _id = existingTarget._id
          )
        }
        existingTarget._id
      } else {
        queries.insertCollection(
          name = defaultCollectionName,
          note = "",
          color = color.name,
          show_on_page = 1L,
          created_at = now,
          updated_at = now
        )
        queries.lastInsertRowId().executeAsOne()
      }

      // Remove from any other mushaf-highlighted collections
      removeAyahFromHighlightedCollectionsLocked(
        ayah = ayah,
        excludeCollectionId = targetCollectionId,
        entryLabel = entryLabel,
        quranInfo = quranInfo
      )

      val targetEntries = queries.entriesForCollection(targetCollectionId)
        .executeAsList()
        .map { it.toModel() }

      if (targetEntries.any { ayah >= it.start && ayah <= it.end }) {
        return@transaction
      }

      // If the last entry in this color collection ends right before [ayah] and has no custom note,
      // extend it seamlessly so multi-ayah drag highlights stay one clean range.
      val lastEntry = targetEntries.lastOrNull()
      val nextAfterLast = lastEntry?.end?.next(quranInfo)
      if (lastEntry != null &&
        nextAfterLast == ayah &&
        lastEntry.note.isBlank() &&
        lastEntry.name == entryLabel(lastEntry.start, lastEntry.end)
      ) {
        val newName = entryLabel(lastEntry.start, ayah)
        queries.updateEntryRange(
          name = newName,
          note = lastEntry.note,
          start_sura = lastEntry.startSura.toLong(),
          start_ayah = lastEntry.startAyah.toLong(),
          end_sura = ayah.sura.toLong(),
          end_ayah = ayah.ayah.toLong(),
          _id = lastEntry.id
        )
      } else {
        val position = queries.nextEntryPosition(targetCollectionId).executeAsOne()
        queries.insertEntry(
          collection_id = targetCollectionId,
          name = entryLabel(ayah, ayah),
          note = "",
          start_sura = ayah.sura.toLong(),
          start_ayah = ayah.ayah.toLong(),
          end_sura = ayah.sura.toLong(),
          end_ayah = ayah.ayah.toLong(),
          position = position,
          created_at = now
        )
      }
    }
  }

  /** Clears [ayah] from all mushaf-highlighted collections, splitting multi-ayah ranges if needed. */
  suspend fun clearAyahHighlight(
    ayah: SuraAyah,
    entryLabel: (SuraAyah, SuraAyah) -> String,
    quranInfo: QuranInfo
  ) = withContext(Dispatchers.IO) {
    queries.transaction {
      removeAyahFromHighlightedCollectionsLocked(
        ayah = ayah,
        excludeCollectionId = null,
        entryLabel = entryLabel,
        quranInfo = quranInfo
      )
    }
  }

  private fun removeAyahFromHighlightedCollectionsLocked(
    ayah: SuraAyah,
    excludeCollectionId: Long?,
    entryLabel: (SuraAyah, SuraAyah) -> String,
    quranInfo: QuranInfo
  ) {
    val now = System.currentTimeMillis()
    val highlighted = queries.highlightedEntries().executeAsList().mapNotNull { it.toHighlightedModel() }
    for (item in highlighted) {
      val entry = item.entry
      if (excludeCollectionId != null && entry.collectionId == excludeCollectionId) continue
      if (ayah < entry.start || ayah > entry.end) continue

      val hadDefaultName = entry.name == entryLabel(entry.start, entry.end)
      when {
        entry.start == ayah && entry.end == ayah -> {
          queries.deleteEntry(entry.id)
        }

        entry.start == ayah -> {
          val nextStart = ayah.next(quranInfo)
          if (nextStart == null || nextStart > entry.end) {
            queries.deleteEntry(entry.id)
          } else {
            val newName = if (hadDefaultName) entryLabel(nextStart, entry.end) else entry.name
            queries.updateEntryRange(
              name = newName,
              note = entry.note,
              start_sura = nextStart.sura.toLong(),
              start_ayah = nextStart.ayah.toLong(),
              end_sura = entry.endSura.toLong(),
              end_ayah = entry.endAyah.toLong(),
              _id = entry.id
            )
          }
        }

        entry.end == ayah -> {
          val prevEnd = previousAyah(ayah, quranInfo)
          if (prevEnd == null || prevEnd < entry.start) {
            queries.deleteEntry(entry.id)
          } else {
            val newName = if (hadDefaultName) entryLabel(entry.start, prevEnd) else entry.name
            queries.updateEntryRange(
              name = newName,
              note = entry.note,
              start_sura = entry.startSura.toLong(),
              start_ayah = entry.startAyah.toLong(),
              end_sura = prevEnd.sura.toLong(),
              end_ayah = prevEnd.ayah.toLong(),
              _id = entry.id
            )
          }
        }

        else -> {
          val prevEnd = previousAyah(ayah, quranInfo)
          val nextStart = ayah.next(quranInfo)
          if (prevEnd != null && prevEnd >= entry.start) {
            val firstName = if (hadDefaultName) entryLabel(entry.start, prevEnd) else entry.name
            queries.updateEntryRange(
              name = firstName,
              note = entry.note,
              start_sura = entry.startSura.toLong(),
              start_ayah = entry.startAyah.toLong(),
              end_sura = prevEnd.sura.toLong(),
              end_ayah = prevEnd.ayah.toLong(),
              _id = entry.id
            )
          } else {
            queries.deleteEntry(entry.id)
          }
          if (nextStart != null && nextStart <= entry.end) {
            val nextPos = (entry.position + 1).toLong()
            queries.shiftPositionsFrom(entry.collectionId, nextPos)
            queries.insertEntry(
              collection_id = entry.collectionId,
              name = entryLabel(nextStart, entry.end),
              note = "",
              start_sura = nextStart.sura.toLong(),
              start_ayah = nextStart.ayah.toLong(),
              end_sura = entry.endSura.toLong(),
              end_ayah = entry.endAyah.toLong(),
              position = nextPos,
              created_at = now
            )
          }
        }
      }
    }
  }

  private fun previousAyah(ayah: SuraAyah, quranInfo: QuranInfo): SuraAyah? {
    return when {
      ayah.ayah > 1 -> SuraAyah(ayah.sura, ayah.ayah - 1)
      ayah.sura > 1 -> {
        val prevSura = ayah.sura - 1
        SuraAyah(prevSura, quranInfo.getNumberOfAyahs(prevSura))
      }
      else -> null
    }
  }

  private fun parseColor(raw: String): HighlightColor? {
    if (raw.isBlank()) return null
    return HighlightColor.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
  }

  private fun AllCollections.toModel() = AyahCollection(
    id = _id,
    name = name,
    entryCount = entry_count.toInt(),
    note = note,
    color = parseColor(color),
    showOnPage = show_on_page != 0L
  )

  private fun CollectionById.toModel() = AyahCollection(
    id = _id,
    name = name,
    entryCount = entry_count.toInt(),
    note = note,
    color = parseColor(color),
    showOnPage = show_on_page != 0L
  )

  private fun CollectionByColor.toModel() = AyahCollection(
    id = _id,
    name = name,
    entryCount = entry_count.toInt(),
    note = note,
    color = parseColor(color),
    showOnPage = show_on_page != 0L
  )

  private fun EntriesForCollection.toModel() = AyahCollectionEntry(
    id = _id,
    collectionId = collection_id,
    name = name,
    startSura = start_sura.toInt(),
    startAyah = start_ayah.toInt(),
    endSura = end_sura.toInt(),
    endAyah = end_ayah.toInt(),
    position = position.toInt(),
    note = note
  )

  private fun HighlightedEntries.toHighlightedModel(): HighlightedCollectionEntry? {
    val parsedColor = parseColor(color) ?: return null
    return HighlightedCollectionEntry(
      entry = AyahCollectionEntry(
        id = _id,
        collectionId = collection_id,
        name = name,
        startSura = start_sura.toInt(),
        startAyah = start_ayah.toInt(),
        endSura = end_sura.toInt(),
        endAyah = end_ayah.toInt(),
        position = position.toInt(),
        note = note
      ),
      color = parsedColor,
      createdAtMillis = created_at
    )
  }
}
