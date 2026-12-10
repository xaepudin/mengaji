package com.quran.labs.androidquran.model.collection

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.quran.data.core.QuranInfo
import com.quran.labs.androidquran.base.TestApplication
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.CollectionsDatabase
import com.quran.mobile.collection.HifzEntryDao
import java.util.Properties
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = TestApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class StarterPacksTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private lateinit var quranInfo: QuranInfo
  private lateinit var driver: SqlDriver
  private lateinit var collectionDao: AyahCollectionDao
  private lateinit var hifzEntryDao: HifzEntryDao

  @Before
  fun setUp() {
    quranInfo = QuranInfo(MadaniDataSource())
    driver = JdbcSqliteDriver(
      JdbcSqliteDriver.IN_MEMORY,
      Properties(),
      CollectionsDatabase.Schema
    )
    val db = CollectionsDatabase(driver)
    collectionDao = AyahCollectionDao(db)
    hifzEntryDao = HifzEntryDao(db)
  }

  @After
  fun tearDown() {
    driver.close()
  }

  @Test
  fun starterDuasHaveValidAyahRangesAndNonBlankLabels() {
    assertThat(StarterPacks.QURANIC_DUAS).hasSize(15)
    for (item in StarterPacks.QURANIC_DUAS) {
      assertThat(context.getString(item.nameRes)).isNotEmpty()
      assertThat(item.startSura).isIn(1..114)
      assertThat(item.endSura).isIn(item.startSura..114)
      assertThat(item.startAyah).isIn(1..quranInfo.getNumberOfAyahs(item.startSura))
      assertThat(item.endAyah).isIn(1..quranInfo.getNumberOfAyahs(item.endSura))
      if (item.startSura == item.endSura) {
        assertThat(item.endAyah).isAtLeast(item.startAyah)
      }
      assertThat(quranInfo.getPageFromSuraAyah(item.startSura, item.startAyah)).isIn(1..604)
      assertThat(quranInfo.getPageFromSuraAyah(item.endSura, item.endAyah)).isIn(1..604)
    }
  }

  @Test
  fun starterHifzTargetsHaveValidAyahRangesAndNonBlankLabels() {
    assertThat(StarterPacks.COMMON_HIFZ_TARGETS).hasSize(10)
    for (item in StarterPacks.COMMON_HIFZ_TARGETS) {
      assertThat(context.getString(item.titleRes)).isNotEmpty()
      assertThat(item.startSura).isIn(1..114)
      assertThat(item.endSura).isIn(item.startSura..114)
      assertThat(item.startAyah).isIn(1..quranInfo.getNumberOfAyahs(item.startSura))
      assertThat(item.endAyah).isIn(1..quranInfo.getNumberOfAyahs(item.endSura))
      if (item.startSura == item.endSura) {
        assertThat(item.endAyah).isAtLeast(item.startAyah)
      }
      assertThat(quranInfo.getPageFromSuraAyah(item.startSura, item.startAyah)).isIn(1..604)
      assertThat(quranInfo.getPageFromSuraAyah(item.endSura, item.endAyah)).isIn(1..604)
    }
  }

  @Test
  fun importStarterDuasCollectionIsIdempotent() = runBlocking {
    val firstAdded = StarterPacks.importStarterDuasCollection(context, collectionDao)
    assertThat(firstAdded).isEqualTo(15)

    val collections = collectionDao.collections()
    assertThat(collections).hasSize(1)
    assertThat(collectionDao.entries(collections.first().id)).hasSize(15)

    val secondAdded = StarterPacks.importStarterDuasCollection(context, collectionDao)
    assertThat(secondAdded).isEqualTo(0)
    assertThat(collectionDao.collections()).hasSize(1)
    assertThat(collectionDao.entries(collections.first().id)).hasSize(15)
  }

  @Test
  fun importStarterHifzTargetsIsIdempotent() = runBlocking {
    val count1 = StarterPacks.importStarterHifzTargets(context, quranInfo, hifzEntryDao, 1_700_000_000_000L)
    assertThat(count1).isEqualTo(10)
    assertThat(hifzEntryDao.entries()).hasSize(10)

    val count2 = StarterPacks.importStarterHifzTargets(context, quranInfo, hifzEntryDao, 1_700_000_050_000L)
    assertThat(count2).isEqualTo(10)
    assertThat(hifzEntryDao.entries()).hasSize(10)
  }
}
