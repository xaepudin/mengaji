package com.quran.labs.androidquran.model.collection

import android.content.Context
import com.quran.data.core.QuranInfo
import com.quran.data.dao.BookmarkSortOrder
import com.quran.data.dao.BookmarksDao
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.common.ui.core.HighlightColors
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.ui.collection.collectionRangeLabel
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.bookmark.model.HighlightsDaoImpl
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.di.qualifier.ApplicationContext
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * One-time idempotent migration that imports any legacy upstream Tags and Highlights into
 * Mengaji's unified [AyahCollectionDao] so no existing user data is lost when simplifying the
 * Saved tab.
 */
@SingleIn(AppScope::class)
@Inject
class UnifiedCollectionMigrator(
  @param:ApplicationContext private val appContext: Context,
  private val bookmarksDao: BookmarksDao,
  private val legacyHighlightsDao: HighlightsDaoImpl,
  private val collectionDao: AyahCollectionDao,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  private val quranSettings: QuranSettings
) {
  private val mutex = Mutex()

  suspend fun migrateIfNeeded() {
    if (quranSettings.hasMigratedUnifiedCollections()) return
    mutex.withLock {
      if (quranSettings.hasMigratedUnifiedCollections()) return
      try {
        withContext(Dispatchers.IO) {
          migrateLegacyHighlights()
          migrateLegacyTags()
        }
        quranSettings.setMigratedUnifiedCollections(true)
      } catch (e: Exception) {
        Timber.w(e, "Unable to complete unified collection migration")
      }
    }
  }

  private suspend fun migrateLegacyHighlights() {
    val highlights = legacyHighlightsDao.highlightsFlow().first()
    if (highlights.isEmpty()) return
    for (highlight in highlights.sortedWith(compareBy({ it.suraAyah.sura }, { it.suraAyah.ayah }))) {
      val defaultName = appContext.getString(HighlightColors[highlight.color].nameResourceId)
      collectionDao.setAyahHighlight(
        ayah = highlight.suraAyah,
        color = highlight.color,
        defaultCollectionName = defaultName,
        entryLabel = { start, end ->
          collectionRangeLabel(appContext, quranDisplayData, start, end)
        },
        quranInfo = quranInfo
      )
    }
  }

  private suspend fun migrateLegacyTags() {
    val tags = bookmarksDao.tags().filterNot { it.isSystem }
    if (tags.isEmpty()) return
    val bookmarks = bookmarksDao.bookmarks(BookmarkSortOrder.SORT_LOCATION)
      .filterNot { it.isPageBookmark() }
    if (bookmarks.isEmpty()) return

    val existingByName = collectionDao.collections()
      .associateBy { it.name }
      .toMutableMap()

    for (tag in tags) {
      val taggedAyahs = bookmarks.filter { bookmark ->
        bookmark.tags.contains(tag.id) && bookmark.sura != null && bookmark.ayah != null
      }
      if (taggedAyahs.isEmpty()) continue

      val tagName = tag.name.trim()
      if (tagName.isEmpty()) continue

      val collectionId = existingByName[tagName]?.id ?: collectionDao.createCollection(tagName)
        .also { createdId ->
          existingByName[tagName] = com.quran.mobile.collection.model.AyahCollection(
            id = createdId,
            name = tagName,
            entryCount = 0
          )
        }
      val existingEntries = collectionDao.entries(collectionId)
      for (bookmark in taggedAyahs) {
        val sura = bookmark.sura ?: continue
        val ayah = bookmark.ayah ?: continue
        val target = SuraAyah(sura, ayah)
        if (existingEntries.any { target >= it.start && target <= it.end }) continue
        val label = collectionRangeLabel(appContext, quranDisplayData, target, target)
        collectionDao.addEntry(collectionId, label, target, target)
      }
    }
  }
}
