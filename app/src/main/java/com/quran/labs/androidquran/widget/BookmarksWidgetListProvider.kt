package com.quran.labs.androidquran.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.RemoteViewsService.RemoteViewsFactory
import androidx.core.content.ContextCompat
import com.quran.data.dao.BookmarkSortOrder
import com.quran.data.dao.BookmarksDao
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.model.bookmark.LegacyBookmarksMigrator
import com.quran.labs.androidquran.ui.PagerActivity
import com.quran.labs.androidquran.ui.helpers.QuranRow
import com.quran.labs.androidquran.ui.helpers.QuranRowFactory
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.model.AyahCollection
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.runBlocking

/**
 * [RemoteViewsFactory] implementation responsible for providing Mengaji's Collections and Bookmarks
 * to be displayed in [BookmarksWidget].
 */
class BookmarksWidgetListProvider(private val context: Context) : RemoteViewsFactory {

  private var widgetItems: List<WidgetItem> = emptyList()

  @Inject
  lateinit var quranRowFactoryProvider: () -> QuranRowFactory

  @Inject
  lateinit var bookmarksDao: BookmarksDao

  @Inject
  lateinit var collectionDao: AyahCollectionDao

  @Inject
  lateinit var legacyBookmarksMigrator: LegacyBookmarksMigrator

  init {
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
    populateListItem()
  }

  private fun populateListItem() {
    val appContext = context.applicationContext
    val (collections, bookmarksList) = runBlocking {
      legacyBookmarksMigrator.migrateIfNeeded()
      val cols = collectionDao.collections().filter { it.entryCount > 0 }
      val bms = bookmarksDao.bookmarks(BookmarkSortOrder.SORT_LOCATION)
      cols to bms
    }
    val quranRowFactory = quranRowFactoryProvider()
    val items = ArrayList<WidgetItem>(collections.size + bookmarksList.size)
    collections.forEach { items.add(WidgetItem.CollectionItem(it)) }
    bookmarksList.forEach { items.add(WidgetItem.BookmarkItem(quranRowFactory.fromBookmark(appContext, it))) }
    widgetItems = items
  }

  override fun onCreate() = Unit
  override fun onDestroy() = Unit

  override fun onDataSetChanged() {
    populateListItem()
  }

  override fun getCount() = widgetItems.size

  override fun getItemId(position: Int) = position.toLong()

  override fun hasStableIds() = false

  override fun getViewAt(position: Int): RemoteViews {
    val remoteView = RemoteViews(context.packageName, R.layout.bookmarks_widget_list_row)
    when (val item = widgetItems[position]) {
      is WidgetItem.CollectionItem -> {
        val collection = item.collection
        remoteView.setTextViewText(R.id.sura_title, collection.name)
        val countLabel = context.resources.getQuantityString(
          R.plurals.collection_entry_count,
          collection.entryCount,
          collection.entryCount
        )
        val meta = if (collection.note.isNotBlank()) {
          "$countLabel · ${collection.note}"
        } else {
          countLabel
        }
        remoteView.setTextViewText(R.id.sura_meta_data, meta)
        remoteView.setImageViewResource(R.id.widget_favorite_icon, R.drawable.ic_collection_24)
        val tint = ContextCompat.getColor(context, R.color.accent_navy_gold)
        remoteView.setInt(R.id.widget_favorite_icon, "setColorFilter", tint)
        val fillInIntent = Intent().apply {
          putExtra(QuranDataActivity.EXTRA_COLLECTION_ID, collection.id)
        }
        remoteView.setOnClickFillInIntent(R.id.widget_item, fillInIntent)
      }

      is WidgetItem.BookmarkItem -> {
        val row = item.row
        remoteView.setTextViewText(R.id.sura_title, row.text)
        remoteView.setTextViewText(R.id.sura_meta_data, row.metadata)
        remoteView.setImageViewResource(R.id.widget_favorite_icon, row.imageResource)
        if (row.imageFilterColorResource == null) {
          // If a color filter isn't set, then sometimes the color filter of bookmarks can crossover into each other
          remoteView.setInt(R.id.widget_favorite_icon, "setColorFilter", Color.WHITE)
        } else {
          val imageFilterColor = ContextCompat.getColor(context, row.imageFilterColorResource)
          remoteView.setInt(R.id.widget_favorite_icon, "setColorFilter", imageFilterColor)
        }
        val fillInIntent = Intent().apply {
          putExtras(Bundle().apply {
            putInt("page", row.bookmark.page)
            putExtra(PagerActivity.EXTRA_HIGHLIGHT_SURA, row.bookmark.sura)
            putExtra(PagerActivity.EXTRA_HIGHLIGHT_AYAH, row.bookmark.ayah)
          })
        }
        remoteView.setOnClickFillInIntent(R.id.widget_item, fillInIntent)
      }
    }
    return remoteView
  }

  override fun getLoadingView() = null

  override fun getViewTypeCount() = 1

  private sealed interface WidgetItem {
    data class CollectionItem(val collection: AyahCollection) : WidgetItem
    data class BookmarkItem(val row: QuranRow) : WidgetItem
  }
}
