package com.quran.data.model.bookmark

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BookmarkData @JvmOverloads constructor(
  val tags: List<Tag> = emptyList(),
  val bookmarks: List<Bookmark> = emptyList(),
  val recentPages: List<RecentPage> = emptyList(),
  val readingBookmarks: List<BackupReadingBookmark> = emptyList(),
  val pageType: String? = null,
  val collections: List<BackupCollection> = emptyList(),
  val memorizedPages: List<BackupHifzPage> = emptyList(),
  val hifzEntries: List<BackupHifzEntry> = emptyList(),
  val ayahNotes: List<BackupAyahNote> = emptyList()
) {

  fun getCommaSeparatedNames() =
    "type, sura, ayah, page, timestamp, tags, slot"

  fun getRecentPagesByLine() =
    recentPages
      .map { "${it.getCommaSeparatedValues()} \n" }
      .reduceOrNull { acc, recent -> "$acc$recent" }

  fun getBookmarksByLine() =
    bookmarks
      .map { "${it.getCommaSeparatedValues(tags)} \n" }
      .reduceOrNull { acc, bookmark -> "$acc$bookmark" }

  fun getCollectionsHeader() =
    "collection, name, entry, start_sura, start_ayah, end_sura, end_ayah, collection_note, entry_note"

  fun getCollectionsByLine(): String? =
    collections
      .map { collection ->
        val collectionNote = collection.note.replace('\n', ' ').replace(',', ';')
        if (collection.entries.isEmpty()) {
          "collection, ${collection.name}, , , , , , $collectionNote,  \n"
        } else {
          collection.entries.joinToString(separator = "") { entry ->
            val entryNote = entry.note.replace('\n', ' ').replace(',', ';')
            "collection, ${collection.name}, ${entry.name}, ${entry.startSura}, " +
              "${entry.startAyah}, ${entry.endSura}, ${entry.endAyah}, $collectionNote, $entryNote \n"
          }
        }
      }
      .reduceOrNull { acc, lines -> "$acc$lines" }

  fun getReadingBookmarksByLine() =
    readingBookmarks
      .map { "${it.getCommaSeparatedValues()} \n" }
      .reduceOrNull { acc, readingBookmark -> "$acc$readingBookmark" }
}
