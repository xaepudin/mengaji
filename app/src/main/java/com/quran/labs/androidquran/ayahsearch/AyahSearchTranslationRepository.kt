package com.quran.labs.androidquran.ayahsearch

import android.content.Context
import com.quran.data.di.AppScope
import com.quran.labs.androidquran.database.DatabaseHandler
import com.quran.labs.androidquran.database.TranslationsDBAdapter
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.mobile.translation.model.LocalTranslation
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Loads the user's currently selected translation for ayah search results and collection reading.
 *
 * When more than one translation is active, the first one in the translation manager's display
 * order is used, matching what the reader shows first. If no translation is marked active, the
 * first downloaded translation is used instead, mirroring the reader's fallback to all available
 * translations.
 */
@SingleIn(AppScope::class)
class AyahSearchTranslationRepository @Inject constructor(
  @ApplicationContext private val context: Context,
  private val quranFileUtils: QuranFileUtils,
  private val quranSettings: QuranSettings,
  private val translationsDBAdapter: TranslationsDBAdapter
) {

  suspend fun hasDownloadedTranslation(): Boolean = withContext(Dispatchers.IO) {
    try {
      translationsDBAdapter.getTranslations().first().isNotEmpty()
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      false
    }
  }

  suspend fun translationsFor(ayahIds: List<Int>): Map<Int, String> {
    if (ayahIds.isEmpty()) return emptyMap()

    return withContext(Dispatchers.IO) {
      try {
        val translation = selectTranslation(
          activeTranslations = quranSettings.activeTranslations,
          downloadedTranslations = translationsDBAdapter.getTranslations().first()
        ) ?: return@withContext emptyMap()

        DatabaseHandler.getDatabaseHandler(context, translation.filename, quranFileUtils)
          .getTranslationTexts(ayahIds)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Timber.w(exception, "Unable to load translation for ayah search results")
        emptyMap()
      }
    }
  }
}

/**
 * Picks the translation to show under a result.
 *
 * The reader falls back to every downloaded translation when none is selected, so mirror that
 * behaviour here with the first available translation instead of silently showing no translation.
 */
internal fun selectTranslation(
  activeTranslations: Set<String>,
  downloadedTranslations: List<LocalTranslation>
): LocalTranslation? {
  if (downloadedTranslations.isEmpty()) return null

  val ordered = downloadedTranslations.sortedBy { it.displayOrder }
  return ordered.firstOrNull { activeTranslations.contains(it.filename) } ?: ordered.first()
}
