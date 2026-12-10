package com.quran.labs.androidquran.model.collection

import android.content.Context
import androidx.annotation.StringRes
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightColor
import com.quran.labs.androidquran.R
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType

/**
 * Curated starter packs offered when the user's Collections or Hifz list is empty:
 * - "Quranic Du'as" (Doa-doa dalam Al-Qur'an): 15 well-known supplications from the Quran.
 * - Common Hifz targets: 10 widely memorized surahs and ayahs.
 */
object StarterPacks {

  data class StarterDuaItem(
    @StringRes val nameRes: Int,
    val startSura: Int,
    val startAyah: Int,
    val endSura: Int = startSura,
    val endAyah: Int = startAyah
  )

  data class StarterHifzItem(
    @StringRes val titleRes: Int,
    val targetType: HifzTargetType,
    val startSura: Int,
    val startAyah: Int,
    val endSura: Int = startSura,
    val endAyah: Int
  )

  val QURANIC_DUAS: List<StarterDuaItem> = listOf(
    StarterDuaItem(R.string.starter_dua_acceptance, 2, 127),
    StarterDuaItem(R.string.starter_dua_goodness, 2, 201),
    StarterDuaItem(R.string.starter_dua_patience, 2, 250),
    StarterDuaItem(R.string.starter_dua_mercy_ease, 2, 286),
    StarterDuaItem(R.string.starter_dua_steadfast_heart, 3, 8),
    StarterDuaItem(R.string.starter_dua_righteous_offspring, 3, 38),
    StarterDuaItem(R.string.starter_dua_adam_repentance, 7, 23),
    StarterDuaItem(R.string.starter_dua_ibrahim_prayer, 14, 40, 14, 41),
    StarterDuaItem(R.string.starter_dua_parents, 17, 24),
    StarterDuaItem(R.string.starter_dua_kahf_guidance, 18, 10),
    StarterDuaItem(R.string.starter_dua_musa_clarity, 20, 25, 20, 28),
    StarterDuaItem(R.string.starter_dua_knowledge, 20, 114),
    StarterDuaItem(R.string.starter_dua_yunus_relief, 21, 87),
    StarterDuaItem(R.string.starter_dua_family_joy, 25, 74),
    StarterDuaItem(R.string.starter_dua_pure_hearts, 59, 10)
  )

  val COMMON_HIFZ_TARGETS: List<StarterHifzItem> = listOf(
    StarterHifzItem(R.string.starter_hifz_fatihah, HifzTargetType.SURAH, 1, 1, 1, 7),
    StarterHifzItem(R.string.starter_hifz_kursi, HifzTargetType.AYAH_RANGE, 2, 255, 2, 255),
    StarterHifzItem(R.string.starter_hifz_baqarah_end, HifzTargetType.AYAH_RANGE, 2, 285, 2, 286),
    StarterHifzItem(R.string.starter_hifz_kahf_first_10, HifzTargetType.AYAH_RANGE, 18, 1, 18, 10),
    StarterHifzItem(R.string.starter_hifz_mulk, HifzTargetType.SURAH, 67, 1, 67, 30),
    StarterHifzItem(R.string.starter_hifz_ala, HifzTargetType.SURAH, 87, 1, 87, 19),
    StarterHifzItem(R.string.starter_hifz_duha, HifzTargetType.SURAH, 93, 1, 93, 11),
    StarterHifzItem(R.string.starter_hifz_ikhlas, HifzTargetType.SURAH, 112, 1, 112, 4),
    StarterHifzItem(R.string.starter_hifz_falaq, HifzTargetType.SURAH, 113, 1, 113, 5),
    StarterHifzItem(R.string.starter_hifz_nas, HifzTargetType.SURAH, 114, 1, 114, 6)
  )

  /**
   * Imports the predefined Quranic Du'as collection idempotently. Returns the number of entries
   * added.
   */
  suspend fun importStarterDuasCollection(
    context: Context,
    collectionDao: AyahCollectionDao
  ): Int {
    val collectionName = context.getString(R.string.starter_duas_collection_name)
    val collectionNote = context.getString(R.string.starter_duas_collection_note)
    val existing = collectionDao.collections().firstOrNull {
      it.name.equals(collectionName, ignoreCase = true)
    }
    val collectionId = existing?.id ?: collectionDao.createCollection(
      name = collectionName,
      note = collectionNote,
      color = HighlightColor.GREEN,
      showOnPage = false
    )
    val existingKeys = collectionDao.entries(collectionId)
      .mapTo(mutableSetOf()) { "${it.startSura}:${it.startAyah}-${it.endSura}:${it.endAyah}" }

    var added = 0
    for (item in QURANIC_DUAS) {
      val key = "${item.startSura}:${item.startAyah}-${item.endSura}:${item.endAyah}"
      if (existingKeys.add(key)) {
        collectionDao.addEntry(
          collectionId = collectionId,
          name = context.getString(item.nameRes),
          start = SuraAyah(item.startSura, item.startAyah),
          end = SuraAyah(item.endSura, item.endAyah)
        )
        added++
      }
    }
    return added
  }

  /**
   * Imports the predefined common Hifz targets idempotently. Returns the number of targets in the
   * pack.
   */
  suspend fun importStarterHifzTargets(
    context: Context,
    quranInfo: QuranInfo,
    hifzEntryDao: HifzEntryDao,
    nowMillis: Long = System.currentTimeMillis()
  ): Int {
    val entries = COMMON_HIFZ_TARGETS.mapIndexed { idx, item ->
      val startPage = quranInfo.getPageFromSuraAyah(item.startSura, item.startAyah)
      val endPage = quranInfo.getPageFromSuraAyah(item.endSura, item.endAyah)
      HifzEntry(
        id = 0L,
        title = context.getString(item.titleRes),
        targetType = item.targetType,
        start = SuraAyah(item.startSura, item.startAyah),
        end = SuraAyah(item.endSura, item.endAyah),
        startPage = minOf(startPage, endPage),
        endPage = maxOf(startPage, endPage),
        status = HifzPageStatus.LEARNING,
        strength = 2,
        reviewCount = 0,
        lastReviewedAt = 0L,
        nextReviewAt = 0L,
        createdAt = nowMillis - (COMMON_HIFZ_TARGETS.size - idx) * 1000L,
        note = ""
      )
    }
    hifzEntryDao.importEntries(entries)
    return entries.size
  }
}
