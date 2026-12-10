package com.quran.labs.androidquran.data

/** Visual style used to cover hidden ayahs while hifz mode is enabled. */
enum class HafizCoverStyle(val key: String) {
  /** Clean blank paper: hidden text is clipped out so the mushaf background shows. */
  BLANK("blank"),

  /** Subtle translucent rounded bars over hidden text so tap targets remain visible. */
  SUBTLE_TINT("tint"),

  /** Soft blur over hidden text so ayah position on the page stays visible without being legible. */
  BLUR("blur");

  companion object {
    @JvmStatic
    fun fromKey(key: String?): HafizCoverStyle =
      entries.firstOrNull { it.key == key } ?: BLANK
  }
}
