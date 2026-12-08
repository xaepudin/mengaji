package com.quran.labs.androidquran

import android.annotation.TargetApi
import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Handle launcher shortcuts by launching the appropriate activity through [QuranDataActivity].
 */
class ShortcutsActivity : AppCompatActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val action = intent.action
    val intentToLaunch: Intent
    val shortcutSelected: String
    when (action) {
      ACTION_JUMP_TO_LATEST -> {
        intentToLaunch = Intent(this, QuranDataActivity::class.java)
        intentToLaunch.action = action
        shortcutSelected = JUMP_TO_LATEST_SHORTCUT_NAME
      }

      ACTION_JUMP_TO -> {
        intentToLaunch = Intent(this, QuranDataActivity::class.java)
        intentToLaunch.action = action
        shortcutSelected = JUMP_TO_SHORTCUT_NAME
      }

      ACTION_SEARCH -> {
        intentToLaunch = Intent(this, QuranDataActivity::class.java)
        intentToLaunch.action = action
        shortcutSelected = SEARCH_SHORTCUT_NAME
      }

      ACTION_HIFZ_MODE -> {
        intentToLaunch = Intent(this, QuranDataActivity::class.java)
        intentToLaunch.action = action
        shortcutSelected = HIFZ_MODE_SHORTCUT_NAME
      }

      ACTION_COLLECTIONS -> {
        intentToLaunch = Intent(this, QuranDataActivity::class.java)
        intentToLaunch.action = action
        shortcutSelected = COLLECTIONS_SHORTCUT_NAME
      }

      else -> {
        finish()
        return
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
      recordShortcutUsage(shortcutSelected)
    }
    finish()
    startActivity(intentToLaunch)
  }

  @TargetApi(Build.VERSION_CODES.N_MR1)
  private fun recordShortcutUsage(shortcut: String) {
    val shortcutManager = getSystemService(ShortcutManager::class.java)
    shortcutManager?.reportShortcutUsed(shortcut)
  }

  companion object {
    const val ACTION_JUMP_TO_LATEST = "com.xaepudin.mengaji.last_page"
    const val ACTION_JUMP_TO = "com.xaepudin.mengaji.jump_to"
    const val ACTION_SEARCH = "com.xaepudin.mengaji.search"
    const val ACTION_HIFZ_MODE = "com.xaepudin.mengaji.hifz_mode"
    const val ACTION_COLLECTIONS = "com.xaepudin.mengaji.collections"

    private const val JUMP_TO_LATEST_SHORTCUT_NAME = "lastPage"
    private const val JUMP_TO_SHORTCUT_NAME = "jumpTo"
    private const val SEARCH_SHORTCUT_NAME = "ayahSearch"
    private const val HIFZ_MODE_SHORTCUT_NAME = "hifzMode"
    private const val COLLECTIONS_SHORTCUT_NAME = "collections"
  }
}
