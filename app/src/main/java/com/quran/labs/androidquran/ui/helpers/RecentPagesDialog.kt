package com.quran.labs.androidquran.ui.helpers

import android.text.format.DateUtils
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.quran.data.core.QuranInfo
import com.quran.data.dao.RecentPagesDao
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.QuranDisplayData
import kotlinx.coroutines.launch

/**
 * Clean standalone modal for browsing recent reading history outside the Saved/Bookmarks tab.
 */
object RecentPagesDialog {

  fun show(
    activity: FragmentActivity,
    recentPagesDao: RecentPagesDao,
    quranInfo: QuranInfo,
    quranDisplayData: QuranDisplayData,
    onPageSelected: (Int) -> Unit
  ) {
    activity.lifecycleScope.launch {
      val recents = recentPagesDao.recentPages()
      if (activity.isFinishing || activity.isDestroyed) return@launch
      if (recents.isEmpty()) {
        AlertDialog.Builder(activity)
          .setTitle(R.string.recent_pages_title)
          .setMessage(R.string.recent_pages_empty)
          .setPositiveButton(android.R.string.ok, null)
          .show()
        return@launch
      }

      val now = System.currentTimeMillis()
      val labels = recents.map { recent ->
        val suraName = quranDisplayData.getSuraNameFromPage(activity, recent.page, true)
        val juz = quranInfo.getJuzFromPage(recent.page)
        val pageDesc = activity.getString(R.string.page_description, recent.page, juz)
        val tsMillis = recent.timestamp.toEpochMilliseconds()
        val timeText = if (tsMillis > 0L) {
          DateUtils.getRelativeTimeSpanString(
            tsMillis,
            now,
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
          ).toString()
        } else {
          ""
        }
        val subtitle = if (timeText.isNotEmpty()) "$pageDesc · $timeText" else pageDesc
        "$suraName\n$subtitle"
      }.toTypedArray()

      AlertDialog.Builder(activity)
        .setTitle(R.string.recent_pages_title)
        .setItems(labels) { _, which ->
          recents.getOrNull(which)?.let { onPageSelected(it.page) }
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
    }
  }
}
