package com.quran.labs.androidquran.model.bookmark

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.quran.data.dao.BookmarkSortOrder
import com.quran.data.dao.BookmarksDao
import com.quran.data.dao.ReadingBookmarksDao
import com.quran.data.dao.RecentPagesDao
import com.quran.data.model.SuraAyah
import com.quran.data.model.bookmark.BackupAyahNote
import com.quran.data.model.bookmark.BackupCollection
import com.quran.data.model.bookmark.BackupCollectionEntry
import com.quran.data.model.bookmark.BackupHifzEntry
import com.quran.data.model.bookmark.BackupHifzPage
import com.quran.data.model.bookmark.BackupReadingBookmark
import com.quran.data.model.bookmark.BookmarkData
import com.quran.data.model.highlight.HighlightColor
import com.quran.labs.androidquran.R
import com.quran.mobile.bookmark.importdata.BookmarkBackupImportNormalizer
import com.quran.mobile.bookmark.importdata.MobileSyncImporter
import com.quran.mobile.bookmark.model.ReadingBookmarkPageMapper
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.AyahNoteDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.HifzProgressDao
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahNote
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import com.quran.mobile.collection.model.MemorizedPage
import com.quran.mobile.di.qualifier.ApplicationContext
import dev.zacsweers.metro.Inject
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.runBlocking
import okio.BufferedSource
import okio.buffer
import okio.sink
import java.io.File
import java.io.IOException

class BookmarkImportExportModel @Inject internal constructor(
  @param:ApplicationContext private val appContext: Context,
  private val jsonModel: BookmarkJsonModel,
  private val bookmarksDao: BookmarksDao,
  private val recentPagesDao: RecentPagesDao,
  private val readingBookmarksDao: ReadingBookmarksDao,
  private val pageMapper: ReadingBookmarkPageMapper,
  private val backupImportNormalizer: BookmarkBackupImportNormalizer,
  private val mobileSyncImporter: MobileSyncImporter,
  private val collectionDao: AyahCollectionDao,
  private val hifzProgressDao: HifzProgressDao,
  private val hifzEntryDao: HifzEntryDao,
  private val ayahNoteDao: AyahNoteDao
) {
  fun readBookmarks(source: BufferedSource): Single<BookmarkData> {
    return Single.defer {
      Single.just(jsonModel.fromJson(source))
    }
      .subscribeOn(Schedulers.io())
  }

  fun exportBookmarksObservable(): Single<Uri> {
    return bookmarkDataWithRecentsObservable()
      .flatMap { bookmarkData: BookmarkData ->
        Single.just(
          exportBookmarks(bookmarkData)
        )
      }
      .subscribeOn(Schedulers.io())
  }

  @Throws(IOException::class)
  private fun exportBookmarks(data: BookmarkData): Uri {
    val externalFilesDir = File(appContext.getExternalFilesDir(null), "backups")
    if (externalFilesDir.exists() || externalFilesDir.mkdir()) {
      val file = File(externalFilesDir, FILE_NAME)
      val sink = file.sink().buffer()
      jsonModel.toJson(sink, data)
      sink.close()

      return FileProvider.getUriForFile(
        appContext, appContext.getString(R.string.file_authority), file
      )
    }
    throw IOException("Unable to write to external files directory.")
  }

  fun exportBookmarksCSVObservable(): Single<Uri> {
    return bookmarkDataWithRecentsObservable()
      .flatMap { bookmarkData: BookmarkData ->
        Single.just(
          exportBookmarksCSV(bookmarkData)
        )
      }
      .subscribeOn(Schedulers.io())
  }

  @Throws(IOException::class)
  private fun exportBookmarksCSV(data: BookmarkData): Uri {
    val externalFilesDir = File(appContext.getExternalFilesDir(null), "backups")
    if (externalFilesDir.exists() || externalFilesDir.mkdir()) {
      val file = File(externalFilesDir, "$FILE_NAME.csv")
      val sink = file.sink().buffer()
      jsonModel.toCSV(sink, data)
      sink.close()

      return FileProvider.getUriForFile(
        appContext, appContext.getString(R.string.file_authority), file
      )
    }
    throw IOException("Unable to write to external files directory.")
  }

  private fun bookmarkDataWithRecentsObservable(): Single<BookmarkData> {
    return Single.fromCallable {
      runBlocking {
        val pageType = pageMapper.currentPageType()
        val allTags = bookmarksDao.tags()
        val systemTagIds = allTags.filter { tag -> tag.isSystem }.mapTo(mutableSetOf()) { it.id }
        BookmarkData(
          tags = allTags.filterNot { tag -> tag.isSystem },
          bookmarks = bookmarksDao.bookmarks(BookmarkSortOrder.SORT_DATE_ADDED)
            .filterNot { bookmark -> bookmark.isPageBookmark() }
            // mobile-sync ids are "sura:ayah", but older app versions restore a backup's bookmark
            // ids as numeric keys (this version ignores them), so the backup numbers its bookmarks
            .mapIndexed { index, bookmark ->
              bookmark.copy(id = (index + 1).toString()).withTags(bookmark.tags - systemTagIds)
            },
          recentPages = recentPagesDao.recentPages(),
          readingBookmarks = readingBookmarksDao.readingBookmarks()
            .mapNotNull { bookmark ->
              BackupReadingBookmark.fromReadingBookmark(bookmark) { sura, ayah ->
                pageMapper.suraAyahToPage(sura, ayah, pageType)
              }
            },
          pageType = pageType,
          collections = collectionDao.collections().map { collection ->
            BackupCollection(
              name = collection.name,
              note = collection.note,
              color = collection.color?.name.orEmpty(),
              showOnPage = collection.showOnPage,
              entries = collectionDao.entries(collection.id).map { entry ->
                BackupCollectionEntry(
                  name = entry.name,
                  startSura = entry.startSura,
                  startAyah = entry.startAyah,
                  endSura = entry.endSura,
                  endAyah = entry.endAyah,
                  note = entry.note
                )
              }
            )
          },
          memorizedPages = hifzProgressDao.pages().map { page ->
            BackupHifzPage(
              page = page.page,
              status = page.status.name,
              strength = page.strength,
              reviewCount = page.reviewCount,
              lastReviewedAt = page.lastReviewedAt,
              nextReviewAt = page.nextReviewAt
            )
          },
          hifzEntries = hifzEntryDao.entries().map { entry ->
            BackupHifzEntry(
              title = entry.title,
              targetType = entry.targetType.name,
              startSura = entry.start.sura,
              startAyah = entry.start.ayah,
              endSura = entry.end.sura,
              endAyah = entry.end.ayah,
              startPage = entry.startPage,
              endPage = entry.endPage,
              status = entry.status.name,
              strength = entry.strength,
              reviewCount = entry.reviewCount,
              lastReviewedAt = entry.lastReviewedAt,
              nextReviewAt = entry.nextReviewAt,
              createdAt = entry.createdAt,
              note = entry.note
            )
          },
          ayahNotes = ayahNoteDao.notes().map { note ->
            BackupAyahNote(
              startSura = note.startSura,
              startAyah = note.startAyah,
              endSura = note.endSura,
              endAyah = note.endAyah,
              title = note.title,
              body = note.body,
              createdAt = note.createdAt,
              updatedAt = note.updatedAt
            )
          }
        )
      }
    }.subscribeOn(Schedulers.io())
  }

  fun importBookmarksObservable(data: BookmarkData): Observable<Boolean> {
    return Observable.fromCallable {
      runBlocking {
        importBookmarks(data)
      }
      true
    }.subscribeOn(Schedulers.io()).cache()
  }

  private suspend fun importBookmarks(data: BookmarkData) {
    val importData = backupImportNormalizer.normalize(data)
    if (!importData.isEmpty()) {
      mobileSyncImporter.importData(importData, deleteExisting = false)
    }
    importCollections(data.collections)
    importMemorizedPages(data.memorizedPages)
    importHifzEntries(data.hifzEntries)
    importAyahNotes(data.ayahNotes)
  }

  private suspend fun importAyahNotes(notes: List<BackupAyahNote>) {
    if (notes.isEmpty()) return
    val models = notes.map { item ->
      AyahNote(
        id = 0L,
        startSura = item.startSura,
        startAyah = item.startAyah,
        endSura = item.endSura,
        endAyah = item.endAyah,
        title = item.title,
        body = item.body,
        createdAt = item.createdAt,
        updatedAt = item.updatedAt
      )
    }
    ayahNoteDao.importNotes(models)
  }

  private suspend fun importHifzEntries(entries: List<BackupHifzEntry>) {
    if (entries.isEmpty()) return
    val models = entries.map { item ->
      HifzEntry(
        id = 0L,
        title = item.title,
        targetType = HifzTargetType.fromKey(item.targetType),
        start = SuraAyah(item.startSura, item.startAyah),
        end = SuraAyah(item.endSura, item.endAyah),
        startPage = item.startPage,
        endPage = item.endPage,
        status = HifzPageStatus.fromKey(item.status),
        strength = item.strength,
        reviewCount = item.reviewCount,
        lastReviewedAt = item.lastReviewedAt,
        nextReviewAt = item.nextReviewAt,
        createdAt = item.createdAt,
        note = item.note
      )
    }
    hifzEntryDao.importEntries(models)
  }

  private suspend fun importMemorizedPages(pages: List<BackupHifzPage>) {
    if (pages.isEmpty()) return
    val now = System.currentTimeMillis()
    val models = pages.filter { it.page > 0 }.map { item ->
      MemorizedPage(
        page = item.page,
        status = HifzPageStatus.fromKey(item.status),
        strength = item.strength.coerceIn(1, 3),
        reviewCount = item.reviewCount.coerceAtLeast(0),
        lastReviewedAt = item.lastReviewedAt,
        nextReviewAt = item.nextReviewAt,
        updatedAt = now
      )
    }
    hifzProgressDao.upsertPages(models)
  }

  /**
   * Merges collections by name, skipping entries whose ayah range already exists. Re-importing the
   * same backup is therefore safe.
   */
  private suspend fun importCollections(collections: List<BackupCollection>) {
    if (collections.isEmpty()) {
      return
    }

    val existingCollections = collectionDao.collections()
      .associateBy { collection -> collection.name }
      .toMutableMap()
    for (backupCollection in collections) {
      val name = backupCollection.name.trim()
      if (name.isEmpty()) {
        continue
      }
      val note = backupCollection.note.trim()
      val parsedColor = HighlightColor.entries.firstOrNull {
        it.name.equals(backupCollection.color, ignoreCase = true)
      }
      val showOnPage = parsedColor != null && backupCollection.showOnPage
      val collection = existingCollections[name]?.let { existing ->
        val nextNote = if (existing.note.isBlank() && note.isNotEmpty()) note else existing.note
        val nextColor = existing.color ?: parsedColor
        val nextShowOnPage = if (existing.color == null && parsedColor != null) showOnPage else existing.showOnPage
        if (nextNote != existing.note || nextColor != existing.color || nextShowOnPage != existing.showOnPage) {
          collectionDao.updateCollection(existing.id, existing.name, nextNote, nextColor, nextShowOnPage)
          existing.copy(note = nextNote, color = nextColor, showOnPage = nextShowOnPage)
            .also { existingCollections[name] = it }
        } else {
          existing
        }
      } ?: run {
        val id = collectionDao.createCollection(name, note, parsedColor, showOnPage)
        AyahCollection(
          id = id,
          name = name,
          entryCount = 0,
          note = note,
          color = parsedColor,
          showOnPage = showOnPage
        ).also { created -> existingCollections[name] = created }
      }
      val existingRanges = collectionDao.entries(collection.id)
        .mapTo(mutableSetOf()) { entry ->
          EntryRange(entry.startSura, entry.startAyah, entry.endSura, entry.endAyah)
        }
      for (entry in backupCollection.entries) {
        if (entry.startSura !in 1..114 || entry.endSura !in 1..114 ||
          entry.startAyah < 1 || entry.endAyah < 1
        ) {
          continue
        }
        val range = EntryRange(entry.startSura, entry.startAyah, entry.endSura, entry.endAyah)
        if (existingRanges.add(range)) {
          collectionDao.addEntry(
            collectionId = collection.id,
            name = entry.name,
            start = SuraAyah(entry.startSura, entry.startAyah),
            end = SuraAyah(entry.endSura, entry.endAyah),
            note = entry.note.trim()
          )
        }
      }
    }
  }

  private data class EntryRange(
    val startSura: Int,
    val startAyah: Int,
    val endSura: Int,
    val endAyah: Int
  )

  companion object {
    private const val FILE_NAME = "quran_android.backup"
  }
}
