package com.quran.labs.androidquran.ui.collection

/**
 * Layout modes for [CollectionReadingActivity]:
 * - [CARDS]: One card per ayah (with copy/jump actions).
 * - [CONTINUOUS]: Flowing blocks grouped by collection entry.
 */
enum class CollectionReadingMode(val key: String) {
  CARDS("cards"),
  CONTINUOUS("continuous");

  companion object {
    fun fromKey(key: String?): CollectionReadingMode {
      return when {
        key.equals(CARDS.key, ignoreCase = true) -> CARDS
        else -> CONTINUOUS
      }
    }
  }
}

/**
 * Arabic rendering style for [CollectionReadingActivity] and search results:
 * - [ME_QURAN]: Vector Arabic text rendered with `me_quran.ttf`.
 * - [MUSHAF]: Full-width Mushaf page strips from the user's active Mushaf with dimmed Ghost Context
 *   for surrounding words on partial lines (falling back to text if a page isn't downloaded).
 */
enum class CollectionArabicStyle(val key: String) {
  ME_QURAN("me_quran"),
  MUSHAF("mushaf");

  companion object {
    fun fromKey(key: String?): CollectionArabicStyle {
      return when {
        key.equals(ME_QURAN.key, ignoreCase = true) || key.equals("text", ignoreCase = true) -> ME_QURAN
        else -> MUSHAF
      }
    }
  }
}
