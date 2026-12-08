package com.quran.labs.androidquran.ayahsearch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.style.ReplacementSpan

/**
 * Draws the End of Ayah ornament with the Arabic-Indic ayah number centered
 * inside it. Fonts do not consistently place digits inside U+06DD via text
 * shaping, so the number is overlaid on the ornament here.
 *
 * Reuses static [Typeface] and [Paint] instances to avoid allocations during `getSize()` / `draw()`.
 */
internal class AyahNumberSpan(private val number: String) : ReplacementSpan() {
  private val markerPaint = Paint()
  private val numberPaint = Paint()

  override fun getSize(
    paint: Paint,
    text: CharSequence,
    start: Int,
    end: Int,
    fm: Paint.FontMetricsInt?
  ): Int {
    markerPaint.set(paint)
    markerPaint.textSize = paint.textSize * MARKER_SCALE
    return markerPaint.measureText(MARKER).toInt()
  }

  override fun draw(
    canvas: Canvas,
    text: CharSequence,
    start: Int,
    end: Int,
    x: Float,
    top: Int,
    y: Int,
    bottom: Int,
    paint: Paint
  ) {
    markerPaint.set(paint)
    markerPaint.textSize = paint.textSize * MARKER_SCALE
    val markerWidth = markerPaint.measureText(MARKER)
    canvas.drawText(MARKER, x, y.toFloat(), markerPaint)

    numberPaint.set(paint)
    numberPaint.typeface = BOLD_SANS_TYPEFACE
    numberPaint.isFakeBoldText = true
    numberPaint.textSize = paint.textSize * NUMBER_SCALE
    numberPaint.textAlign = Paint.Align.CENTER

    val markerMetrics = markerPaint.fontMetrics
    val centerY = y + (markerMetrics.ascent + markerMetrics.descent) / 2f
    val numberMetrics = numberPaint.fontMetrics
    val numberBaseline = centerY - (numberMetrics.ascent + numberMetrics.descent) / 2f
    canvas.drawText(number, x + markerWidth / 2f, numberBaseline, numberPaint)
  }

  private companion object {
    const val MARKER = "\u06DD"
    const val MARKER_SCALE = 0.85f
    const val NUMBER_SCALE = 0.52f
    val BOLD_SANS_TYPEFACE: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
  }
}
