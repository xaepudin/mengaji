package com.quran.labs.androidquran.ui.khatam

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.khatam.KhatamGoalType
import com.quran.labs.androidquran.khatam.KhatamPlanRepository
import com.quran.labs.androidquran.khatam.KhatamPlanState
import kotlin.math.roundToInt

/**
 * Simple, calm Khatam / Daily Reading Plan card on the Surahs tab and its setup sheet.
 */
@Composable
fun KhatamPlanSection(
  repository: KhatamPlanRepository,
  totalPages: Int,
  latestReadingPage: () -> Int,
  onContinueReading: (page: Int) -> Unit
) {
  val state by repository.stateFlow.collectAsState()
  var showSheet by remember { mutableStateOf(false) }

  KhatamPlanBanner(
    state = state,
    onContinueReading = { onContinueReading(state.nextPageToRead) },
    onStartNextCycle = { repository.startNextKhatamCycle(totalPages) },
    onOpenSheet = { showSheet = true }
  )

  if (showSheet) {
    KhatamPlanBottomSheet(
      state = state,
      totalPages = totalPages,
      latestReadingPage = latestReadingPage().coerceIn(1, totalPages.coerceAtLeast(1)),
      onSavePlan = { goalType, targetDays, fixedDaily, startPage, resetProgress ->
        repository.savePlan(
          goalType = goalType,
          targetDays = targetDays,
          fixedDailyPages = fixedDaily,
          startPage = startPage,
          totalPages = totalPages,
          resetProgress = resetProgress
        )
        showSheet = false
      },
      onSetCurrentPage = { page -> repository.setCurrentPageProgress(page) },
      onStartNextCycle = {
        repository.startNextKhatamCycle(totalPages)
        showSheet = false
      },
      onClearPlan = {
        repository.clearPlan()
        showSheet = false
      },
      onDismiss = { showSheet = false }
    )
  }
}

@Composable
private fun KhatamPlanBanner(
  state: KhatamPlanState,
  onContinueReading: () -> Unit,
  onStartNextCycle: () -> Unit,
  onOpenSheet: () -> Unit
) {
  if (!state.isActive) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)
        .clickable(onClick = onOpenSheet)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
          modifier = Modifier.size(36.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = QuranIcons.MenuBook,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.khatam_plan_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = if (state.completedKhatams > 0) {
              pluralStringResource(
                R.plurals.khatam_completed_count,
                state.completedKhatams,
                state.completedKhatams
              )
            } else {
              stringResource(R.string.khatam_plan_cta_subtitle)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
          onClick = onOpenSheet,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
          modifier = Modifier.height(34.dp)
        ) {
          Text(
            text = stringResource(R.string.khatam_plan_start),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
    return
  }

  val now = System.currentTimeMillis()
  val dailyTarget = state.dailyTargetPages(now)
  val goalMet = state.isDailyGoalMet(now)
  val pct = (state.overallProgressFraction * 100f).roundToInt()

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      width = 1.dp,
      color = if (goalMet || state.isCycleComplete) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
      } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
      }
    ),
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)
      .clickable(onClick = onContinueReading)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = stringResource(
            if (state.isCycleComplete) R.string.khatam_cycle_complete_title else R.string.khatam_plan_title
          ),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f)
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (goalMet) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
          }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            if (goalMet) {
              Icon(
                imageVector = QuranIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
              text = if (goalMet) {
                stringResource(R.string.khatam_today_done)
              } else {
                stringResource(R.string.khatam_today_progress, state.todayPagesRead, dailyTarget)
              },
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = if (goalMet) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              }
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { state.overallProgressFraction },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant
      )

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = if (state.isCycleComplete) {
          stringResource(R.string.khatam_cycle_complete_summary, state.totalPages)
        } else {
          stringResource(
            R.string.khatam_progress_simple,
            state.nextPageToRead,
            state.pagesCompletedInCycle,
            state.totalPages,
            pct
          )
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        if (state.isCycleComplete) {
          Button(
            onClick = onStartNextCycle,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp)
          ) {
            Text(
              text = stringResource(R.string.khatam_start_next),
              style = MaterialTheme.typography.labelMedium
            )
          }
        } else {
          FilledTonalButton(
            onClick = onContinueReading,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp)
          ) {
            Icon(
              imageVector = QuranIcons.MenuBook,
              contentDescription = null,
              modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(
                if (state.pagesCompletedInCycle == 0) {
                  R.string.khatam_start_reading
                } else {
                  R.string.khatam_continue_reading
                }
              ),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(
          onClick = onOpenSheet,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
          modifier = Modifier.height(34.dp)
        ) {
          Text(
            text = stringResource(R.string.khatam_edit_plan),
            style = MaterialTheme.typography.labelMedium
          )
        }
      }
    }
  }
}

private enum class KhatamPresetChoice {
  DAYS_30,
  DAYS_60,
  PAGES_4,
  CUSTOM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KhatamPlanBottomSheet(
  state: KhatamPlanState,
  totalPages: Int,
  latestReadingPage: Int,
  onSavePlan: (
    goalType: KhatamGoalType,
    targetDays: Int,
    fixedDailyPages: Int,
    startPage: Int,
    resetProgress: Boolean
  ) -> Unit,
  onSetCurrentPage: (Int) -> Unit,
  onStartNextCycle: () -> Unit,
  onClearPlan: () -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val initialPreset = remember(state) {
    when {
      !state.isActive -> KhatamPresetChoice.DAYS_30
      state.goalType == KhatamGoalType.FINISH_IN_DAYS && state.targetDays == 30 -> KhatamPresetChoice.DAYS_30
      state.goalType == KhatamGoalType.FINISH_IN_DAYS && state.targetDays == 60 -> KhatamPresetChoice.DAYS_60
      state.goalType == KhatamGoalType.PAGES_PER_DAY && state.fixedDailyPages == 4 -> KhatamPresetChoice.PAGES_4
      else -> KhatamPresetChoice.CUSTOM
    }
  }

  var preset by remember { mutableStateOf(initialPreset) }
  var goalType by remember { mutableStateOf(state.goalType) }
  var targetDaysText by remember { mutableStateOf(state.targetDays.toString()) }
  var dailyPagesText by remember { mutableStateOf(state.fixedDailyPages.toString()) }
  var startPageText by remember {
    mutableStateOf(
      if (state.isActive) state.currentPage.toString() else "1"
    )
  }

  val parsedDays = targetDaysText.toIntOrNull()?.coerceIn(1, 365) ?: 30
  val parsedDaily = dailyPagesText.toIntOrNull()?.coerceIn(1, totalPages) ?: 10
  val parsedStartPage = startPageText.toIntOrNull()?.coerceIn(1, totalPages) ?: 1

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 22.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.khatam_plan_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
          )
          Text(
            text = stringResource(R.string.khatam_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = QuranIcons.Close,
            contentDescription = stringResource(R.string.hafiz_close)
          )
        }
      }

      if (state.isActive && state.isCycleComplete) {
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onStartNextCycle,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(stringResource(R.string.khatam_start_next))
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.khatam_presets_header),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        PresetCard(
          title = stringResource(R.string.khatam_preset_30d_title),
          subtitle = stringResource(R.string.khatam_preset_30d_sub),
          selected = preset == KhatamPresetChoice.DAYS_30,
          onClick = {
            preset = KhatamPresetChoice.DAYS_30
            goalType = KhatamGoalType.FINISH_IN_DAYS
            targetDaysText = "30"
          },
          modifier = Modifier.weight(1f)
        )
        PresetCard(
          title = stringResource(R.string.khatam_preset_60d_title),
          subtitle = stringResource(R.string.khatam_preset_60d_sub),
          selected = preset == KhatamPresetChoice.DAYS_60,
          onClick = {
            preset = KhatamPresetChoice.DAYS_60
            goalType = KhatamGoalType.FINISH_IN_DAYS
            targetDaysText = "60"
          },
          modifier = Modifier.weight(1f)
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        PresetCard(
          title = stringResource(R.string.khatam_preset_4p_title),
          subtitle = stringResource(R.string.khatam_preset_4p_sub),
          selected = preset == KhatamPresetChoice.PAGES_4,
          onClick = {
            preset = KhatamPresetChoice.PAGES_4
            goalType = KhatamGoalType.PAGES_PER_DAY
            dailyPagesText = "4"
          },
          modifier = Modifier.weight(1f)
        )
        PresetCard(
          title = stringResource(R.string.khatam_preset_custom_title),
          subtitle = stringResource(R.string.khatam_preset_custom_sub),
          selected = preset == KhatamPresetChoice.CUSTOM,
          onClick = { preset = KhatamPresetChoice.CUSTOM },
          modifier = Modifier.weight(1f)
        )
      }

      AnimatedVisibility(visible = preset == KhatamPresetChoice.CUSTOM) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Spacer(modifier = Modifier.height(14.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            ModeSegmentButton(
              label = stringResource(R.string.khatam_goal_by_days),
              selected = goalType == KhatamGoalType.FINISH_IN_DAYS,
              onClick = { goalType = KhatamGoalType.FINISH_IN_DAYS },
              modifier = Modifier.weight(1f)
            )
            ModeSegmentButton(
              label = stringResource(R.string.khatam_goal_by_pages),
              selected = goalType == KhatamGoalType.PAGES_PER_DAY,
              onClick = { goalType = KhatamGoalType.PAGES_PER_DAY },
              modifier = Modifier.weight(1f)
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          if (goalType == KhatamGoalType.FINISH_IN_DAYS) {
            val approxPerDay = ((totalPages + parsedDays - 1) / parsedDays).coerceAtLeast(1)
            OutlinedTextField(
              value = targetDaysText,
              onValueChange = { input -> targetDaysText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.khatam_target_days_label)) },
              supportingText = {
                Text(stringResource(R.string.khatam_approx_pages_per_day, approxPerDay))
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            )
          } else {
            val approxDays = ((totalPages + parsedDaily - 1) / parsedDaily).coerceAtLeast(1)
            OutlinedTextField(
              value = dailyPagesText,
              onValueChange = { input -> dailyPagesText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.khatam_daily_pages_label)) },
              supportingText = {
                Text(stringResource(R.string.khatam_approx_days_to_finish, approxDays))
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        OutlinedTextField(
          value = startPageText,
          onValueChange = { input -> startPageText = input.filter { it.isDigit() }.take(3) },
          label = {
            Text(
              stringResource(
                if (state.isActive) R.string.khatam_current_page_label else R.string.khatam_start_page_label
              )
            )
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f)
        )
        if (latestReadingPage > 1 && latestReadingPage.toString() != startPageText) {
          OutlinedButton(
            onClick = { startPageText = latestReadingPage.toString() }
          ) {
            Text(stringResource(R.string.khatam_use_last_page, latestReadingPage))
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        if (state.isActive) {
          TextButton(onClick = onClearPlan) {
            Text(
              text = stringResource(R.string.khatam_remove_plan),
              color = MaterialTheme.colorScheme.error
            )
          }
        }
        Spacer(modifier = Modifier.weight(1f))
        Button(
          onClick = {
            val pageChanged = state.isActive && parsedStartPage != state.currentPage
            if (pageChanged) {
              onSetCurrentPage(parsedStartPage)
            }
            onSavePlan(
              goalType,
              parsedDays,
              parsedDaily,
              parsedStartPage,
              !state.isActive
            )
          }
        ) {
          Text(
            stringResource(
              if (state.isActive) R.string.khatam_save_plan else R.string.khatam_plan_start
            )
          )
        }
      }
    }
  }
}

@Composable
private fun PresetCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
      MaterialTheme.colorScheme.surface
    },
    border = BorderStroke(
      width = if (selected) 1.5.dp else 1.dp,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    ),
    modifier = modifier.clickable(onClick = onClick)
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun ModeSegmentButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) {
      MaterialTheme.colorScheme.primaryContainer
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    },
    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    modifier = modifier
      .height(38.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
      )
    }
  }
}
