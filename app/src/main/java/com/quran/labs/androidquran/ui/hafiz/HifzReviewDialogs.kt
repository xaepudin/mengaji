package com.quran.labs.androidquran.ui.hafiz

import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.quran.labs.androidquran.R
import com.quran.mobile.collection.HifzProgressDao
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.MemorizedPage
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Dialogs for logging Hifz page reviews and bulk-marking page ranges. */
object HifzReviewDialogs {

  fun showPageReviewDialog(
    activity: FragmentActivity,
    dao: HifzProgressDao,
    page: Int,
    suraName: String,
    onOpenTracker: (() -> Unit)? = null
  ) {
    activity.lifecycleScope.launch {
      val current = dao.page(page)
      if (activity.isFinishing || activity.isDestroyed) return@launch

      val actions = mutableListOf<Pair<String, () -> Unit>>()
      actions += activity.getString(R.string.hifz_tracker_strength_solid) to {
        saveReview(activity, dao, page, strength = 3)
      }
      actions += activity.getString(R.string.hifz_tracker_strength_hesitated) to {
        saveReview(activity, dao, page, strength = 2)
      }
      actions += activity.getString(R.string.hifz_tracker_strength_needs_work) to {
        saveReview(activity, dao, page, strength = 1)
      }
      actions += activity.getString(R.string.hifz_tracker_status_learning) to {
        activity.lifecycleScope.launch {
          dao.markPages(listOf(page), HifzPageStatus.LEARNING)
          Toast.makeText(
            activity,
            activity.getString(R.string.hifz_tracker_log_saved, page),
            Toast.LENGTH_SHORT
          ).show()
        }
      }
      if (current != null) {
        actions += activity.getString(R.string.hifz_tracker_status_clear) to {
          activity.lifecycleScope.launch {
            dao.clearPages(listOf(page))
            Toast.makeText(
              activity,
              activity.getString(R.string.hifz_tracker_log_cleared, page),
              Toast.LENGTH_SHORT
            ).show()
          }
        }
      }
      if (onOpenTracker != null) {
        actions += activity.getString(R.string.hifz_tracker_open_tracker) to onOpenTracker
      }

      val title = activity.getString(R.string.hifz_tracker_log_title, page, suraName)
      val subtitle = current?.let { formatPageSummary(activity, it, System.currentTimeMillis()) }
      val fullTitle = if (subtitle != null) "$title\n$subtitle" else title

      AlertDialog.Builder(activity)
        .setTitle(fullTitle)
        .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
          actions.getOrNull(which)?.second?.invoke()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
    }
  }

  fun showMarkRangeDialog(
    activity: FragmentActivity,
    dao: HifzProgressDao,
    totalPages: Int
  ) {
    val density = activity.resources.displayMetrics.density
    val padH = (24 * density).toInt()
    val padV = (8 * density).toInt()

    val container = LinearLayout(activity).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(padH, padV, padH, padV)
    }
    val fromLabel = TextView(activity).apply {
      setText(R.string.hifz_tracker_range_from_page)
      textSize = 12.5f
    }
    val fromInput = EditText(activity).apply {
      inputType = InputType.TYPE_CLASS_NUMBER
      setText("1")
    }
    val toLabel = TextView(activity).apply {
      setText(R.string.hifz_tracker_range_to_page)
      textSize = 12.5f
      setPadding(0, padV, 0, 0)
    }
    val toInput = EditText(activity).apply {
      inputType = InputType.TYPE_CLASS_NUMBER
      setText(totalPages.toString())
    }
    container.addView(fromLabel)
    container.addView(fromInput)
    container.addView(toLabel)
    container.addView(toInput)

    fun parseRange(): IntRange? {
      val start = fromInput.text?.toString()?.toIntOrNull()?.coerceIn(1, totalPages) ?: return null
      val end = toInput.text?.toString()?.toIntOrNull()?.coerceIn(1, totalPages) ?: return null
      return minOf(start, end)..maxOf(start, end)
    }

    AlertDialog.Builder(activity)
      .setTitle(R.string.hifz_tracker_mark_range)
      .setView(container)
      .setPositiveButton(R.string.hifz_tracker_status_memorized) { _, _ ->
        val range = parseRange() ?: return@setPositiveButton
        activity.lifecycleScope.launch {
          dao.markPages(range.toList(), HifzPageStatus.MEMORIZED)
        }
      }
      .setNeutralButton(R.string.hifz_tracker_status_learning) { _, _ ->
        val range = parseRange() ?: return@setNeutralButton
        activity.lifecycleScope.launch {
          dao.markPages(range.toList(), HifzPageStatus.LEARNING)
        }
      }
      .setNegativeButton(android.R.string.cancel, null)
      .show()
  }

  fun formatPageSummary(activity: FragmentActivity, item: MemorizedPage, nowMillis: Long): String {
    if (item.status == HifzPageStatus.LEARNING) {
      return activity.getString(R.string.hifz_tracker_status_learning)
    }
    val statusPart = activity.getString(R.string.hifz_tracker_status_memorized)
    val reviewedPart = if (item.reviewCount > 0) {
      " · " + activity.getString(R.string.hifz_tracker_reviewed_count, item.reviewCount)
    } else {
      ""
    }
    val duePart = " · " + formatDueLabel(activity, item.nextReviewAt, nowMillis)
    return "$statusPart$reviewedPart$duePart"
  }

  fun formatDueLabel(activity: FragmentActivity, nextReviewAt: Long, nowMillis: Long): String {
    if (nextReviewAt <= 0L) return activity.getString(R.string.hifz_tracker_due_now)
    val diffDays = TimeUnit.MILLISECONDS.toDays(nextReviewAt - nowMillis)
    return when {
      nextReviewAt <= nowMillis -> {
        val overdue = TimeUnit.MILLISECONDS.toDays(nowMillis - nextReviewAt)
        if (overdue >= 1L) {
          activity.getString(R.string.hifz_tracker_overdue_days, overdue.toInt())
        } else {
          activity.getString(R.string.hifz_tracker_due_now)
        }
      }
      diffDays <= 0L -> activity.getString(R.string.hifz_tracker_due_in_days, 1)
      else -> activity.getString(R.string.hifz_tracker_due_in_days, diffDays.toInt())
    }
  }

  private fun saveReview(
    activity: FragmentActivity,
    dao: HifzProgressDao,
    page: Int,
    strength: Int
  ) {
    activity.lifecycleScope.launch {
      dao.logReview(page, strength)
      Toast.makeText(
        activity,
        activity.getString(R.string.hifz_tracker_log_saved, page),
        Toast.LENGTH_SHORT
      ).show()
    }
  }
}
