package com.quran.data.model.bookmark

import com.squareup.moshi.JsonClass

/** A collection in a bookmark backup. IDs are intentionally omitted: imports merge by name. */
@JsonClass(generateAdapter = true)
data class BackupCollection(
  val name: String,
  val entries: List<BackupCollectionEntry> = emptyList(),
  val note: String = "",
  val color: String = "",
  val showOnPage: Boolean = false
)

@JsonClass(generateAdapter = true)
data class BackupCollectionEntry(
  val name: String,
  val startSura: Int,
  val startAyah: Int,
  val endSura: Int,
  val endAyah: Int,
  val note: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupHifzPage(
  val page: Int,
  val status: String,
  val strength: Int = 2,
  val reviewCount: Int = 0,
  val lastReviewedAt: Long = 0L,
  val nextReviewAt: Long = 0L
)
