package com.quran.mobile.collection.model

import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightColor

/**
 * A user-created collection of ayah ranges. Collections unify named lists, tags, and optional
 * mushaf page highlights when [color] is set and [showOnPage] is enabled.
 */
data class AyahCollection(
  val id: Long,
  val name: String,
  val entryCount: Int,
  val note: String = "",
  val color: HighlightColor? = null,
  val showOnPage: Boolean = false
)

/**
 * One named entry inside an [AyahCollection]. An entry always covers at least one ayah and may
 * span multiple ayahs within a sura, or across sura boundaries.
 */
data class AyahCollectionEntry(
  val id: Long,
  val collectionId: Long,
  val name: String,
  val startSura: Int,
  val startAyah: Int,
  val endSura: Int,
  val endAyah: Int,
  val position: Int,
  val note: String = ""
) {
  val start: SuraAyah
    get() = SuraAyah(startSura, startAyah)

  val end: SuraAyah
    get() = SuraAyah(endSura, endAyah)
}

/** A collection entry belonging to a colored collection configured to highlight on the mushaf page. */
data class HighlightedCollectionEntry(
  val entry: AyahCollectionEntry,
  val color: HighlightColor,
  val createdAtMillis: Long
)
