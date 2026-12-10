@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.quran.labs.androidquran.ui.hafiz

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import kotlinx.coroutines.launch

/**
 * In-reader Hifz review bottom sheet connected to user-curated [HifzEntry] targets.
 *
 * - When the current page belongs to one or more Hifz entries, lets the user log a Muraja'ah review
 *   directly on that entry.
 * - When the current page isn't tracked yet, offers 1-tap quick add for the current Surah or Page
 *   plus a direct shortcut to the dedicated Hifz tab.
 */
class HifzPageReviewSheetWrapper(
  context: Context,
  private val activity: FragmentActivity,
  private val quranSettings: QuranSettings,
  private val hifzEntryDao: HifzEntryDao,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  private val page: Int,
  private val onOpenHifzTab: () -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        PageReviewSheet()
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
  private fun PageReviewSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val useDark = isSystemInDarkTheme() || quranSettings.isNightMode
    val matchingEntries by hifzEntryDao.entriesCoveringPageFlow(page).collectAsState(initial = emptyList())
    var selectedEntryId by remember { mutableLongStateOf(-1L) }

    val activeEntry: HifzEntry? = remember(matchingEntries, selectedEntryId) {
      matchingEntries.firstOrNull { it.id == selectedEntryId } ?: matchingEntries.firstOrNull()
    }

    val currentSura = remember(page) { quranInfo.getSuraOnPage(page).coerceIn(1, 114) }
    val currentSuraName = remember(currentSura) {
      quranDisplayData.getSuraName(activity, currentSura, false)
    }
    val currentJuz = remember(page) { quranInfo.getJuzForDisplayFromPage(page).coerceIn(1, 30) }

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
          if (activeEntry == null) {
            // Page is not part of any explicit Hifz target yet
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.hifz_page_not_in_list_title),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = stringResource(R.string.hifz_tracker_log_title, page, currentSuraName),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              IconButton(onClick = { closeSheet() }) {
                Icon(
                  imageVector = QuranIcons.Close,
                  contentDescription = stringResource(R.string.hafiz_close),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = stringResource(R.string.hifz_page_not_in_list_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
              onClick = {
                activity.lifecycleScope.launch {
                  val maxAyah = quranInfo.getNumberOfAyahs(currentSura)
                  val pStart = quranInfo.getPageFromSuraAyah(currentSura, 1)
                  val pEnd = quranInfo.getPageFromSuraAyah(currentSura, maxAyah)
                  val newId = hifzEntryDao.addEntry(
                    title = currentSuraName,
                    targetType = HifzTargetType.SURAH,
                    start = SuraAyah(currentSura, 1),
                    end = SuraAyah(currentSura, maxAyah),
                    startPage = pStart,
                    endPage = pEnd,
                    status = HifzPageStatus.LEARNING
                  )
                  selectedEntryId = newId
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_added, currentSuraName),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_add_24),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.hifz_quick_add_surah, currentSuraName))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
              onClick = {
                activity.lifecycleScope.launch {
                  val bounds = resolveJuzBounds(quranInfo, currentJuz)
                  val title = activity.getString(R.string.hifz_juz_title, bounds.juz)
                  val newId = hifzEntryDao.addEntry(
                    title = title,
                    targetType = HifzTargetType.JUZ,
                    start = bounds.start,
                    end = bounds.end,
                    startPage = bounds.startPage,
                    endPage = bounds.endPage,
                    status = HifzPageStatus.LEARNING
                  )
                  selectedEntryId = newId
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_added, title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_add_24),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.hifz_quick_add_juz, currentJuz))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
              onClick = {
                activity.lifecycleScope.launch {
                  val range = quranInfo.getVerseRangeForPage(page)
                  val title = formatHifzPageRange(activity, page, page)
                  val newId = hifzEntryDao.addEntry(
                    title = title,
                    targetType = HifzTargetType.PAGE,
                    start = SuraAyah(range.startSura, range.startAyah),
                    end = SuraAyah(range.endingSura, range.endingAyah),
                    startPage = page,
                    endPage = page,
                    status = HifzPageStatus.LEARNING
                  )
                  selectedEntryId = newId
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_added, title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_add_24),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.hifz_quick_add_page, page))
            }
          } else {
            // Matching Hifz entry found — let the user log Muraja'ah review directly
            if (matchingEntries.size > 1) {
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 10.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                items(matchingEntries, key = { it.id }) { candidate ->
                  FilterChip(
                    selected = candidate.id == activeEntry.id,
                    onClick = { selectedEntryId = candidate.id },
                    label = { Text(candidate.title) }
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = activeEntry.title,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = formatHifzEntryScope(activity, activeEntry, quranInfo, quranDisplayData),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(5.dp))
                val badgeBg = when {
                  activeEntry.isDue() -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                  activeEntry.isMemorized -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                  else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                }
                val badgeText = when {
                  activeEntry.isDue() -> MaterialTheme.colorScheme.error
                  activeEntry.isMemorized -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(shape = RoundedCornerShape(10.dp), color = badgeBg) {
                  Text(
                    text = formatHifzEntryStatus(activity, activeEntry),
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

            HifzReviewSectionHeader(stringResource(R.string.hifz_review_section_log))
            Spacer(modifier = Modifier.height(8.dp))

            val solidDot = if (useDark) Color(0xFF81C784) else Color(0xFF2E7D32)
            val hesitatedDot = if (useDark) Color(0xFFFFD54F) else Color(0xFFC79200)
            val needsWorkDot = if (useDark) Color(0xFFEF9A9A) else Color(0xFFC62828)
            val activeStrength = if (activeEntry.isMemorized) activeEntry.strength else null

            HifzReviewOptionCard(
              dotColor = solidDot,
              title = stringResource(R.string.hifz_review_solid_title),
              subtitle = stringResource(R.string.hifz_review_solid_desc),
              highlighted = activeStrength == 3,
              onClick = {
                activity.lifecycleScope.launch {
                  hifzEntryDao.logReview(activeEntry.id, strength = 3)
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_review_saved, activeEntry.title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
                closeSheet()
              }
            )
            Spacer(modifier = Modifier.height(8.dp))
            HifzReviewOptionCard(
              dotColor = hesitatedDot,
              title = stringResource(R.string.hifz_review_hesitated_title),
              subtitle = stringResource(R.string.hifz_review_hesitated_desc),
              highlighted = activeStrength == 2,
              onClick = {
                activity.lifecycleScope.launch {
                  hifzEntryDao.logReview(activeEntry.id, strength = 2)
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_review_saved, activeEntry.title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
                closeSheet()
              }
            )
            Spacer(modifier = Modifier.height(8.dp))
            HifzReviewOptionCard(
              dotColor = needsWorkDot,
              title = stringResource(R.string.hifz_review_needs_work_title),
              subtitle = stringResource(R.string.hifz_review_needs_work_desc),
              highlighted = activeStrength == 1,
              onClick = {
                activity.lifecycleScope.launch {
                  hifzEntryDao.logReview(activeEntry.id, strength = 1)
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_review_saved, activeEntry.title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
                closeSheet()
              }
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(14.dp))

            HifzReviewSectionHeader(stringResource(R.string.hifz_entry_status_section))
            Spacer(modifier = Modifier.height(8.dp))

            if (!activeEntry.isLearning) {
              HifzSecondaryActionRow(
                title = stringResource(R.string.hifz_tracker_status_learning),
                subtitle = stringResource(R.string.hifz_entry_learning_desc),
                isDestructive = false,
                onClick = {
                  activity.lifecycleScope.launch {
                    hifzEntryDao.markLearning(activeEntry.id)
                  }
                  closeSheet()
                }
              )
              Spacer(modifier = Modifier.height(6.dp))
            }

            HifzSecondaryActionRow(
              title = stringResource(R.string.hifz_remove_entry),
              subtitle = stringResource(R.string.hifz_entry_remove_desc),
              isDestructive = true,
              onClick = {
                activity.lifecycleScope.launch {
                  hifzEntryDao.deleteEntry(activeEntry.id)
                  Toast.makeText(
                    activity,
                    activity.getString(R.string.hifz_entry_removed, activeEntry.title),
                    Toast.LENGTH_SHORT
                  ).show()
                }
                closeSheet()
              }
            )
          }

          Spacer(modifier = Modifier.height(14.dp))
          OutlinedButton(
            onClick = { closeSheet(onOpenHifzTab) },
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(stringResource(R.string.hifz_open_tab))
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = QuranIcons.ChevronRight,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }
  }

  companion object {
    fun show(
      activity: FragmentActivity,
      quranSettings: QuranSettings,
      hifzEntryDao: HifzEntryDao,
      quranInfo: QuranInfo,
      quranDisplayData: QuranDisplayData,
      page: Int,
      hostContainer: ViewGroup,
      onOpenHifzTab: () -> Unit,
      onDismissed: () -> Unit = {}
    ) {
      lateinit var wrapper: HifzPageReviewSheetWrapper
      wrapper = HifzPageReviewSheetWrapper(
        context = activity,
        activity = activity,
        quranSettings = quranSettings,
        hifzEntryDao = hifzEntryDao,
        quranInfo = quranInfo,
        quranDisplayData = quranDisplayData,
        page = page,
        onOpenHifzTab = onOpenHifzTab,
        onDismissed = {
          hostContainer.removeView(wrapper)
          onDismissed()
        }
      )
      hostContainer.addView(
        wrapper,
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
    }
  }
}
