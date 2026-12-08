package com.quran.labs.androidquran.view

import android.content.Context
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.hypot

/**
 * Floating toolbar container that can be dragged freely anywhere on screen.
 *
 * Single taps on child buttons pass through normally; once finger movement exceeds
 * [ViewConfiguration.getScaledTouchSlop], the container intercepts the gesture and moves
 * smoothly under the user's finger.
 */
class DraggableMiniBarLayout @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
  defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
  private var downRawX = 0f
  private var downRawY = 0f
  private var startTranslationX = 0f
  private var startTranslationY = 0f
  private var isDragging = false

  var onDragStart: (() -> Unit)? = null
  var onDragMove: ((newTranslationX: Float, newTranslationY: Float) -> Unit)? = null
  var onDragEnd: (() -> Unit)? = null

  override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
    when (ev.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downRawX = ev.rawX
        downRawY = ev.rawY
        startTranslationX = translationX
        startTranslationY = translationY
        isDragging = false
        return false
      }

      MotionEvent.ACTION_MOVE -> {
        if (!isDragging && hypot(ev.rawX - downRawX, ev.rawY - downRawY) > touchSlop) {
          beginDrag()
          return true
        }
        return isDragging
      }

      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        isDragging = false
        return false
      }
    }
    return false
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downRawX = event.rawX
        downRawY = event.rawY
        startTranslationX = translationX
        startTranslationY = translationY
        isDragging = false
        return true
      }

      MotionEvent.ACTION_MOVE -> {
        val dx = event.rawX - downRawX
        val dy = event.rawY - downRawY
        if (!isDragging && hypot(dx, dy) > touchSlop) {
          beginDrag()
        }
        if (isDragging) {
          onDragMove?.invoke(startTranslationX + dx, startTranslationY + dy)
        }
        return true
      }

      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        if (isDragging) {
          isDragging = false
          parent?.requestDisallowInterceptTouchEvent(false)
          animate().scaleX(1f).scaleY(1f).setDuration(120).start()
          onDragEnd?.invoke()
          return true
        }
        return super.onTouchEvent(event)
      }
    }
    return super.onTouchEvent(event)
  }

  private fun beginDrag() {
    isDragging = true
    parent?.requestDisallowInterceptTouchEvent(true)
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    animate().scaleX(1.03f).scaleY(1.03f).setDuration(100).start()
    onDragStart?.invoke()
  }
}
