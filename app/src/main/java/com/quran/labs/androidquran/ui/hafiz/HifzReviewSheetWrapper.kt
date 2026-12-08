package com.quran.labs.androidquran.ui.hafiz

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.HifzProgressDao
import com.quran.mobile.collection.model.HifzPageStatus
import kotlinx.coroutines.launch

/**
 * Structured Material 3 bottom sheet for logging Muraja'ah reviews and updating a page's Hifz
 * memorization status, styled consistently with [HafizOptionsSheetWrapper].
 */
class HifzReviewSheetWrapper(
  context: Context,
  private val activity: FragmentActivity,
  private val quranSettings: QuranSettings,
  private val hifzProgressDao: HifzProgressDao,
  private val page: Int,
  private val suraName: String,
  private val onOpenTracker: (() -> Unit)?,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        HifzReviewModalSheet()
      }
    }
    addView(composeView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
  }

  private fun dispatchDismissOnce() {
    if (!hasDismissed) {
      hasDismissed = true
      onDismissed()
    }
  }

  @Composable
  private fun HifzReviewModalSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val useDark = isSystemInDarkTheme() || quranSettings.isNightMode
    val currentPageState by hifzProgressDao.pageFlow(page).collectAsState(initial = null)

    fun closeSheet(afterClose: (() -> Unit)? = null) {
      scope.launch {
        try {
          sheetState.hide()
        } finally {
          dispatchDismissOnce()
          afterClose?.invoke()
        }
      }
    }

    QuranTheme(useDarkTheme = useDark) {
      ModalBottomSheet(
        onDismissRequest = { dispatchDismissOnce() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
          // Header: Page + Surah + status badge + close button
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.hifz_tracker_log_title, page, suraName),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
              )
              Spacer(modifier = Modifier.height(4.dp))
              val statusText = currentPageState?.let {
                HifzReviewDialogs.formatPageSummary(activity, it, System.currentTimeMillis())
              } ?: stringResource(R.string.hifz_review_not_tracked)
              val badgeBg = when (currentPageState?.status) {
                HifzPageStatus.MEMORIZED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                HifzPageStatus.LEARNING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                null -> MaterialTheme.colorScheme.surfaceVariant
              }
              val badgeText = when (currentPageState?.status) {
                HifzPageStatus.MEMORIZED -> MaterialTheme.colorScheme.primary
                HifzPageStatus.LEARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                null -> MaterialTheme.colorScheme.onSurfaceVariant
              }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBg
              ) {
                Text(
                  text = statusText,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                  color = badgeText,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
            IconButton(onClick = { closeSheet() }) {
              Icon(
                imageVector = QuranIcons.Close,
                contentDescription = stringResource(R.string.hafiz_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Section 1: Primary Muraja'ah review choices with clear meaning
          SectionHeader(stringResource(R.string.hifz_review_section_log))
          Spacer(modifier = Modifier.height(8.dp))

          val solidDot = if (useDark) Color(0xFF81C784) else Color(0xFF2E7D32)
          val hesitatedDot = if (useDark) Color(0xFFFFD54F) else Color(0xFFC79200)
          val needsWorkDot = if (useDark) Color(0xFFEF9A9A) else Color(0xFFC62828)

          val activeStrength = if (currentPageState?.status == HifzPageStatus.MEMORIZED) {
            currentPageState?.strength
          } else {
            null
          }

          ReviewOptionCard(
            dotColor = solidDot,
            title = stringResource(R.string.hifz_review_solid_title),
            subtitle = stringResource(R.string.hifz_review_solid_desc),
            highlighted = activeStrength == 3,
            onClick = {
              activity.lifecycleScope.launch {
                hifzProgressDao.logReview(page, strength = 3)
                Toast.makeText(
                  activity,
                  activity.getString(R.string.hifz_tracker_log_saved, page),
                  Toast.LENGTH_SHORT
                ).show()
              }
              closeSheet()
            }
          )
          Spacer(modifier = Modifier.height(8.dp))
          ReviewOptionCard(
            dotColor = hesitatedDot,
            title = stringResource(R.string.hifz_review_hesitated_title),
            subtitle = stringResource(R.string.hifz_review_hesitated_desc),
            highlighted = activeStrength == 2,
            onClick = {
              activity.lifecycleScope.launch {
                hifzProgressDao.logReview(page, strength = 2)
                Toast.makeText(
                  activity,
                  activity.getString(R.string.hifz_tracker_log_saved, page),
                  Toast.LENGTH_SHORT
                ).show()
              }
              closeSheet()
            }
          )
          Spacer(modifier = Modifier.height(8.dp))
          ReviewOptionCard(
            dotColor = needsWorkDot,
            title = stringResource(R.string.hifz_review_needs_work_title),
            subtitle = stringResource(R.string.hifz_review_needs_work_desc),
            highlighted = activeStrength == 1,
            onClick = {
              activity.lifecycleScope.launch {
                hifzProgressDao.logReview(page, strength = 1)
                Toast.makeText(
                  activity,
                  activity.getString(R.string.hifz_tracker_log_saved, page),
                  Toast.LENGTH_SHORT
                ).show()
              }
              closeSheet()
            }
          )

          Spacer(modifier = Modifier.height(16.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(12.dp))

          // Section 2: Secondary page status actions
          SectionHeader(stringResource(R.string.hifz_review_section_status))
          Spacer(modifier = Modifier.height(6.dp))

          SecondaryStatusRow(
            title = stringResource(R.string.hifz_tracker_status_learning),
            subtitle = stringResource(R.string.hifz_review_learning_desc),
            isDestructive = false,
            onClick = {
              activity.lifecycleScope.launch {
                hifzProgressDao.markPages(listOf(page), HifzPageStatus.LEARNING)
                Toast.makeText(
                  activity,
                  activity.getString(R.string.hifz_tracker_log_saved, page),
                  Toast.LENGTH_SHORT
                ).show()
              }
              closeSheet()
            }
          )

          if (currentPageState != null) {
            SecondaryStatusRow(
              title = stringResource(R.string.hifz_review_clear_title),
              subtitle = stringResource(R.string.hifz_review_clear_desc),
              isDestructive = true,
              onClick = {
                activity.lifecycleScope.launch {
                  hifzProgressDao.clearPages(listOf(page))
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_tracker_log_cleared, page),
                    Toast.LENGTH_SHORT
                  ).show()
                }
                closeSheet()
              }
            )
          }

          // Footer: Distinct navigation link to the full Memorization Tracker
          if (onOpenTracker != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { closeSheet(afterClose = onOpenTracker) }
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = stringResource(R.string.hifz_tracker_open_tracker),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f)
                )
                Icon(
                  imageVector = QuranIcons.ChevronRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      }
    }
  }

  @Composable
  private fun SectionHeader(title: String) {
    Text(
      text = title.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }

  @Composable
  private fun ReviewOptionCard(
    dotColor: Color,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit
  ) {
    val border = if (highlighted) {
      BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
      BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val containerColor = if (highlighted) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
      MaterialTheme.colorScheme.surface
    }

    Surface(
      shape = RoundedCornerShape(12.dp),
      border = border,
      color = containerColor,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(dotColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }

  @Composable
  private fun SecondaryStatusRow(
    title: String,
    subtitle: String,
    isDestructive: Boolean,
    onClick: () -> Unit
  ) {
    val titleColor = if (isDestructive) {
      MaterialTheme.colorScheme.error
    } else {
      MaterialTheme.colorScheme.onSurface
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 10.dp)
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = titleColor
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }

  companion object {
    fun show(
      activity: FragmentActivity,
      quranSettings: QuranSettings,
      hifzProgressDao: HifzProgressDao,
      page: Int,
      suraName: String,
      onOpenTracker: (() -> Unit)? = null,
      hostContainer: ViewGroup? = null,
      onDismissed: () -> Unit = {}
    ) {
      val container = hostContainer ?: activity.findViewById(android.R.id.content)
      lateinit var wrapper: HifzReviewSheetWrapper
      wrapper = HifzReviewSheetWrapper(
        context = activity,
        activity = activity,
        quranSettings = quranSettings,
        hifzProgressDao = hifzProgressDao,
        page = page,
        suraName = suraName,
        onOpenTracker = onOpenTracker,
        onDismissed = {
          container.removeView(wrapper)
          onDismissed()
        }
      )
      container.addView(
        wrapper,
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
      )
    }
  }
}
