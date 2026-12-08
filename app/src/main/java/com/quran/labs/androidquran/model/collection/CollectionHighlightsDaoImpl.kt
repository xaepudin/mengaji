package com.quran.labs.androidquran.model.collection

import android.content.Context
import com.quran.data.core.QuranInfo
import com.quran.data.dao.HighlightsDao
import com.quran.data.di.AppCoroutineScope
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.Highlight
import com.quran.data.model.highlight.HighlightColor
import com.quran.labs.androidquran.common.ui.core.HighlightColors
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.ui.collection.collectionRangeLabel
import com.quran.mobile.bookmark.model.HighlightsDaoImpl
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.di.qualifier.ApplicationContext
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Instant

/**
 * Unifies mushaf ayah highlights with [AyahCollectionDao]: any collection with a [HighlightColor]
 * and `showOnPage = true` renders its ayahs (including multi-ayah ranges) as mushaf highlights,
 * and tapping a highlight swatch in the ayah menu saves directly into that color's collection.
 */
@SingleIn(AppScope::class)
@ContributesBinding(
  AppScope::class,
  replaces = [HighlightsDaoImpl::class]
)
@Inject
class CollectionHighlightsDaoImpl(
  @param:ApplicationContext private val appContext: Context,
  private val collectionDao: AyahCollectionDao,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  appCoroutineScope: AppCoroutineScope
) : HighlightsDao {

  private val highlightsState: StateFlow<List<Highlight>> =
    collectionDao.highlightedEntriesFlow()
      .map { entries ->
        val byAyah = LinkedHashMap<SuraAyah, Highlight>()
        for (item in entries) {
          val entry = item.entry
          val timestamp = Instant.fromEpochMilliseconds(item.createdAtMillis)
          var current: SuraAyah? = entry.start
          while (current != null && current <= entry.end) {
            byAyah[current] = Highlight(
              suraAyah = current,
              color = item.color,
              timestamp = timestamp
            )
            current = if (current == entry.end) null else current.next(quranInfo)
          }
        }
        byAyah.values.toList()
      }
      .stateIn(appCoroutineScope, SharingStarted.Eagerly, emptyList())

  override fun highlightsFlow(): Flow<List<Highlight>> = highlightsState

  override fun highlightsFlow(currentAyah: SuraAyah): Flow<Highlight?> {
    return highlightsState.map { highlights ->
      highlights.firstOrNull { it.suraAyah == currentAyah }
    }
  }

  override suspend fun setHighlight(ayah: SuraAyah, color: HighlightColor) {
    val defaultName = appContext.getString(HighlightColors[color].nameResourceId)
    collectionDao.setAyahHighlight(
      ayah = ayah,
      color = color,
      defaultCollectionName = defaultName,
      entryLabel = { start, end ->
        collectionRangeLabel(appContext, quranDisplayData, start, end)
      },
      quranInfo = quranInfo
    )
  }

  override suspend fun clearHighlight(ayah: SuraAyah) {
    collectionDao.clearAyahHighlight(
      ayah = ayah,
      entryLabel = { start, end ->
        collectionRangeLabel(appContext, quranDisplayData, start, end)
      },
      quranInfo = quranInfo
    )
  }
}
