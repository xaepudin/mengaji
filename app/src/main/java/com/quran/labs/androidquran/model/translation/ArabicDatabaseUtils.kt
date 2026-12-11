package com.quran.labs.androidquran.model.translation

import android.content.Context
import android.database.Cursor
import androidx.annotation.VisibleForTesting
import com.quran.data.core.AR_BASMALLAH
import com.quran.data.core.QuranInfo
import com.quran.data.core.getAyahWithoutBasmallah
import com.quran.data.di.AppScope
import com.quran.data.model.QuranText
import com.quran.data.model.SuraAyah
import com.quran.data.model.bookmark.Bookmark
import com.quran.labs.androidquran.data.QuranDataProvider
import com.quran.labs.androidquran.data.QuranFileConstants
import com.quran.labs.androidquran.database.DatabaseHandler
import com.quran.labs.androidquran.database.DatabaseHandler.Companion.getDatabaseHandler
import com.quran.labs.androidquran.database.DatabaseUtils.closeCursor
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.mobile.feature.share.ArabicShareTextSource
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
open class ArabicDatabaseUtils @Inject internal constructor(
  @param:ApplicationContext private val appContext: Context,
  private val quranInfo: QuranInfo,
  private val quranFileUtils: QuranFileUtils
) : ArabicShareTextSource {
  private var arabicDatabaseHandler: DatabaseHandler? = null

  // open only for testing
  @VisibleForTesting
  internal open fun getArabicDatabaseHandler(): DatabaseHandler? {
    if (arabicDatabaseHandler == null) {
      try {
        arabicDatabaseHandler = getDatabaseHandler(
          appContext.applicationContext, QuranDataProvider.QURAN_ARABIC_DATABASE, quranFileUtils
        )
      } catch (e: Exception) {
        // ignore
      }
    }
    return arabicDatabaseHandler
  }

  override suspend fun hasArabicSearchDatabase(): Boolean = withContext(Dispatchers.IO) {
    quranFileUtils.hasArabicSearchDatabase()
  }

  override suspend fun readVerses(start: SuraAyah, end: SuraAyah): List<QuranText> = withContext(Dispatchers.IO) {
    queryVerses(start, end)
  }

  fun getVerses(start: SuraAyah, end: SuraAyah): Single<List<QuranText>> =
    Single.fromCallable { queryVerses(start, end) }.subscribeOn(Schedulers.io())

  /**
   * Synchronously reads raw verse texts in `[start, end]` without auto-prepending Basmallah to
   * ayah 1, matching the text rendered inside each ayah's bounds on mushaf pages.
   */
  fun readRawVersesSync(start: SuraAyah, end: SuraAyah): List<QuranText> =
    queryVerses(start, end, includeSyntheticBasmallah = false)

  /**
   * Reads full Uthmani verse texts from `quran.ar.db` for the given global ayah IDs, stripping
   * any prefixed Basmallah on non-Fatihah/non-Tawbah ayah 1 to match the app's Translation view.
   */
  suspend fun readFullVersesByIds(ids: List<Int>): Map<Int, String> = withContext(Dispatchers.IO) {
    if (ids.isEmpty()) return@withContext emptyMap()
    val handler = getArabicDatabaseHandler() ?: return@withContext emptyMap()
    val result = HashMap<Int, String>(ids.size)
    // Chunk IN (...) clauses to stay well below SQLite's variable/expression limits.
    for (chunk in ids.chunked(400)) {
      var cursor: Cursor? = null
      try {
        cursor = handler.getVersesByIds(chunk)
        while (cursor?.moveToNext() == true) {
          val id = cursor.getInt(0)
          val sura = cursor.getInt(1)
          val ayah = cursor.getInt(2)
          val rawText = cursor.getString(3) ?: continue
          result[id] = getAyahWithoutBasmallah(sura, ayah, rawText)
        }
      } catch (_: Exception) {
        // Ignore if Arabic database is missing or unavailable; caller falls back to bundled text.
      } finally {
        closeCursor(cursor)
      }
    }
    result
  }

  private fun queryVerses(
    start: SuraAyah,
    end: SuraAyah,
    includeSyntheticBasmallah: Boolean = true
  ): List<QuranText> {
    val verses: MutableList<QuranText> = ArrayList()
    var cursor: Cursor? = null
    try {
      val arabicDatabaseHandler = getArabicDatabaseHandler()
      cursor = arabicDatabaseHandler?.getVerses(
        start.sura, start.ayah,
        end.sura, end.ayah, QuranFileConstants.ARABIC_SHARE_TABLE
      )
      while (cursor?.moveToNext() == true) {
        val sura = cursor.getInt(1)
        val ayah = cursor.getInt(2)
        val extra =
          if (includeSyntheticBasmallah &&
            !QuranFileConstants.ARABIC_SHARE_TEXT_HAS_BASMALLAH &&
            ayah == 1 && sura != 9 && sura != 1
          ) {
            AR_BASMALLAH + " "
          } else {
            ""
          }

        val verse = QuranText(
          sura, ayah,
          extra + cursor.getString(3),
          null
        )
        verses.add(verse)
      }
    } catch (e: Exception) {
      // no op
    } finally {
      closeCursor(cursor)
    }
    return verses
  }

  fun hydrateAyahText(bookmarks: MutableList<Bookmark>): List<Bookmark> {
    val ayahIds = bookmarks.filter { !it.isPageBookmark() }
      .map { quranInfo.getAyahId(it.sura!!, it.ayah!!) }

    return if (ayahIds.isEmpty()) bookmarks else mergeBookmarksWithAyahText(
      bookmarks,
      getAyahTextForAyat(ayahIds)
    )
  }

  fun getAyahTextForSuraAyahs(suraAyahs: Collection<SuraAyah>): Map<SuraAyah, String> {
    val suraAyahsById = suraAyahs.associateBy { suraAyah ->
      quranInfo.getAyahId(suraAyah.sura, suraAyah.ayah)
    }
    return if (suraAyahsById.isEmpty()) {
      emptyMap()
    } else {
      getAyahTextForAyat(suraAyahsById.keys.toList())
        .mapNotNull { (ayahId, text) ->
          suraAyahsById[ayahId]?.let { suraAyah -> suraAyah to text }
        }
        .toMap()
    }
  }

  open fun getAyahTextForAyat(ayat: List<Int>): Map<Int, String> {
    val result: MutableMap<Int, String> = HashMap(ayat.size)
    val arabicDatabaseHandler = getArabicDatabaseHandler()
    if (arabicDatabaseHandler != null) {
      var cursor: Cursor? = null
      try {
        cursor = arabicDatabaseHandler.getVersesByIds(ayat)
        while (cursor!!.moveToNext()) {
          val id = cursor.getInt(0)
          val sura = cursor.getInt(1)
          val ayah = cursor.getInt(2)
          val text = cursor.getString(3)
          result[id] =
            getFirstFewWordsFromAyah(sura, ayah, text)
        }
      } finally {
        closeCursor(cursor)
      }
    }
    return result
  }

  private fun mergeBookmarksWithAyahText(
    bookmarks: MutableList<Bookmark>, ayahMap: Map<Int, String>
  ): List<Bookmark> {
    val result: MutableList<Bookmark>
    if (ayahMap.isEmpty()) {
      result = bookmarks
    } else {
      result = ArrayList(bookmarks.size)
      var i = 0
      val bookmarksSize = bookmarks.size
      while (i < bookmarksSize) {
        val bookmark = bookmarks[i]
        var toAdd: Bookmark
        if (bookmark.isPageBookmark()) {
          toAdd = bookmark
        } else {
          val ayahText = ayahMap[quranInfo.getAyahId(
            bookmark.sura!!,
            bookmark.ayah!!
          )]
          toAdd = if (ayahText == null) bookmark else bookmark.withAyahText(ayahText)
        }
        result.add(toAdd)
        i++
      }
    }
    return result
  }

  companion object {
    const val AR_BASMALLAH: String = com.quran.data.core.AR_BASMALLAH
    const val AR_BASMALLAH_IN_TEXT: String = com.quran.data.core.AR_BASMALLAH_IN_TEXT

    @VisibleForTesting
    const val NUMBER_OF_WORDS: Int = 4

    fun getFirstFewWordsFromAyah(sura: Int, ayah: Int, text: String): String {
      val ayahText = getAyahWithoutBasmallah(sura, ayah, text)
      var start = 0
      var i = 0
      while (i < NUMBER_OF_WORDS && start > -1) {
        start = ayahText.indexOf(' ', start + 1)
        i++
      }
      return if (start > 0) ayahText.substring(0, start) else ayahText
    }

    fun getAyahWithoutBasmallah(sura: Int, ayah: Int, ayahText: String): String =
      com.quran.data.core.getAyahWithoutBasmallah(sura, ayah, ayahText)
  }
}
