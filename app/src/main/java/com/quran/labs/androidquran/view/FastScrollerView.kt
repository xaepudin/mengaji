package com.quran.labs.androidquran.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.quran.labs.androidquran.R
import kotlin.math.roundToInt

/**
 * Calm, responsive edge scrubber for long [RecyclerView] lists (such as the 114-surah index).
 * Displays a draggable pill thumb on the trailing edge and a floating label bubble while dragging.
 */
class FastScrollerView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
  defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

  private val density = resources.displayMetrics.density
  private val thumbWidthIdle = 5f * density
  private val thumbWidthActive = 7f * density
  private val thumbHeight = 44f * density
  private val edgeMargin = 4f * density
  private val touchStripWidth = 36f * density
  private val verticalInset = 12f * density

  private val bubblePaddingH = 14f * density
  private val bubbleHeight = 36f * density
  private val bubbleMarginEnd = 16f * density
  private val bubbleCornerRadius = 18f * density

  private val idleThumbColor = ContextCompat.getColor(context, R.color.text_hint_color)
  private val activeThumbColor = ContextCompat.getColor(context, R.color.accent_navy_gold)
  private val bubbleTextColor = ContextCompat.getColor(context, android.R.color.white)

  private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    color = idleThumbColor
  }
  private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    color = activeThumbColor
  }
  private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = bubbleTextColor
    textSize = 13.5f * resources.displayMetrics.scaledDensity
    isFakeBoldText = true
  }

  private val thumbRect = RectF()
  private val bubbleRect = RectF()

  private var recyclerView: RecyclerView? = null
  private var sectionLabelProvider: ((Int) -> String?)? = null
  private var scrollFraction = 0f
  private var isDragging = false
  private var activeLabel: String? = null
  private var bottomExtraInset = 0f

  private val scrollListener = object : RecyclerView.OnScrollListener() {
    override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
      if (!isDragging) {
        updateFractionFromRecyclerView()
      }
    }
  }

  fun attachToRecyclerView(
    rv: RecyclerView,
    labelProvider: (position: Int) -> String?
  ) {
    recyclerView?.removeOnScrollListener(scrollListener)
    recyclerView = rv
    sectionLabelProvider = labelProvider
    rv.addOnScrollListener(scrollListener)
    updateFractionFromRecyclerView()
  }

  fun setBottomInsetPx(px: Int) {
    bottomExtraInset = px.toFloat()
    invalidate()
  }

  fun refresh() {
    updateFractionFromRecyclerView()
  }

  private fun isScrollable(): Boolean {
    val count = recyclerView?.adapter?.itemCount ?: 0
    return count >= MIN_ITEMS_FOR_SCROLLER
  }

  private fun updateFractionFromRecyclerView() {
    val rv = recyclerView ?: return
    if (!isScrollable()) {
      visibility = GONE
      return
    }
    visibility = VISIBLE
    val range = rv.computeVerticalScrollRange() - rv.computeVerticalScrollExtent()
    scrollFraction = if (range > 0) {
      (rv.computeVerticalScrollOffset().toFloat() / range.toFloat()).coerceIn(0f, 1f)
    } else {
      0f
    }
    invalidate()
  }

  private fun trackTop(): Float = verticalInset
  private fun trackBottom(): Float =
    (height - verticalInset - bottomExtraInset - thumbHeight).coerceAtLeast(trackTop())

  private fun thumbTopY(): Float {
    val top = trackTop()
    val span = (trackBottom() - top).coerceAtLeast(0f)
    return top + span * scrollFraction
  }

  private fun isRtlLayout(): Boolean = layoutDirection == LAYOUT_DIRECTION_RTL

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    if (!isScrollable() || height <= 0 || width <= 0) return

    val thumbW = if (isDragging) thumbWidthActive else thumbWidthIdle
    val top = thumbTopY()
    val rtl = isRtlLayout()
    val thumbLeft = if (rtl) edgeMargin else width - edgeMargin - thumbW
    val thumbRight = thumbLeft + thumbW

    thumbPaint.color = if (isDragging) activeThumbColor else idleThumbColor
    thumbPaint.alpha = if (isDragging) 255 else 155
    thumbRect.set(thumbLeft, top, thumbRight, top + thumbHeight)
    canvas.drawRoundRect(thumbRect, thumbW / 2f, thumbW / 2f, thumbPaint)

    val label = activeLabel
    if (isDragging && !label.isNullOrBlank()) {
      val textWidth = bubbleTextPaint.measureText(label)
      val bubbleW = textWidth + bubblePaddingH * 2f
      val bubbleCenterY = (top + thumbHeight / 2f).coerceIn(
        bubbleHeight / 2f + verticalInset,
        (height - bottomExtraInset - bubbleHeight / 2f - verticalInset).coerceAtLeast(bubbleHeight / 2f + verticalInset)
      )
      val bTop = bubbleCenterY - bubbleHeight / 2f
      val bBottom = bTop + bubbleHeight
      val bLeft = if (rtl) {
        thumbRight + bubbleMarginEnd
      } else {
        (thumbLeft - bubbleMarginEnd - bubbleW).coerceAtLeast(verticalInset)
      }
      val bRight = bLeft + bubbleW

      bubbleRect.set(bLeft, bTop, bRight, bBottom)
      canvas.drawRoundRect(bubbleRect, bubbleCornerRadius, bubbleCornerRadius, bubblePaint)

      val fm = bubbleTextPaint.fontMetrics
      val textBaseline = bubbleCenterY - (fm.ascent + fm.descent) / 2f
      canvas.drawText(label, bLeft + bubblePaddingH, textBaseline, bubbleTextPaint)
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!isScrollable()) return false
    val rtl = isRtlLayout()
    val inStrip = if (rtl) {
      event.x <= touchStripWidth
    } else {
      event.x >= width - touchStripWidth
    }

    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        if (!inStrip) return false
        isDragging = true
        parent?.requestDisallowInterceptTouchEvent(true)
        scrollToTouchY(event.y)
        return true
      }

      MotionEvent.ACTION_MOVE -> {
        if (!isDragging) return false
        scrollToTouchY(event.y)
        return true
      }

      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        if (!isDragging) return false
        isDragging = false
        activeLabel = null
        parent?.requestDisallowInterceptTouchEvent(false)
        invalidate()
        return true
      }
    }
    return isDragging
  }

  private fun scrollToTouchY(touchY: Float) {
    val rv = recyclerView ?: return
    val itemCount = rv.adapter?.itemCount ?: 0
    if (itemCount <= 1) return

    val top = trackTop()
    val span = (trackBottom() - top).coerceAtLeast(1f)
    val centeredY = touchY - thumbHeight / 2f
    scrollFraction = ((centeredY - top) / span).coerceIn(0f, 1f)

    val targetPos = (scrollFraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
    val lm = rv.layoutManager as? LinearLayoutManager
    if (lm != null) {
      lm.scrollToPositionWithOffset(targetPos, 0)
    } else {
      rv.scrollToPosition(targetPos)
    }
    activeLabel = sectionLabelProvider?.invoke(targetPos)
    invalidate()
  }

  companion object {
    private const val MIN_ITEMS_FOR_SCROLLER = 12
  }
}
