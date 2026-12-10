package com.quran.labs.androidquran.extra.feature.linebyline.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.quran.data.model.SuraAyah
import com.quran.data.source.PageContentType
import kotlin.math.abs
import kotlin.math.ceil
import com.quran.labs.androidquran.extra.feature.linebyline.model.HighlightType
import com.quran.labs.androidquran.extra.feature.linebyline.model.LineModel
import com.quran.labs.androidquran.extra.feature.linebyline.model.PageInfo
import com.quran.labs.androidquran.extra.feature.linebyline.ui.modifier.pageGradient
import com.quran.mobile.linebyline.data.dao.AyahHighlight
import com.quran.mobile.linebyline.data.dao.AyahMarkerInfo
import com.quran.mobile.linebyline.data.dao.SuraHeader
import com.quran.mobile.linebyline.ui.renderer.composable.QuranLineLayout
import com.quran.mobile.linebyline.ui.renderer.composable.QuranPageLayout
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

@Composable
fun QuranPage(
  pageInfo: PageInfo,
  pageContentType: PageContentType,
  isScrollable: Boolean,
  headerComposable: @Composable () -> Unit,
  footerComposable: @Composable () -> Unit,
  quranLineComposable: @Composable (LineModel) -> Unit,
  suraHeaderComposable: @Composable (SuraHeader) -> Unit,
  ayahMarkerInfoComposable: @Composable (AyahMarkerInfo) -> Unit,
  highlightComposable: @Composable (AyahHighlight, Color) -> Unit,
  readingBookmarkComposable: @Composable (AyahHighlight, ImmutableList<Color>) -> Unit,
  sidelinesComposable: @Composable () -> Unit,
  onPagePositioned: (Float, Float, Int, Int) -> Unit,
  onTap: (Float, Float) -> Unit,
  onSelectionStart: (Float, Float) -> Unit,
  onSelectionModified: (Float, Float) -> Unit,
  onSelectionEnd: () -> Unit,
  modifier: Modifier = Modifier,
  isNightMode: Boolean = false,
  backgroundColor: Color? = null,
  isHifzEnabled: Boolean = false,
  isHifzSwipeEnabled: Boolean = false,
  onHifzSwipe: (Boolean) -> Unit = {}
) {
  val mod = if (backgroundColor != null) {
    modifier.background(backgroundColor)
  } else {
    val skip = pageInfo.skippedPageCount
    val target = skip % 2
    modifier.pageGradient(pageInfo.page % 2 == target)
  }

  val scrollState = rememberScrollState()
  val coroutineScope = rememberCoroutineScope()

  LaunchedEffect(key1 = pageInfo.targetScrollPosition) {
    if (pageInfo.targetScrollPosition >= 0 && pageInfo.targetScrollPosition != scrollState.value) {
      coroutineScope.launch {
        scrollState.animateScrollTo(pageInfo.targetScrollPosition)
      }
    }
  }

  val ratio = (pageContentType as PageContentType.Line).ratio
  val allowLinesToOverlap = pageContentType.allowOverlapOfLines
  Box(modifier = mod.fillMaxSize()) {
    QuranPageLayout(
      pageInfo.page,
      isScrollable = isScrollable,
      scrollState = scrollState,
      showSidelines = pageInfo.showSidelines,
      header = headerComposable,
      footer = footerComposable,
      sidelines = sidelinesComposable
    ) {
      Box {
        // highlights that act as a background are painted before the lines are drawn
        pageInfo.ayahHighlights
          .filter { it.highlightType.isUnderText }
          .forEach { highlightAyah ->
            val color = highlightAyah.highlightType.paintColor(isNightMode)
            highlightAyah.ayahHighlights.forEach { highlightComposable(it, color) }
          }

        pageInfo.readingBookmarks.forEach { readingBookmark ->
          val colors = readingBookmark.slots.map { it.paintColor(isNightMode) }.toImmutableList()
          readingBookmark.ayahHighlights.forEach { readingBookmarkComposable(it, colors) }
        }

        val hifzCoverHighlight = pageInfo.ayahHighlights
          .firstOrNull { it.highlightType is HighlightType.HifzCover }
        val hifzCoverSpec = hifzCoverHighlight?.highlightType as? HighlightType.HifzCover
        val hifzCoverRects = hifzCoverHighlight?.ayahHighlights.orEmpty()
        val hifzCoverStyleKey = hifzCoverSpec?.coverStyleKey ?: "blank"
        val useNativeComposeBlur = hifzCoverStyleKey == "blur" &&
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val hifzTintColor = if (isNightMode) Color(0x26FFFFFF) else Color(0x1E212529)
        val hifzBlurVeilColor = if (isNightMode) Color(0x14FFFFFF) else Color(0x0E212529)
        val hifzMaskModifier = if (hifzCoverRects.isNotEmpty()) {
          Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
              drawContent()
              val lineHeight = size.width * ratio
              val lastLineIndex = 14f
              val lineHeightWithoutOverlap = (size.height - lineHeight) / lastLineIndex
              val yStart = (lineHeight - lineHeightWithoutOverlap) / 2f
              val cornerPx = 6.dp.toPx()
              val vInsetPx = 2.dp.toPx()
              hifzCoverRects.forEach { rect ->
                val x = rect.left * size.width
                val width = ceil((rect.right - rect.left) * size.width)
                val top = if (rect.lineId == 0) {
                  0f
                } else {
                  yStart + lineHeightWithoutOverlap * rect.lineId
                }
                val bottom = if (rect.lineId >= 14) {
                  size.height
                } else {
                  yStart + lineHeightWithoutOverlap * (rect.lineId + 1)
                }
                val height = (bottom - top).coerceAtLeast(0f)
                drawRect(
                  color = Color.Black,
                  topLeft = Offset(x, top),
                  size = Size(width, height),
                  blendMode = BlendMode.Clear
                )
                if (hifzCoverStyleKey == "tint" || (hifzCoverStyleKey == "blur" && !useNativeComposeBlur)) {
                  val inset = if (height > vInsetPx * 4f) vInsetPx else 0f
                  drawRoundRect(
                    color = hifzTintColor,
                    topLeft = Offset(x, top + inset),
                    size = Size(width, (height - inset * 2f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                  )
                }
              }
            }
        } else {
          Modifier
        }

        val haptic = LocalHapticFeedback.current
        val hifzSwipeModifier = if (isHifzSwipeEnabled && !isScrollable) {
          Modifier.pointerInput(Unit) {
            val minSwipePx = 48.dp.toPx()
            var totalDragY = 0f
            detectVerticalDragGestures(
              onDragStart = { totalDragY = 0f },
              onDragCancel = { totalDragY = 0f },
              onDragEnd = {
                if (abs(totalDragY) >= minSwipePx) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onHifzSwipe(totalDragY > 0f)
                }
                totalDragY = 0f
              }
            ) { change, dragAmount ->
              change.consume()
              totalDragY += dragAmount
            }
          }
        } else {
          Modifier
        }

        QuranLineLayout(
          lineHeightWidthRatio = ratio,
          allowLinesToOverlap = allowLinesToOverlap,
          modifier = hifzMaskModifier
            .then(hifzSwipeModifier)
            .pointerInput(Unit) {
              detectTapGestures(
                onTap = { offset -> onTap(offset.x, offset.y) }
              )
            }
            .pointerInput(isHifzEnabled) {
              detectDragGesturesAfterLongPress(
                onDragStart = {
                  if (isHifzEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  }
                  onSelectionStart(it.x, it.y)
                },
                onDragEnd = { onSelectionEnd() },
                onDragCancel = { onSelectionEnd() }
              ) { change, dragAmount ->
                change.consume()
                onSelectionModified(dragAmount.x, dragAmount.y)
              }
            }
            .onGloballyPositioned {
              val position = it.positionInWindow()
              onPagePositioned(position.x, position.y, it.size.width, it.size.height)
            }
        ) {
          pageInfo.lineModels.forEach { lineInfo ->
            Box {
              val lineId = lineInfo.lineId
              quranLineComposable(lineInfo)

              // Sura Headers
              val suraHeaders = pageInfo.suraHeaders.filter { it.lineId == lineId }
              suraHeaders.forEach {
                suraHeaderComposable(it)
              }
            }
          }
        }

        if (useNativeComposeBlur && hifzCoverRects.isNotEmpty()) {
          QuranLineLayout(
            lineHeightWidthRatio = ratio,
            allowLinesToOverlap = allowLinesToOverlap,
            modifier = Modifier
              .drawWithContent {
                val lineHeight = size.width * ratio
                val lastLineIndex = 14f
                val lineHeightWithoutOverlap = (size.height - lineHeight) / lastLineIndex
                val yStart = (lineHeight - lineHeightWithoutOverlap) / 2f
                val cornerPx = 6.dp.toPx()
                val vInsetPx = 2.dp.toPx()
                val clip = Path()
                hifzCoverRects.forEach { rect ->
                  val x = rect.left * size.width
                  val width = ceil((rect.right - rect.left) * size.width)
                  val top = if (rect.lineId == 0) {
                    0f
                  } else {
                    yStart + lineHeightWithoutOverlap * rect.lineId
                  }
                  val bottom = if (rect.lineId >= 14) {
                    size.height
                  } else {
                    yStart + lineHeightWithoutOverlap * (rect.lineId + 1)
                  }
                  val height = (bottom - top).coerceAtLeast(0f)
                  val inset = if (height > vInsetPx * 4f) vInsetPx else 0f
                  clip.addRoundRect(
                    RoundRect(
                      rect = Rect(x, top + inset, x + width, (bottom - inset).coerceAtLeast(top + inset)),
                      cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )
                  )
                }
                clipPath(clip) {
                  drawPath(clip, color = hifzBlurVeilColor)
                  this@drawWithContent.drawContent()
                }
              }
              .blur(10.dp)
          ) {
            pageInfo.lineModels.forEach { lineInfo ->
              Box {
                quranLineComposable(lineInfo)
              }
            }
          }
        }

        // highlights and ayah markers all overlay the QuranLineLayout
        val hideMarkersForHiddenAyahs = hifzCoverSpec != null && !hifzCoverSpec.showAyahNumbers
        val hiddenAyahSet = hifzCoverSpec?.hiddenAyahs.orEmpty()

        pageInfo.lineModels.forEach { lineInfo ->
          val lineId = lineInfo.lineId

          pageInfo.ayahMarkers
            .filter { marker ->
              marker.lineId == lineId &&
                  (!hideMarkersForHiddenAyahs || SuraAyah(marker.sura, marker.ayah) !in hiddenAyahSet)
            }
            .forEach { ayahMarkerInfoComposable(it) }

          // Other overlay highlights (Selection, Audio, Bookmark)
          val highlights = pageInfo.ayahHighlights.filter { highlightAyah ->
            !highlightAyah.highlightType.isUnderText &&
                highlightAyah.highlightType !is HighlightType.HifzCover &&
                highlightAyah.ayahHighlights.any { it.lineId == lineId }
          }
          highlights.forEach { highlightAyah ->
            val color = highlightAyah.highlightType.paintColor(isNightMode)
            highlightAyah.ayahHighlights
              .filter { it.lineId == lineId }
              .forEach {
                highlightComposable(it, color)
              }
          }
        }
      }
    }
  }
}
