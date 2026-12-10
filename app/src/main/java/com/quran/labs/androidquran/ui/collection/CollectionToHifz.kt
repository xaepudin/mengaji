package com.quran.labs.androidquran.ui.collection

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.quran.data.core.QuranInfo
import com.quran.labs.androidquran.R
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import kotlinx.coroutines.launch

/**
 * Bridges Ayah Collections to the Hifz tab:
 * - Single collection entries (including cross-surah ranges) are added directly as a Hifz target.
 * - Multi-entry collections (e.g. a multi-surah memorization list) add each entry as its own
 *   individual Hifz target so every passage keeps its exact range and Muraja'ah schedule,
 *   automatically skipping targets that are already in Hifz.
 */
object CollectionToHifz {

  fun toHifzEntry(quranInfo: QuranInfo, entry: AyahCollectionEntry): HifzEntry {
    val orderedStart = minOf(entry.start, entry.end)
    val orderedEnd = maxOf(entry.start, entry.end)
    val startPage = quranInfo.getPageFromSuraAyah(orderedStart.sura, orderedStart.ayah).coerceAtLeast(1)
    val endPage = quranInfo.getPageFromSuraAyah(orderedEnd.sura, orderedEnd.ayah).coerceAtLeast(startPage)
    val isFullSurah = orderedStart.sura == orderedEnd.sura &&
      orderedStart.ayah == 1 &&
      orderedEnd.ayah == quranInfo.getNumberOfAyahs(orderedStart.sura)
    return HifzEntry(
      id = 0L,
      title = entry.name,
      targetType = if (isFullSurah) HifzTargetType.SURAH else HifzTargetType.AYAH_RANGE,
      start = orderedStart,
      end = orderedEnd,
      startPage = startPage,
      endPage = endPage,
      status = HifzPageStatus.LEARNING,
      strength = 2,
      reviewCount = 0,
      lastReviewedAt = 0L,
      nextReviewAt = 0L,
      createdAt = 0L,
      note = entry.note
    )
  }

  fun addEntry(
    activity: FragmentActivity,
    quranInfo: QuranInfo,
    hifzEntryDao: HifzEntryDao,
    entry: AyahCollectionEntry
  ) {
    activity.lifecycleScope.launch {
      val inserted = hifzEntryDao.importEntries(listOf(toHifzEntry(quranInfo, entry)))
      val msg = if (inserted > 0) {
        activity.getString(R.string.hifz_entry_added, entry.name)
      } else {
        activity.getString(R.string.collection_already_in_hifz)
      }
      Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }
  }

  fun addCollection(
    activity: FragmentActivity,
    quranInfo: QuranInfo,
    collectionDao: AyahCollectionDao,
    hifzEntryDao: HifzEntryDao,
    collection: AyahCollection
  ) {
    activity.lifecycleScope.launch {
      val entries = collectionDao.entries(collection.id)
      if (entries.isEmpty()) return@launch
      if (entries.size == 1) {
        addEntry(activity, quranInfo, hifzEntryDao, entries.first())
        return@launch
      }
      AlertDialog.Builder(activity)
        .setTitle(R.string.collection_add_all_to_hifz)
        .setMessage(
          activity.getString(
            R.string.collection_add_all_to_hifz_confirm,
            entries.size,
            collection.name
          )
        )
        .setPositiveButton(R.string.hifz_add_short) { _, _ ->
          activity.lifecycleScope.launch {
            val models = entries.map { toHifzEntry(quranInfo, it) }
            val inserted = hifzEntryDao.importEntries(models)
            val skipped = entries.size - inserted
            val msg = when {
              inserted == 0 -> activity.getString(R.string.collection_already_in_hifz)
              skipped > 0 -> activity.getString(
                R.string.collection_added_to_hifz_partial,
                inserted,
                skipped
              )
              else -> activity.getString(R.string.collection_added_to_hifz_count, inserted)
            }
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
          }
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
    }
  }
}
