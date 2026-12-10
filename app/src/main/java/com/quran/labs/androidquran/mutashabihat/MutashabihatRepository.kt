package com.quran.labs.androidquran.mutashabihat

import com.quran.data.di.AppScope
import com.quran.labs.androidquran.ayahsearch.LafziSearchRepository
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Provides cached offline Mutashabihat (similar verses) lookups backed by the bundled
 * `lafzi.sqlite` Quran database.
 */
@SingleIn(AppScope::class)
class MutashabihatRepository @Inject constructor(
  private val lafziSearchRepository: LafziSearchRepository
) {
  @Volatile
  private var engine: MutashabihatEngine? = null

  suspend fun findSimilar(sura: Int, ayah: Int, limit: Int = 12): MutashabihResult? =
    withContext(Dispatchers.IO) {
      getOrCreateEngine().findSimilar(sura, ayah, limit)
    }

  private fun getOrCreateEngine(): MutashabihatEngine {
    engine?.let { return it }
    synchronized(this) {
      engine?.let { return it }
      val db = lafziSearchRepository.openReadOnlyDatabase()
      val verses = ArrayList<VerseRecord>(6236)
      db.rawQuery(
        "SELECT surah_no, ayat_no, ayat_arabic FROM ayat_quran ORDER BY _id",
        null
      ).use { cursor ->
        while (cursor.moveToNext()) {
          verses.add(
            VerseRecord(
              sura = cursor.getInt(0),
              ayah = cursor.getInt(1),
              text = cursor.getString(2)
            )
          )
        }
      }
      return MutashabihatEngine(verses).also { engine = it }
    }
  }
}
