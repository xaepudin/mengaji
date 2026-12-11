package com.quran.labs.androidquran.ui.collection

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import androidx.annotation.ColorInt
import androidx.annotation.VisibleForTesting
import com.quran.data.model.SuraAyah
import com.quran.data.source.PageContentType
import com.quran.data.source.PageProvider
import com.quran.labs.androidquran.data.AyahInfoDatabaseHandler
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranScreenInfo
import com.quran.labs.androidquran.view.NightModeColorMatrix
import com.quran.page.common.data.AyahBounds
import com.quran.page.common.data.AyahMarkerLocation
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Renders cropped Mushaf page snippets for a set of ayahs on a single page from the user's active
 * Mushaf (supporting both [PageContentType.Line] and [PageContentType.Image]).
 *
 * Lines are rendered full-width from margin to margin: the target ayahs are drawn at full ink
 * opacity while surrounding context on partial first/last lines is softly dimmed ("Ghost Context")
 * so every line stays balanced with zero floating mid-line gaps or hard clipped edges.
 *
 * Returns `null` if the Mushaf's ayah coordinate database or page/line PNGs are not downloaded yet
 * so callers can fall back cleanly to Uthmani text rendering.
 */
class MushafAyahSnippetLoader(
  private val pageProvider: PageProvider,
  private val quranFileUtils: QuranFileUtils,
  private val quranScreenInfo: QuranScreenInfo
) {

  private val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(CACHE_SIZE_BYTES) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
  }

  private val arabicFormatter: NumberFormat = NumberFormat.getIntegerInstance(Locale("ar", "EG"))
  private var lineDbPath: String? = null
  private var lineDb: SQLiteDatabase? = null

  fun clear() {
    cache.evictAll()
    synchronized(this) {
      try {
        lineDb?.close()
      } catch (_: Exception) {
      }
      lineDb = null
      lineDbPath = null
    }
  }

  fun getCached(
    page: Int,
    ayahs: List<SuraAyah>,
    isNightMode: Boolean,
    highlightedAyah: SuraAyah? = null
  ): Bitmap? {
    val key = cacheKey(page, ayahs, isNightMode, highlightedAyah)
    return cache.get(key)?.takeIf { !it.isRecycled }
  }

  suspend fun loadSnippet(
    page: Int,
    ayahs: List<SuraAyah>,
    isNightMode: Boolean,
    @ColorInt inkColor: Int,
    highlightedAyah: SuraAyah? = null
  ): Bitmap? {
    if (ayahs.isEmpty()) return null
    val key = cacheKey(page, ayahs, isNightMode, highlightedAyah)
    cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

    val rendered = withContext(Dispatchers.IO) {
      try {
        when (pageProvider.getPageContentType()) {
          is PageContentType.Line -> renderLineByLineSnippet(
            page = page,
            ayahs = ayahs,
            isNightMode = isNightMode,
            inkColor = inkColor,
            highlightedAyah = highlightedAyah
          )
          PageContentType.Image -> renderImagePageSnippet(
            page = page,
            ayahs = ayahs,
            isNightMode = isNightMode,
            inkColor = inkColor,
            highlightedAyah = highlightedAyah
          )
        }
      } catch (e: Exception) {
        Timber.w(e, "Failed to render Mushaf snippet for page %d", page)
        null
      }
    }
    if (rendered != null) {
      cache.put(key, rendered)
    }
    return rendered
  }

  private fun cacheKey(
    page: Int,
    ayahs: List<SuraAyah>,
    isNightMode: Boolean,
    highlightedAyah: SuraAyah?
  ): String {
    val first = ayahs.first()
    val last = ayahs.last()
    val hl = highlightedAyah?.let { ":hl=${it.sura}:${it.ayah}" } ?: ""
    return "${pageProvider.pageType()}:$page:${first.sura}:${first.ayah}-${last.sura}:${last.ayah}:${ayahs.size}:$isNightMode$hl"
  }

  private fun openLineByLineDb(): SQLiteDatabase? {
    val file = quranFileUtils.ayahInfoFileDirectory()
    if (!file.exists()) return null
    synchronized(this) {
      if (lineDb?.isOpen == true && lineDbPath == file.absolutePath) {
        return lineDb
      }
      try {
        lineDb?.close()
      } catch (_: Exception) {
      }
      return try {
        val db = SQLiteDatabase.openDatabase(
          file.absolutePath,
          null,
          SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        lineDb = db
        lineDbPath = file.absolutePath
        db
      } catch (e: Exception) {
        Timber.w(e, "Unable to open line-by-line ayahinfo DB")
        null
      }
    }
  }

  private fun renderLineByLineSnippet(
    page: Int,
    ayahs: List<SuraAyah>,
    isNightMode: Boolean,
    @ColorInt inkColor: Int,
    highlightedAyah: SuraAyah?
  ): Bitmap? {
    val db = openLineByLineDb() ?: return null
    val targetSet = ayahs.toHashSet()
    val intervalsByLine = HashMap<Int, MutableList<Interval>>()
    val highlightIntervalsByLine = HashMap<Int, MutableList<Interval>>()

    db.rawQuery(
      "SELECT sura, ayah, line, left, right FROM ayah_highlights WHERE page = ? ORDER BY line ASC, left ASC",
      arrayOf(page.toString())
    ).use { cursor ->
      while (cursor.moveToNext()) {
        val sura = cursor.getInt(0)
        val ayah = cursor.getInt(1)
        val suraAyah = SuraAyah(sura, ayah)
        if (suraAyah !in targetSet) continue
        val lineId = cursor.getInt(2)
        val left = cursor.getFloat(3)
        val right = cursor.getFloat(4)
        if (right > left) {
          intervalsByLine.getOrPut(lineId) { mutableListOf() }.add(Interval(left, right))
          if (highlightedAyah != null && suraAyah == highlightedAyah) {
            highlightIntervalsByLine.getOrPut(lineId) { mutableListOf() }.add(Interval(left, right))
          }
        }
      }
    }

    if (intervalsByLine.isEmpty()) return null

    val markersByLine = HashMap<Int, MutableList<LineMarker>>()
    try {
      db.rawQuery(
        "SELECT sura, ayah, line, center_x, center_y FROM ayah_markers WHERE page = ?",
        arrayOf(page.toString())
      ).use { cursor ->
        while (cursor.moveToNext()) {
          val sura = cursor.getInt(0)
          val ayah = cursor.getInt(1)
          val lineId = cursor.getInt(2)
          if (lineId !in intervalsByLine) continue
          val cx = cursor.getFloat(3)
          val cy = cursor.getFloat(4)
          val isTarget = SuraAyah(sura, ayah) in targetSet
          markersByLine.getOrPut(lineId) { mutableListOf() }
            .add(LineMarker(ayah = ayah, centerX = cx, centerY = cy, isTarget = isTarget))
        }
      }
    } catch (_: Exception) {
      // Optional table; ignore if absent.
    }

    val sortedLines = intervalsByLine.keys.sorted()
    val pageDir = File(quranFileUtils.quranImagesDirectory(), page.toString())
    val decodedLines = ArrayList<Pair<Int, Bitmap>>(sortedLines.size)
    val decodeOpts = BitmapFactory.Options().apply {
      inPreferredConfig = Bitmap.Config.ARGB_8888
      inScaled = false
    }
    for (lineId in sortedLines) {
      val lineFile = File(pageDir, "${lineId + 1}.png")
      if (!lineFile.exists()) {
        decodedLines.forEach { it.second.recycle() }
        return null
      }
      val bmp = BitmapFactory.decodeFile(lineFile.absolutePath, decodeOpts)
      if (bmp == null) {
        decodedLines.forEach { it.second.recycle() }
        return null
      }
      decodedLines.add(lineId to bmp)
    }

    val lineWidth = decodedLines.maxOf { it.second.width }
    val lineHeight = decodedLines.maxOf { it.second.height }
    if (lineWidth <= 0 || lineHeight <= 0) {
      decodedLines.forEach { it.second.recycle() }
      return null
    }

    val pageType = pageProvider.pageType()
    val lineContentType = pageProvider.getPageContentType() as? PageContentType.Line
    val stepY = if (lineContentType != null && lineContentType.allowOverlapOfLines) {
      (lineHeight * 0.88f).toInt().coerceAtLeast(1)
    } else {
      lineHeight
    }
    val outHeight = lineHeight + (decodedLines.size - 1) * stepY
    val output = Bitmap.createBitmap(lineWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
      colorFilter = PorterDuffColorFilter(inkColor, PorterDuff.Mode.SRC_IN)
    }
    val ghostInkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
      colorFilter = PorterDuffColorFilter(inkColor, PorterDuff.Mode.SRC_IN)
      alpha = GHOST_CONTEXT_ALPHA
    }
    val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isNightMode) HIGHLIGHT_COLOR_NIGHT else HIGHLIGHT_COLOR_DAY
      style = Paint.Style.FILL
    }

    val markerColors = resolveLineMarkerColors(pageType, isNightMode)
    val markerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = markerColors.ringColor
      style = Paint.Style.STROKE
      strokeWidth = 0.003f * lineWidth
    }
    val markerInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = markerColors.innerColor
      style = Paint.Style.FILL
    }
    val markerTextPaint = Paint(
      Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG
    ).apply {
      color = markerColors.textColor
      textAlign = Paint.Align.CENTER
    }
    val ghostMarkerRingPaint = Paint(markerRingPaint).apply { alpha = GHOST_CONTEXT_ALPHA }
    val ghostMarkerInnerPaint = Paint(markerInnerPaint).apply { alpha = GHOST_CONTEXT_ALPHA }
    val ghostMarkerTextPaint = Paint(markerTextPaint).apply { alpha = GHOST_CONTEXT_ALPHA }

    val srcRect = Rect()
    val dstRect = Rect()
    val highlightRect = RectF()
    val highlightRadius = (lineHeight * 0.14f).coerceAtLeast(4f)

    try {
      decodedLines.forEachIndexed { idx, (lineId, bmp) ->
        val rawIntervals = intervalsByLine[lineId].orEmpty()
        val merged = mergeIntervals(rawIntervals, padding = 0.005f, minBound = 0f, maxBound = 1f)
        val ghostIntervals = complementIntervals(0f, 1f, merged)
        val topY = idx * stepY

        // Highlight active playback ayah behind ink so calligraphy remains razor-sharp.
        val hlRaw = highlightIntervalsByLine[lineId]
        if (!hlRaw.isNullOrEmpty()) {
          val hlMerged = mergeIntervals(hlRaw, padding = 0.005f, minBound = 0f, maxBound = 1f)
          for (interval in hlMerged) {
            highlightRect.set(
              interval.start * bmp.width,
              topY + bmp.height * 0.08f,
              interval.end * bmp.width,
              topY + bmp.height * 0.92f
            )
            canvas.drawRoundRect(highlightRect, highlightRadius, highlightRadius, highlightPaint)
          }
        }

        // Draw dimmed Ghost Context for non-collection words on the same line.
        for (interval in ghostIntervals) {
          val srcLeft = floor(interval.start * bmp.width).toInt().coerceIn(0, bmp.width)
          val srcRight = ceil(interval.end * bmp.width).toInt().coerceIn(srcLeft, bmp.width)
          if (srcRight <= srcLeft) continue
          srcRect.set(srcLeft, 0, srcRight, bmp.height)
          dstRect.set(srcLeft, topY, srcRight.coerceAtMost(lineWidth), topY + bmp.height)
          canvas.drawBitmap(bmp, srcRect, dstRect, ghostInkPaint)
        }

        // Draw target collection ayahs at full ink opacity.
        for (interval in merged) {
          val srcLeft = floor(interval.start * bmp.width).toInt().coerceIn(0, bmp.width)
          val srcRight = ceil(interval.end * bmp.width).toInt().coerceIn(srcLeft, bmp.width)
          if (srcRight <= srcLeft) continue
          srcRect.set(srcLeft, 0, srcRight, bmp.height)
          dstRect.set(srcLeft, topY, srcRight.coerceAtMost(lineWidth), topY + bmp.height)
          canvas.drawBitmap(bmp, srcRect, dstRect, inkPaint)
        }

        val markers = markersByLine[lineId].orEmpty()
        if (markers.isNotEmpty()) {
          val markerRadius = (0.025f * lineWidth).coerceAtLeast(8f)
          for (marker in markers) {
            val cx = marker.centerX * bmp.width
            val cy = topY + marker.centerY * bmp.height
            val innerPaint = if (marker.isTarget) markerInnerPaint else ghostMarkerInnerPaint
            val ringPaint = if (marker.isTarget) markerRingPaint else ghostMarkerRingPaint
            val textPaint = if (marker.isTarget) markerTextPaint else ghostMarkerTextPaint

            canvas.drawCircle(cx, cy, markerRadius, innerPaint)
            canvas.drawCircle(cx, cy, markerRadius, ringPaint)

            textPaint.textSize = lineWidth * if (marker.ayah > 100) 0.03f else 0.037f
            val yOffset = (textPaint.descent() - textPaint.ascent()) / 2f - textPaint.descent()
            canvas.drawText(
              arabicFormatter.format(marker.ayah),
              cx,
              cy + yOffset + 2f,
              textPaint
            )
          }
        }
      }
    } finally {
      decodedLines.forEach { it.second.recycle() }
    }
    return output
  }

  private fun renderImagePageSnippet(
    page: Int,
    ayahs: List<SuraAyah>,
    isNightMode: Boolean,
    @ColorInt inkColor: Int,
    highlightedAyah: SuraAyah?
  ): Bitmap? {
    val widthParam = quranScreenInfo.widthParam
    val imageDir = quranFileUtils.getQuranImagesDirectory(widthParam)
    val pageFile = File(imageDir, QuranFileUtils.getPageFileName(page))
    if (!pageFile.exists()) return null

    val dbName = quranFileUtils.getAyaPositionFileName(widthParam)
    val handler = AyahInfoDatabaseHandler.getAyahInfoDatabaseHandler(dbName, quranFileUtils)
      ?: return null

    val coords = handler.getVersesBoundsForPage(page).ayahCoordinates
    if (coords.isEmpty()) return null

    // Compute full page horizontal text column bounds so lines retain authentic Mushaf margins.
    var pageMinX = Float.MAX_VALUE
    var pageMaxX = 0f
    for (list in coords.values) {
      for (b in list) {
        pageMinX = min(pageMinX, b.bounds.left)
        pageMaxX = max(pageMaxX, b.bounds.right)
      }
    }

    val lineRects = HashMap<Int, MutableList<RectF>>()
    val highlightLineRects = HashMap<Int, MutableList<RectF>>()
    for (ayah in ayahs) {
      val list = coords["${ayah.sura}:${ayah.ayah}"] ?: continue
      val isHl = highlightedAyah != null && ayah == highlightedAyah
      for (b in list) {
        if (b.bounds.width() > 0f && b.bounds.height() > 0f) {
          val copy = RectF(b.bounds)
          lineRects.getOrPut(b.line) { mutableListOf() }.add(copy)
          if (isHl) {
            highlightLineRects.getOrPut(b.line) { mutableListOf() }.add(copy)
          }
        }
      }
    }
    if (lineRects.isEmpty()) return null

    // Inspect optional ayah markers (used by new_madani_1441) — include non-target markers for ghost context.
    val targetSet = ayahs.toHashSet()
    val pageMarkers: List<AyahMarkerLocation> = try {
      handler.getPageInfo(page, false).ayahMarkers
    } catch (_: Exception) {
      emptyList()
    }

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(pageFile.absolutePath, boundsOpts)
    val imgWidth = boundsOpts.outWidth
    val imgHeight = boundsOpts.outHeight
    if (imgWidth <= 0 || imgHeight <= 0) return null

    // Use a uniform horizontal column across all pages (3% margin, never clipping actual text)
    // so every card in a collection renders at identical scale and right-margin alignment.
    val uniformMargin = floor(imgWidth * 0.03f).toInt()
    val colLeft = min(uniformMargin, floor((pageMinX - 8f).coerceAtLeast(0f)).toInt())
    val colRight = max(
      imgWidth - uniformMargin,
      ceil((pageMaxX + 8f).coerceAtMost(imgWidth.toFloat())).toInt()
    )
    val outWidth = (colRight - colLeft).coerceAtLeast(1)

    val sortedLines = lineRects.keys.sorted()
    val lineBands = sortedLines.map { line ->
      val rects = lineRects.getValue(line)
      val rawTop = rects.minOf { it.top }
      val rawBottom = rects.maxOf { it.bottom }
      val lineH = (rawBottom - rawTop).coerceAtLeast(1f)
      val vPad = (lineH * 0.06f).coerceIn(2f, 10f)
      val top = floor((rawTop - vPad).coerceAtLeast(0f)).toInt()
      val bottom = ceil((rawBottom + vPad).coerceAtMost(imgHeight.toFloat())).toInt()
      val mergedX = mergeIntervals(
        rects.map { Interval(it.left, it.right) },
        padding = 4f,
        minBound = colLeft.toFloat(),
        maxBound = colRight.toFloat()
      )
      ImageLineBand(line = line, top = top, bottom = bottom, intervals = mergedX)
    }

    // Clamp adjacent bands so consecutive lines never overlap or cut each other.
    val adjustedBands = adjustVerticalBands(lineBands)
    val bandMinY = adjustedBands.minOf { it.top }
    val bandMaxY = adjustedBands.maxOf { it.bottom }
    if (bandMaxY <= bandMinY) return null

    // Decode only the vertical strip covering our target lines (saves memory & decode time).
    val stripRect = Rect(0, bandMinY, imgWidth, bandMaxY)
    val regionBitmap: Bitmap = try {
      val decoder = BitmapRegionDecoder.newInstance(pageFile.absolutePath, false)
      try {
        decoder.decodeRegion(
          stripRect,
          BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
          }
        )
      } finally {
        decoder.recycle()
      }
    } catch (_: Exception) {
      // Fallback to full decode if region decoder rejects format.
      val full = BitmapFactory.decodeFile(
        pageFile.absolutePath,
        BitmapFactory.Options().apply {
          inPreferredConfig = Bitmap.Config.ARGB_8888
          inScaled = false
        }
      ) ?: return null
      try {
        Bitmap.createBitmap(full, 0, bandMinY, imgWidth, bandMaxY - bandMinY)
      } finally {
        full.recycle()
      }
    } ?: return null

    val isTajweed = pageProvider.pageType().equals("tajweed", ignoreCase = true)
    val hasTransparentBg = isCornerTransparent(regionBitmap)

    val lineSpacingPx = 4
    val totalHeight = adjustedBands.sumOf { it.height } + (adjustedBands.size - 1) * lineSpacingPx
    if (totalHeight <= 0) {
      regionBitmap.recycle()
      return null
    }

    val output = Bitmap.createBitmap(outWidth, totalHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    when {
      isTajweed -> {
        if (isNightMode) {
          // Match dark card surface (#303030 -> brightness ~48) while preserving tajweed hues.
          drawPaint.colorFilter = ColorMatrixColorFilter(NightModeColorMatrix.create(235, 48))
        }
      }
      hasTransparentBg -> {
        drawPaint.colorFilter = PorterDuffColorFilter(inkColor, PorterDuff.Mode.SRC_IN)
      }
      isNightMode -> {
        drawPaint.colorFilter = ColorMatrixColorFilter(NightModeColorMatrix.create(240, 48))
      }
    }
    val ghostDrawPaint = Paint(drawPaint).apply {
      alpha = if (hasTransparentBg) GHOST_CONTEXT_ALPHA else GHOST_OPAQUE_ALPHA
    }
    val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isNightMode) HIGHLIGHT_COLOR_NIGHT else HIGHLIGHT_COLOR_DAY
      style = Paint.Style.FILL
    }

    val srcRect = Rect()
    val dstRect = Rect()
    val highlightRect = RectF()
    var cursorY = 0

    try {
      for (band in adjustedBands) {
        val bandH = band.height
        val srcTop = (band.top - bandMinY).coerceIn(0, regionBitmap.height)
        val srcBottom = (band.bottom - bandMinY).coerceIn(srcTop, regionBitmap.height)
        val ghostIntervals = complementIntervals(
          minBound = colLeft.toFloat(),
          maxBound = colRight.toFloat(),
          cutouts = band.intervals
        )
        val hlIntervals = highlightLineRects[band.line]?.let { rects ->
          mergeIntervals(
            rects.map { Interval(it.left, it.right) },
            padding = 4f,
            minBound = colLeft.toFloat(),
            maxBound = colRight.toFloat()
          )
        }.orEmpty()
        val hlRadius = (bandH * 0.14f).coerceAtLeast(4f)

        // For transparent PNGs, draw highlight behind the ink.
        if (hasTransparentBg && hlIntervals.isNotEmpty()) {
          for (interval in hlIntervals) {
            highlightRect.set(
              (interval.start - colLeft).coerceIn(0f, outWidth.toFloat()),
              cursorY + bandH * 0.06f,
              (interval.end - colLeft).coerceIn(0f, outWidth.toFloat()),
              cursorY + bandH * 0.94f
            )
            canvas.drawRoundRect(highlightRect, hlRadius, hlRadius, highlightPaint)
          }
        }

        // Draw dimmed Ghost Context for surrounding words on the same line.
        for (interval in ghostIntervals) {
          val srcLeft = floor(interval.start).toInt().coerceIn(0, regionBitmap.width)
          val srcRight = ceil(interval.end).toInt().coerceIn(srcLeft, regionBitmap.width)
          if (srcRight <= srcLeft || srcBottom <= srcTop) continue
          srcRect.set(srcLeft, srcTop, srcRight, srcBottom)
          val dstLeft = (srcLeft - colLeft).coerceIn(0, outWidth)
          val dstRight = (srcRight - colLeft).coerceIn(dstLeft, outWidth)
          dstRect.set(dstLeft, cursorY, dstRight, cursorY + (srcBottom - srcTop))
          canvas.drawBitmap(regionBitmap, srcRect, dstRect, ghostDrawPaint)
        }

        // Draw target collection ayahs at full opacity.
        for (interval in band.intervals) {
          val srcLeft = floor(interval.start).toInt().coerceIn(0, regionBitmap.width)
          val srcRight = ceil(interval.end).toInt().coerceIn(srcLeft, regionBitmap.width)
          if (srcRight <= srcLeft || srcBottom <= srcTop) continue
          srcRect.set(srcLeft, srcTop, srcRight, srcBottom)
          val dstLeft = (srcLeft - colLeft).coerceIn(0, outWidth)
          val dstRight = (srcRight - colLeft).coerceIn(dstLeft, outWidth)
          dstRect.set(dstLeft, cursorY, dstRight, cursorY + (srcBottom - srcTop))
          canvas.drawBitmap(regionBitmap, srcRect, dstRect, drawPaint)
        }

        // For opaque pages (e.g. Tajweed/classic), draw translucent highlight tint over the band.
        if (!hasTransparentBg && hlIntervals.isNotEmpty()) {
          for (interval in hlIntervals) {
            highlightRect.set(
              (interval.start - colLeft).coerceIn(0f, outWidth.toFloat()),
              cursorY + bandH * 0.06f,
              (interval.end - colLeft).coerceIn(0f, outWidth.toFloat()),
              cursorY + bandH * 0.94f
            )
            canvas.drawRoundRect(highlightRect, hlRadius, hlRadius, highlightPaint)
          }
        }

        // Draw optional separate verse markers inside this band if present.
        if (pageMarkers.isNotEmpty()) {
          val markerColors = resolveLineMarkerColors(pageProvider.pageType(), isNightMode)
          val markerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = markerColors.ringColor
            style = Paint.Style.STROKE
            strokeWidth = 0.003f * imgWidth
          }
          val markerInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = markerColors.innerColor
            style = Paint.Style.FILL
          }
          val markerRadius = (0.025f * imgWidth).coerceAtLeast(8f)
          val markerTextPaint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG
          ).apply {
            color = markerColors.textColor
            textAlign = Paint.Align.CENTER
          }
          val ghostRingPaint = Paint(markerRingPaint).apply { alpha = GHOST_CONTEXT_ALPHA }
          val ghostInnerPaint = Paint(markerInnerPaint).apply { alpha = GHOST_CONTEXT_ALPHA }
          val ghostTextPaint = Paint(markerTextPaint).apply { alpha = GHOST_CONTEXT_ALPHA }

          for (marker in pageMarkers) {
            if (marker.y in band.top..band.bottom) {
              val isTarget = SuraAyah(marker.sura, marker.ayah) in targetSet
              val cx = (marker.x - colLeft).toFloat()
              val cy = cursorY + (marker.y - band.top).toFloat()
              val inner = if (isTarget) markerInnerPaint else ghostInnerPaint
              val ring = if (isTarget) markerRingPaint else ghostRingPaint
              val text = if (isTarget) markerTextPaint else ghostTextPaint

              canvas.drawCircle(cx, cy, markerRadius, inner)
              canvas.drawCircle(cx, cy, markerRadius, ring)

              text.textSize = imgWidth * if (marker.ayah > 100) 0.03f else 0.037f
              val yOffset = (text.descent() - text.ascent()) / 2f - text.descent()
              canvas.drawText(
                arabicFormatter.format(marker.ayah),
                cx,
                cy + yOffset + 2f,
                text
              )
            }
          }
        }

        cursorY += bandH + lineSpacingPx
      }
    } finally {
      regionBitmap.recycle()
    }
    return output
  }

  private fun isCornerTransparent(bitmap: Bitmap): Boolean {
    if (!bitmap.hasAlpha() || bitmap.width <= 0 || bitmap.height <= 0) return false
    val samples = arrayOf(
      0 to 0,
      bitmap.width - 1 to 0,
      0 to bitmap.height - 1,
      bitmap.width - 1 to bitmap.height - 1
    )
    return samples.any { (x, y) -> Color.alpha(bitmap.getPixel(x, y)) < 16 }
  }

  private data class LineMarker(
    val ayah: Int,
    val centerX: Float,
    val centerY: Float,
    val isTarget: Boolean
  )

  private data class MarkerPalette(
    @ColorInt val ringColor: Int,
    @ColorInt val innerColor: Int,
    @ColorInt val textColor: Int
  )

  private fun resolveLineMarkerColors(pageType: String, isNightMode: Boolean): MarkerPalette {
    return if (pageType.contains("1439")) {
      if (isNightMode) {
        MarkerPalette(0xFF73AFFA.toInt(), 0xFF172554.toInt(), 0xFF73AFFA.toInt())
      } else {
        MarkerPalette(0xFF2563EB.toInt(), 0xFFEFF6FF.toInt(), 0xFF1D4ED8.toInt())
      }
    } else {
      if (isNightMode) {
        MarkerPalette(0xFF047857.toInt(), 0xFF022C22.toInt(), 0xFF34D399.toInt())
      } else {
        MarkerPalette(0xFF047857.toInt(), 0xFFECFDF5.toInt(), 0xFF047857.toInt())
      }
    }
  }

  @VisibleForTesting
  internal data class Interval(val start: Float, val end: Float)

  @VisibleForTesting
  internal data class ImageLineBand(
    val line: Int,
    val top: Int,
    val bottom: Int,
    val intervals: List<Interval>
  ) {
    val height: Int get() = (bottom - top).coerceAtLeast(0)
  }

  companion object {
    private const val GHOST_CONTEXT_ALPHA = 48
    private const val GHOST_OPAQUE_ALPHA = 56
    private const val HIGHLIGHT_COLOR_DAY = 0x38D4AF37
    private const val HIGHLIGHT_COLOR_NIGHT = 0x45D4AF37

    private val CACHE_SIZE_BYTES: Int = run {
      val maxMem = Runtime.getRuntime().maxMemory().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
      (maxMem / 10).coerceIn(4 * 1024 * 1024, 16 * 1024 * 1024)
    }

    /**
     * Returns the non-overlapping complement intervals of [cutouts] within `[minBound, maxBound]`.
     * Assumes [cutouts] are already sorted and non-overlapping (e.g. from [mergeIntervals]).
     */
    @VisibleForTesting
    internal fun complementIntervals(
      minBound: Float,
      maxBound: Float,
      cutouts: List<Interval>
    ): List<Interval> {
      if (maxBound <= minBound) return emptyList()
      if (cutouts.isEmpty()) return listOf(Interval(minBound, maxBound))
      val result = ArrayList<Interval>(cutouts.size + 1)
      var cursor = minBound
      for (cut in cutouts) {
        val start = cut.start.coerceIn(minBound, maxBound)
        val end = cut.end.coerceIn(minBound, maxBound)
        if (start > cursor) {
          result.add(Interval(cursor, start))
        }
        if (end > cursor) {
          cursor = end
        }
      }
      if (cursor < maxBound) {
        result.add(Interval(cursor, maxBound))
      }
      return result
    }

    /**
     * Pads and merges overlapping or adjacent horizontal intervals within `[minBound, maxBound]`.
     */
    @VisibleForTesting
    internal fun mergeIntervals(
      intervals: List<Interval>,
      padding: Float,
      minBound: Float,
      maxBound: Float
    ): List<Interval> {
      if (intervals.isEmpty()) return emptyList()
      val sorted = intervals
        .map {
          Interval(
            start = (it.start - padding).coerceIn(minBound, maxBound),
            end = (it.end + padding).coerceIn(minBound, maxBound)
          )
        }
        .filter { it.end > it.start }
        .sortedBy { it.start }
      if (sorted.isEmpty()) return emptyList()

      val merged = ArrayList<Interval>(sorted.size)
      var current = sorted[0]
      for (i in 1 until sorted.size) {
        val next = sorted[i]
        if (next.start <= current.end) {
          current = Interval(current.start, max(current.end, next.end))
        } else {
          merged.add(current)
          current = next
        }
      }
      merged.add(current)
      return merged
    }

    /**
     * For single-line RTL snippets that start partway from the right margin, returns the positive
     * X shift needed to align the snippet flush with the right edge of the content column.
     */
    @VisibleForTesting
    internal fun computeSingleLineRightShift(maxRight: Float, contentRight: Float): Float {
      return (contentRight - maxRight).coerceAtLeast(0f)
    }

    /**
     * Ensures consecutive vertical line bands never overlap due to vertical padding by splitting
     * any overlap at the midpoint.
     */
    @VisibleForTesting
    internal fun adjustVerticalBands(bands: List<ImageLineBand>): List<ImageLineBand> {
      if (bands.size <= 1) return bands
      val result = bands.toMutableList()
      for (i in 0 until result.lastIndex) {
        val cur = result[i]
        val next = result[i + 1]
        if (cur.bottom > next.top) {
          val mid = (cur.bottom + next.top) / 2
          result[i] = cur.copy(bottom = mid.coerceAtLeast(cur.top + 1))
          result[i + 1] = next.copy(top = mid.coerceAtMost(next.bottom - 1))
        }
      }
      return result
    }
  }
}
