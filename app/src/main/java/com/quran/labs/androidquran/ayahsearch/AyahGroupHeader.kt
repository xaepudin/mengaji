package com.quran.labs.androidquran.ayahsearch

/** Header shown before the ayahs that belong to one collection entry. */
data class AyahGroupHeader(
  val name: String,
  val range: String,
  val note: String = ""
)
