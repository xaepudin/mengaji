package com.quran.mobile.collection.model

import com.quran.data.model.SuraAyah

/**
 * A personal tadabbur reflection or study note attached to a single ayah or ayah range.
 */
data class AyahNote(
  val id: Long,
  val startSura: Int,
  val startAyah: Int,
  val endSura: Int,
  val endAyah: Int,
  val title: String = "",
  val body: String,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L
) {
  val start: SuraAyah
    get() = SuraAyah(startSura, startAyah)

  val end: SuraAyah
    get() = SuraAyah(endSura, endAyah)

  val isSingleAyah: Boolean
    get() = startSura == endSura && startAyah == endAyah
}
