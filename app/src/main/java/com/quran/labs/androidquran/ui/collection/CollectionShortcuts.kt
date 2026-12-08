package com.quran.labs.androidquran.ui.collection

import android.content.Context
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.mobile.collection.model.AyahCollection

/** Requests a pinned home-screen shortcut that launches directly into a collection's reading view. */
object CollectionShortcuts {

  fun pinToHomeScreen(context: Context, collection: AyahCollection) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
      Toast.makeText(
        context,
        R.string.collection_pin_shortcut_unsupported,
        Toast.LENGTH_SHORT
      ).show()
      return
    }

    val launchIntent = QuranDataActivity.openCollectionIntent(context, collection.id)
    val shortLabel = collection.name.take(25).ifBlank {
      context.getString(R.string.quran_collections)
    }
    val shortcut = ShortcutInfoCompat.Builder(context, shortcutId(collection.id))
      .setShortLabel(shortLabel)
      .setLongLabel(collection.name)
      .setIcon(IconCompat.createWithResource(context, R.drawable.ic_collection_24))
      .setIntent(launchIntent)
      .build()

    val requested = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    if (requested) {
      Toast.makeText(
        context,
        context.getString(R.string.collection_pin_shortcut_requested, collection.name),
        Toast.LENGTH_SHORT
      ).show()
    } else {
      Toast.makeText(
        context,
        R.string.collection_pin_shortcut_unsupported,
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  private fun shortcutId(collectionId: Long): String = "collection_$collectionId"
}
