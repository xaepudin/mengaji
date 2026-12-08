package com.quran.labs.androidquran.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ShortcutsActivity
import com.quran.labs.androidquran.ayahsearch.AyahSearchActivity
import dev.zacsweers.metro.Inject

/**
 * Widget that displays Mengaji's Collections and Bookmarks along with quick-launch actions.
 */
class BookmarksWidget : AppWidgetProvider() {

  @Inject
  lateinit var bookmarksWidgetSubscriber: BookmarksWidgetSubscriber

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray
  ) {
    for (appWidgetId in appWidgetIds) {
      val serviceIntent = Intent(context, BookmarksWidgetService::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
      }

      val widget = RemoteViews(context.packageName, R.layout.bookmarks_widget)

      widget.setOnClickPendingIntent(
        R.id.widget_icon_button,
        pendingActivity(context, 10, Intent(context, QuranDataActivity::class.java))
      )

      widget.setOnClickPendingIntent(
        R.id.widget_btn_search,
        pendingActivity(context, 11, Intent(context, AyahSearchActivity::class.java))
      )

      widget.setOnClickPendingIntent(
        R.id.widget_btn_go_to_quran,
        pendingActivity(
          context,
          12,
          Intent(context, QuranDataActivity::class.java).apply {
            action = ShortcutsActivity.ACTION_JUMP_TO_LATEST
          }
        )
      )

      widget.setOnClickPendingIntent(
        R.id.search_widget_btn_jump,
        pendingActivity(
          context,
          13,
          Intent(context, QuranDataActivity::class.java).apply {
            action = ShortcutsActivity.ACTION_JUMP_TO
          }
        )
      )

      widget.setRemoteAdapter(R.id.list_view_widget, serviceIntent)
      val clickIntent = Intent(context, QuranDataActivity::class.java).apply {
        action = QuranDataActivity.ACTION_OPEN_PAGE
      }
      val clickPendingIntent = PendingIntent.getActivity(
        context,
        0,
        clickIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      )
      widget.setPendingIntentTemplate(R.id.list_view_widget, clickPendingIntent)
      widget.setEmptyView(R.id.list_view_widget, R.id.empty_view)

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

  override fun onEnabled(context: Context) {
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
    bookmarksWidgetSubscriber.onEnabledBookmarksWidget()
    super.onEnabled(context)
  }

  override fun onDisabled(context: Context) {
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
    bookmarksWidgetSubscriber.onDisabledBookmarksWidget()
    super.onDisabled(context)
  }
}
