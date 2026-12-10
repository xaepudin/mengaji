package com.quran.labs.androidquran.model.quran

import android.graphics.RectF
import androidx.core.graphics.plus
import com.quran.data.core.QuranInfo
import com.quran.data.di.ActivityScope
import com.quran.data.model.SuraAyah
import com.quran.data.source.PageProvider
import com.quran.labs.androidquran.data.AyahInfoDatabaseProvider
import com.quran.labs.androidquran.model.translation.ArabicDatabaseUtils
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranScreenInfo
import com.quran.labs.androidquran.view.HafizRevealBounds
import com.quran.labs.androidquran.view.ImageWordBoundsEstimator
import com.quran.page.common.data.AyahBounds
import com.quran.page.common.data.AyahCoordinates
import com.quran.page.common.data.PageCoordinates
import dev.zacsweers.metro.Inject
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@ActivityScope
class CoordinatesModel @Inject internal constructor(
  private val ayahInfoDatabaseProvider: AyahInfoDatabaseProvider,
  private val pageProvider: PageProvider,
  private val arabicDatabaseUtils: ArabicDatabaseUtils,
  private val quranInfo: QuranInfo,
  private val quranFileUtils: QuranFileUtils,
  private val quranScreenInfo: QuranScreenInfo
) : CoordinatesModelInterface {
  override fun getPageCoordinates(wantPageBounds: Boolean, vararg pages: Int): Observable<PageCoordinates> {
    val database = ayahInfoDatabaseProvider.getAyahInfoHandler()
      ?: return Observable.error(NoSuchElementException("No AyahInfoDatabaseHandler found!"))

    return Observable.fromArray(*pages.toTypedArray())
      .map { page: Int? ->
        database.getPageInfo(
          page!!, wantPageBounds
        )
      }
      .subscribeOn(Schedulers.computation())
  }

  override fun getAyahCoordinates(vararg pages: Int): Observable<AyahCoordinates> {
    val database = ayahInfoDatabaseProvider.getAyahInfoHandler()
      ?: return Observable.error(NoSuchElementException("No AyahInfoDatabaseHandler found!"))

    return Observable.fromArray(*pages.toTypedArray())
      .map { page: Int? ->
        database.getVersesBoundsForPage(
          page!!
        )
      }
      .map { ayahCoordinates: AyahCoordinates ->
        this.normalizePageAyahs(
          ayahCoordinates
        )
      }
      .subscribeOn(Schedulers.computation())
  }

  private fun normalizePageAyahs(ayahCoordinates: AyahCoordinates): AyahCoordinates {
    val original = ayahCoordinates.ayahCoordinates
    // computed first, since normalizing modifies the original bounds
    val ayahLineCoordinates = alignWithLines(original)
    val normalizedMap: MutableMap<String, List<AyahBounds>> = HashMap()
    val keys = original.keys
    for (key in keys) {
      val normalBounds = original[key]
      if (normalBounds != null) {
        normalizedMap[key] = normalizeAyahBounds(normalBounds)
      }
    }
    val effectiveWordCoordinates = if (
      ayahCoordinates.glyphCoordinates != null ||
      HafizRevealBounds.hasWordLevelRows(ayahCoordinates.wordCoordinates)
    ) {
      ayahCoordinates.wordCoordinates
    } else {
      estimateImageWordCoordinates(ayahCoordinates.page, normalizedMap)
    }
    return AyahCoordinates(
      ayahCoordinates.page,
      normalizedMap,
      ayahCoordinates.glyphCoordinates,
      ayahLineCoordinates,
      pageProvider.ayahUnderlineRaiseRatio(),
      effectiveWordCoordinates
    )
  }

  private fun estimateImageWordCoordinates(
    page: Int,
    normalizedMap: Map<String, List<AyahBounds>>
  ): Map<String, List<AyahBounds>> {
    if (normalizedMap.isEmpty() || !quranInfo.isValidPage(page)) {
      return emptyMap()
    }
    val range = quranInfo.getVerseRangeForPage(page)
    val startAyah = SuraAyah(range.startSura, range.startAyah)
    val endAyah = SuraAyah(range.endingSura, range.endingAyah)
    val verses = arabicDatabaseUtils.readRawVersesSync(startAyah, endAyah)
    val firstContinued = page > 1 && quranInfo.getVerseRangeForPage(page - 1).let { prev ->
      prev.endingSura == startAyah.sura && prev.endingAyah == startAyah.ayah
    }
    val lastContinues = page < quranInfo.numberOfPages && quranInfo.getVerseRangeForPage(page + 1).let { next ->
      next.startSura == endAyah.sura && next.startAyah == endAyah.ayah
    }
    val imageDir = quranFileUtils.getQuranImagesDirectory(quranScreenInfo.widthParam)
    val pageFile = File(imageDir, QuranFileUtils.getPageFileName(page))
    val inkProfiles = ImageWordBoundsEstimator.computeLineInkProfiles(pageFile, normalizedMap)
    return ImageWordBoundsEstimator.estimate(
      ayahCoordinates = normalizedMap,
      verses = verses,
      lineInkProfiles = inkProfiles,
      firstAyahContinuedFromPrevPage = firstContinued,
      lastAyahContinuesToNextPage = lastContinues
    )
  }

  private fun alignWithLines(ayahCoordinates: Map<String, List<AyahBounds>>): Map<String, List<AyahBounds>> {
    val lineBounds = ayahCoordinates.values
      .flatten()
      .groupBy { it.line }
      .mapValues { (_, bounds) -> bounds.fold(RectF()) { line, bound -> line + bound.bounds } }

    return ayahCoordinates.mapValues { (_, bounds) ->
      bounds.map { bound ->
        val line = lineBounds.getValue(bound.line)
        val ayahBounds = bound.bounds
        bound.withBounds(RectF(ayahBounds.left, line.top, ayahBounds.right, line.bottom))
      }
    }
  }

  private fun normalizeAyahBounds(ayahBounds: List<AyahBounds>): List<AyahBounds> {
    val total = ayahBounds.size
    if (total < 2) {
      return ayahBounds
    } else if (total < 3) {
      return consolidate(ayahBounds[0], ayahBounds[1])
    } else {
      val middle = ayahBounds[1]
      for (i in 2 until total - 1) {
        middle.engulf(ayahBounds[i])
      }

      var top = consolidate(ayahBounds[0], middle)
      val topSize = top.size
      // the first parameter is essentially middle (after its consolidation with the top line)
      val bottom = consolidate(top[topSize - 1], ayahBounds[total - 1])

      val result: MutableList<AyahBounds> = ArrayList()
      if (topSize == 1) {
        return bottom
      } else if (topSize + bottom.size > 4) {
        // this happens when a verse spans 3 incomplete lines (i.e. starts towards the end of
        // one line, takes one or more whole lines, and ends early on in the line). in this case,
        // just remove the duplicates.

        // add the first parts of top

        for (i in 0 until topSize - 1) {
          result.add(top[i])
        }

        // resolve the middle part which may overlap with bottom
        val lastTop = top[topSize - 1]
        val firstBottom = bottom[0]
        if (lastTop == firstBottom) {
          // only add one if they're both the same
          result.add(lastTop)
        } else {
          // if one contains the other, add the larger one
          val topRect = lastTop.bounds
          val bottomRect = firstBottom.bounds
          if (topRect.contains(bottomRect)) {
            result.add(lastTop)
          } else if (bottomRect.contains(topRect)) {
            result.add(firstBottom)
          } else {
            // otherwise add both
            result.add(lastTop)
            result.add(firstBottom)
          }
        }

        // add everything except the first bottom entry
        var i = 1
        val size = bottom.size
        while (i < size) {
          result.add(bottom[i])
          i++
        }
        return result
      } else {
        // re-consolidate top and middle again, since middle may have changed
        top = consolidate(top[0], bottom[0])
        result.addAll(top)
        if (bottom.size > 1) {
          result.add(bottom[1])
        }
        return result
      }
    }
  }

  private fun consolidate(top: AyahBounds, bottom: AyahBounds): List<AyahBounds> {
    var top = top
    var bottom = bottom
    val firstRect = top.bounds
    val lastRect = bottom.bounds

    var middle: AyahBounds? = null

    // only 2 lines - let's see if any of them are full lines
    val pageWidth = ayahInfoDatabaseProvider.getPageWidth()
    val threshold = (THRESHOLD_PERCENTAGE * pageWidth).toInt()

    val firstIsFullLine = abs((firstRect.right - lastRect.right).toDouble()) < threshold
    val secondIsFullLine = abs((firstRect.left - lastRect.left).toDouble()) < threshold
    if (firstIsFullLine && secondIsFullLine) {
      top.engulf(bottom)
      return listOf(top)
    } else if (firstIsFullLine) {
      lastRect.top = firstRect.bottom
      val bestStartOfLine =
        max(firstRect.right.toDouble(), lastRect.right.toDouble()).toFloat()
      firstRect.right = bestStartOfLine
      lastRect.right = bestStartOfLine

      top = top.withBounds(firstRect)
      bottom = bottom.withBounds(lastRect)
    } else if (secondIsFullLine) {
      firstRect.bottom = lastRect.top
      val bestEndOfLine =
        min(firstRect.left.toDouble(), lastRect.left.toDouble()).toFloat()
      firstRect.left = bestEndOfLine
      lastRect.left = bestEndOfLine

      top = top.withBounds(firstRect)
      bottom = bottom.withBounds(lastRect)
    } else {
      // neither one is a full line, let's generate a middle entry to join them if they have
      // anything in common (i.e. any part of them intersects)
      if (lastRect.left < firstRect.right) {
        val middleBounds = RectF(
          lastRect.left,  /* top= */
          firstRect.bottom,
          min(firstRect.right.toDouble(), lastRect.right.toDouble()).toFloat(),  /* bottom= */
          lastRect.top
        )
        middle = AyahBounds(top.line, top.position, middleBounds)
      }
    }

    val result: MutableList<AyahBounds> = ArrayList()
    result.add(top)
    if (middle != null) {
      result.add(middle)
    }
    result.add(bottom)
    return result
  }

  companion object {
    private const val THRESHOLD_PERCENTAGE = 0.015f
  }
}
