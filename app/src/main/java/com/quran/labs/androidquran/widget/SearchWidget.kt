package com.quran.labs.androidquran.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ShortcutsActivity
import com.quran.labs.androidquran.ayahsearch.AyahSearchActivity

/**
 * Widget that displays quick-launch buttons for Mengaji's core actions:
 * - opening the app
 * - unified phonetic & translation search
 * - jumping to the most recent page
 * - jumping directly into Hifz mode
 * - opening Collections
 */
class SearchWidget : AppWidgetProvider() {

  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    for (appWidgetId in appWidgetIds) {
      val widget = RemoteViews(context.packageName, R.layout.search_widget)

      widget.setOnClickPendingIntent(
        R.id.search_widget_icon_button,
        pendingActivity(context, 1, Intent(context, QuranDataActivity::class.java))
      )

      widget.setOnClickPendingIntent(
        R.id.search_widget_btn_search,
        pendingActivity(context, 2, Intent(context, AyahSearchActivity::class.java))
      )

      widget.setOnClickPendingIntent(
        R.id.search_widget_btn_go_to_quran,
        pendingActivity(
          context,
          3,
          Intent(context, QuranDataActivity::class.java).apply {
            action = ShortcutsActivity.ACTION_JUMP_TO_LATEST
          }
        )
      )

      widget.setInt(R.id.search_widget_btn_hifz, "setColorFilter", Color.WHITE)
      widget.setOnClickPendingIntent(
        R.id.search_widget_btn_hifz,
        pendingActivity(
          context,
          4,
          Intent(context, QuranDataActivity::class.java).apply {
            action = ShortcutsActivity.ACTION_HIFZ_MODE
          }
        )
      )

      widget.setInt(R.id.search_widget_btn_collections, "setColorFilter", Color.WHITE)
      widget.setOnClickPendingIntent(
        R.id.search_widget_btn_collections,
        pendingActivity(
          context,
          5,
          Intent(context, QuranDataActivity::class.java).apply {
            action = ShortcutsActivity.ACTION_COLLECTIONS
          }
        )
      )

      appWidgetManager.updateAppWidget(appWidgetId, widget)
    }
    super.onUpdate(context, appWidgetManager, appWidgetIds)
  }

  private fun pendingActivity(context: Context, requestCode: Int, intent: Intent): PendingIntent {
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }
}
