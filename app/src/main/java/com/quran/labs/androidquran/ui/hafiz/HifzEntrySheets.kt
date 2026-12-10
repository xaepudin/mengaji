@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.quran.labs.androidquran.ui.hafiz

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import com.quran.labs.androidquran.common.ui.core.QuranTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.HifzTargetType
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class NewHifzTargetDraft(
  val title: String,
  val targetType: HifzTargetType,
  val start: SuraAyah,
  val end: SuraAyah,
  val startPage: Int,
  val endPage: Int,
  val status: HifzPageStatus,
  val note: String
)

data class JuzBounds(
  val juz: Int,
  val start: SuraAyah,
  val end: SuraAyah,
  val startPage: Int,
  val endPage: Int
)

fun resolveJuzBounds(quranInfo: QuranInfo, juz: Int): JuzBounds {
  val safeJuz = juz.coerceIn(1, 30)
  val start: SuraAyah
  val end: SuraAyah
  val startPage: Int
  val endPage: Int
  if (quranInfo.quarters.size >= 240) {
    start = quranInfo.getQuarterByIndex((safeJuz - 1) * 8)
    end = if (safeJuz < 30) {
      val nextStart = quranInfo.getQuarterByIndex(safeJuz * 8)
      if (nextStart.ayah > 1) {
        SuraAyah(nextStart.sura, nextStart.ayah - 1)
      } else {
        val prevSura = (nextStart.sura - 1).coerceAtLeast(1)
        SuraAyah(prevSura, quranInfo.getNumberOfAyahs(prevSura))
      }
    } else {
      SuraAyah(114, quranInfo.getNumberOfAyahs(114))
    }
    startPage = quranInfo.getPageFromSuraAyah(start.sura, start.ayah)
    endPage = quranInfo.getPageFromSuraAyah(end.sura, end.ayah).coerceAtLeast(startPage)
  } else {
    startPage = quranInfo.getStartingPageForJuz(safeJuz)
    endPage = if (safeJuz < 30) {
      (quranInfo.getStartingPageForJuz(safeJuz + 1) - 1).coerceAtLeast(startPage)
    } else {
      quranInfo.numberOfPages
    }
    val startRange = quranInfo.getVerseRangeForPage(startPage)
    val endRange = quranInfo.getVerseRangeForPage(endPage)
    start = SuraAyah(startRange.startSura, startRange.startAyah)
    end = SuraAyah(endRange.endingSura, endRange.endingAyah)
  }
  return JuzBounds(
    juz = safeJuz,
    start = start,
    end = end,
    startPage = startPage,
    endPage = endPage
  )
}

fun formatHifzPageRange(context: Context, startPage: Int, endPage: Int): String {
  return if (startPage == endPage) {
    context.getString(R.string.hifz_page_single, startPage)
  } else {
    context.getString(R.string.hifz_page_range, startPage, endPage)
  }
}

fun formatHifzEntryScope(
  context: Context,
  entry: HifzEntry,
  quranInfo: QuranInfo,
  quranDisplayData: QuranDisplayData
): String {
  val pagesText = formatHifzPageRange(context, entry.startPage, entry.endPage)
  return when (entry.targetType) {
    HifzTargetType.SURAH -> {
      val ayahs = quranInfo.getNumberOfAyahs(entry.start.sura)
      context.getString(R.string.hifz_surah_scope, entry.start.sura, ayahs, pagesText)
    }

    HifzTargetType.JUZ -> {
      val startSuraName = quranDisplayData.getSuraName(context, entry.start.sura, false)
      val endSuraName = quranDisplayData.getSuraName(context, entry.end.sura, false)
      if (entry.start.sura == entry.end.sura) {
        "$pagesText · $startSuraName"
      } else {
        "$pagesText · $startSuraName – $endSuraName"
      }
    }

    HifzTargetType.PAGE -> {
      val startSuraName = quranDisplayData.getSuraName(context, entry.start.sura, false)
      val endSuraName = quranDisplayData.getSuraName(context, entry.end.sura, false)
      if (entry.start.sura == entry.end.sura) {
        "$pagesText · $startSuraName"
      } else {
        "$pagesText · $startSuraName – $endSuraName"
      }
    }

    HifzTargetType.AYAH_RANGE -> {
      val startSuraName = quranDisplayData.getSuraName(context, entry.start.sura, false)
      val rangeText = if (entry.start == entry.end) {
        "$startSuraName ${entry.start.sura}:${entry.start.ayah}"
      } else if (entry.start.sura == entry.end.sura) {
        "$startSuraName ${entry.start.sura}:${entry.start.ayah}–${entry.end.ayah}"
      } else {
        val endSuraName = quranDisplayData.getSuraName(context, entry.end.sura, false)
        "$startSuraName ${entry.start.sura}:${entry.start.ayah} – $endSuraName ${entry.end.sura}:${entry.end.ayah}"
      }
      "$rangeText · $pagesText"
    }
  }
}

fun formatHifzEntryStatus(
  context: Context,
  entry: HifzEntry,
  nowMillis: Long = System.currentTimeMillis()
): String {
  if (entry.isLearning) {
    return context.getString(R.string.hifz_tracker_status_learning)
  }
  val strengthLabel = when (entry.strength) {
    3 -> context.getString(R.string.hifz_review_solid_title)
    1 -> context.getString(R.string.hifz_review_needs_work_title)
    else -> context.getString(R.string.hifz_review_hesitated_title)
  }
  if (entry.nextReviewAt <= 0L) return strengthLabel
  val diff = entry.nextReviewAt - nowMillis
  val dayMs = TimeUnit.DAYS.toMillis(1)
  return when {
    diff <= 0L -> {
      val overdueDays = max(1, ((-diff) / dayMs).toInt())
      if (overdueDays == 1) {
        context.getString(R.string.hifz_tracker_due_now)
      } else {
        context.getString(R.string.hifz_tracker_overdue_days, overdueDays)
      }
    }

    else -> {
      val inDays = max(1, ((diff + dayMs - 1) / dayMs).toInt())
      "$strengthLabel · ${context.getString(R.string.hifz_tracker_due_in_days, inDays)}"
    }
  }
}

@Composable
fun AddHifzEntrySheet(
  quranInfo: QuranInfo,
  quranDisplayData: QuranDisplayData,
  onDismiss: () -> Unit,
  onConfirm: (NewHifzTargetDraft) -> Unit,
  initialTargetType: HifzTargetType = HifzTargetType.SURAH,
  initialStart: SuraAyah? = null,
  initialEnd: SuraAyah? = null
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val totalPages = quranInfo.numberOfPages

  val resolvedStart = initialStart?.let { s ->
    val e = initialEnd ?: s
    minOf(s, e)
  }
  val resolvedEnd = initialStart?.let { s ->
    val e = initialEnd ?: s
    maxOf(s, e)
  }
  val initialPage = resolvedStart?.let { quranInfo.getPageFromSuraAyah(it.sura, it.ayah) } ?: 1
  val initialJuz = resolvedStart?.let {
    quranInfo.getJuzForDisplayFromPage(initialPage).coerceIn(1, 30)
  } ?: 30

  var targetType by remember { mutableStateOf(initialTargetType) }
  var selectedSura by remember { mutableIntStateOf(resolvedStart?.sura ?: 67) }
  var suraQuery by remember { mutableStateOf("") }

  var selectedJuz by remember { mutableIntStateOf(initialJuz) }
  var juzQuery by remember { mutableStateOf("") }

  var fromPageText by remember { mutableStateOf(initialPage.toString()) }
  var toPageText by remember { mutableStateOf("") }

  var startSura by remember { mutableIntStateOf(resolvedStart?.sura ?: 1) }
  var startAyahText by remember { mutableStateOf((resolvedStart?.ayah ?: 1).toString()) }
  var endSura by remember { mutableIntStateOf(resolvedEnd?.sura ?: 1) }
  var endSuraManuallySet by remember {
    mutableStateOf(resolvedStart != null && resolvedEnd != null && resolvedStart.sura != resolvedEnd.sura)
  }
  var endAyahText by remember { mutableStateOf((resolvedEnd?.ayah ?: 7).toString()) }

  var customTitle by remember { mutableStateOf("") }
  var noteText by remember { mutableStateOf("") }
  var initialStatus by remember { mutableStateOf(HifzPageStatus.LEARNING) }

  val allSuras = remember(context) {
    (1..114).map { sura ->
      Triple(
        sura,
        quranDisplayData.getSuraName(context, sura, false),
        quranInfo.getNumberOfAyahs(sura)
      )
    }
  }

  val allJuz = remember(context, quranInfo) {
    (1..30).map { juz ->
      val bounds = resolveJuzBounds(quranInfo, juz)
      val startSuraName = quranDisplayData.getSuraName(context, bounds.start.sura, false)
      val endSuraName = quranDisplayData.getSuraName(context, bounds.end.sura, false)
      val suraSpan = if (bounds.start.sura == bounds.end.sura) {
        startSuraName
      } else {
        "$startSuraName – $endSuraName"
      }
      Triple(bounds, context.getString(R.string.hifz_juz_title, juz), suraSpan)
    }
  }

  val draft = remember(
    targetType, selectedSura, selectedJuz, fromPageText, toPageText,
    startSura, startAyahText, endSura, endAyahText,
    customTitle, noteText, initialStatus
  ) {
    buildDraft(
      context = context,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      targetType = targetType,
      selectedSura = selectedSura,
      selectedJuz = selectedJuz,
      fromPageText = fromPageText,
      toPageText = toPageText,
      startSura = startSura,
      startAyahText = startAyahText,
      endSura = endSura,
      endAyahText = endAyahText,
      customTitle = customTitle,
      noteText = noteText,
      status = initialStatus
    )
  }

  fun dismissSmoothly() {
    scope.launch {
      try {
        sheetState.hide()
      } finally {
        onDismiss()
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .imePadding()
        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.hifz_add_target),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = ::dismissSmoothly) {
          Icon(
            imageVector = QuranIcons.Close,
            contentDescription = stringResource(R.string.hafiz_close),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 4-way target selector: Surah | Juz | Page(s) | Custom Ayah
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        item {
          FilterChip(
            selected = targetType == HifzTargetType.SURAH,
            onClick = { targetType = HifzTargetType.SURAH },
            label = { Text(stringResource(R.string.hifz_target_surah)) }
          )
        }
        item {
          FilterChip(
            selected = targetType == HifzTargetType.JUZ,
            onClick = { targetType = HifzTargetType.JUZ },
            label = { Text(stringResource(R.string.hifz_target_juz)) }
          )
        }
        item {
          FilterChip(
            selected = targetType == HifzTargetType.PAGE,
            onClick = { targetType = HifzTargetType.PAGE },
            label = { Text(stringResource(R.string.hifz_target_pages)) }
          )
        }
        item {
          FilterChip(
            selected = targetType == HifzTargetType.AYAH_RANGE,
            onClick = { targetType = HifzTargetType.AYAH_RANGE },
            label = { Text(stringResource(R.string.hifz_target_ayah)) }
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      when (targetType) {
        HifzTargetType.SURAH -> {
          OutlinedTextField(
            value = suraQuery,
            onValueChange = { suraQuery = it },
            placeholder = { Text(stringResource(R.string.hifz_search_surah_hint)) },
            leadingIcon = {
              Icon(
                imageVector = QuranIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Spacer(modifier = Modifier.height(8.dp))
          val filtered = remember(suraQuery, allSuras) {
            val q = suraQuery.trim().lowercase()
            if (q.isEmpty()) allSuras
            else allSuras.filter { (num, name, _) ->
              num.toString().contains(q) || name.lowercase().contains(q)
            }
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 210.dp)
          ) {
            LazyColumn {
              items(filtered, key = { it.first }) { (num, name, ayahs) ->
                val isSelected = num == selectedSura
                val pStart = quranInfo.getPageFromSuraAyah(num, 1)
                val pEnd = quranInfo.getPageFromSuraAyah(num, ayahs)
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .background(
                      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                      else Color.Transparent
                    )
                    .clickable { selectedSura = num }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = "$num.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(34.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                      text = stringResource(
                        R.string.hifz_surah_scope,
                        num,
                        ayahs,
                        formatHifzPageRange(context, pStart, pEnd)
                      ),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = QuranIcons.Check,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
            }
          }
        }

        HifzTargetType.JUZ -> {
          OutlinedTextField(
            value = juzQuery,
            onValueChange = { juzQuery = it },
            placeholder = { Text(stringResource(R.string.hifz_search_juz_hint)) },
            leadingIcon = {
              Icon(
                imageVector = QuranIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Spacer(modifier = Modifier.height(8.dp))
          val filteredJuz = remember(juzQuery, allJuz) {
            val q = juzQuery.trim().lowercase()
            if (q.isEmpty()) allJuz
            else allJuz.filter { (bounds, title, suraSpan) ->
              bounds.juz.toString().contains(q) ||
                title.lowercase().contains(q) ||
                suraSpan.lowercase().contains(q)
            }
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 210.dp)
          ) {
            LazyColumn {
              items(filteredJuz, key = { it.first.juz }) { (bounds, title, suraSpan) ->
                val isSelected = bounds.juz == selectedJuz
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .background(
                      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                      else Color.Transparent
                    )
                    .clickable { selectedJuz = bounds.juz }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = "${bounds.juz}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(34.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                      text = "${formatHifzPageRange(context, bounds.startPage, bounds.endPage)} · $suraSpan",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = QuranIcons.Check,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
              }
            }
          }
        }

        HifzTargetType.PAGE -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            OutlinedTextField(
              value = fromPageText,
              onValueChange = { input -> fromPageText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.hifz_from_page)) },
              placeholder = { Text("1–$totalPages") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = toPageText,
              onValueChange = { input -> toPageText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.hifz_to_page_optional)) },
              placeholder = { Text(fromPageText.ifBlank { "1" }) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
        }

        HifzTargetType.AYAH_RANGE -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            SurahDropdownField(
              label = stringResource(R.string.hifz_start_surah),
              selectedSura = startSura,
              allSuras = allSuras,
              onSelected = { newSura ->
                startSura = newSura
                val maxAyah = quranInfo.getNumberOfAyahs(newSura)
                if ((startAyahText.toIntOrNull() ?: 1) > maxAyah) {
                  startAyahText = "1"
                }
                if (!endSuraManuallySet) {
                  endSura = newSura
                  endAyahText = maxAyah.toString()
                }
              },
              modifier = Modifier.weight(1.45f)
            )
            OutlinedTextField(
              value = startAyahText,
              onValueChange = { input -> startAyahText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.hifz_start_ayah)) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            SurahDropdownField(
              label = stringResource(R.string.hifz_end_surah),
              selectedSura = endSura,
              allSuras = allSuras,
              onSelected = { newSura ->
                endSura = newSura
                endSuraManuallySet = true
                val maxAyah = quranInfo.getNumberOfAyahs(newSura)
                if ((endAyahText.toIntOrNull() ?: 1) > maxAyah) {
                  endAyahText = maxAyah.toString()
                }
              },
              modifier = Modifier.weight(1.45f)
            )
            OutlinedTextField(
              value = endAyahText,
              onValueChange = { input -> endAyahText = input.filter { it.isDigit() }.take(3) },
              label = { Text(stringResource(R.string.hifz_end_ayah)) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
        }
      }

      if (draft != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth()
        ) {
          val previewEntry = HifzEntry(
            id = 0L,
            title = draft.title,
            targetType = draft.targetType,
            start = draft.start,
            end = draft.end,
            startPage = draft.startPage,
            endPage = draft.endPage,
            status = draft.status,
            strength = 2,
            reviewCount = 0,
            lastReviewedAt = 0L,
            nextReviewAt = 0L,
            createdAt = 0L
          )
          Text(
            text = "${draft.title} · ${formatHifzEntryScope(context, previewEntry, quranInfo, quranDisplayData)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
        value = customTitle,
        onValueChange = { customTitle = it },
        label = { Text(stringResource(R.string.hifz_custom_title_optional)) },
        placeholder = { Text(draft?.title.orEmpty()) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(8.dp))

      OutlinedTextField(
        value = noteText,
        onValueChange = { noteText = it },
        label = { Text(stringResource(R.string.hifz_note_optional)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = stringResource(R.string.hifz_initial_status),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f)
        )
        FilterChip(
          selected = initialStatus == HifzPageStatus.LEARNING,
          onClick = { initialStatus = HifzPageStatus.LEARNING },
          label = { Text(stringResource(R.string.hifz_filter_learning)) }
        )
        FilterChip(
          selected = initialStatus == HifzPageStatus.MEMORIZED,
          onClick = { initialStatus = HifzPageStatus.MEMORIZED },
          label = { Text(stringResource(R.string.hifz_filter_memorized)) }
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      Button(
        onClick = {
          val validDraft = draft ?: return@Button
          onConfirm(validDraft)
          dismissSmoothly()
        },
        enabled = draft != null,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(stringResource(R.string.hifz_add_target))
      }
    }
  }
}

/**
 * View-hostable wrapper for [AddHifzEntrySheet], used from non-Compose activities like
 * [com.quran.labs.androidquran.ui.PagerActivity] when adding an ayah/range to Hifz from the reader.
 */
class AddHifzEntrySheetWrapper(
  context: Context,
  useDarkTheme: Boolean,
  quranInfo: QuranInfo,
  quranDisplayData: QuranDisplayData,
  initialTargetType: HifzTargetType,
  initialStart: SuraAyah?,
  initialEnd: SuraAyah?,
  onConfirm: (NewHifzTargetDraft) -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        QuranTheme(useDarkTheme = useDarkTheme) {
          AddHifzEntrySheet(
            quranInfo = quranInfo,
            quranDisplayData = quranDisplayData,
            initialTargetType = initialTargetType,
            initialStart = initialStart,
            initialEnd = initialEnd,
            onDismiss = ::dispatchDismissOnce,
            onConfirm = onConfirm
          )
        }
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

  companion object {
    fun show(
      context: Context,
      hostContainer: ViewGroup,
      useDarkTheme: Boolean,
      quranInfo: QuranInfo,
      quranDisplayData: QuranDisplayData,
      initialTargetType: HifzTargetType,
      initialStart: SuraAyah? = null,
      initialEnd: SuraAyah? = null,
      onConfirm: (NewHifzTargetDraft) -> Unit,
      onDismissed: () -> Unit = {}
    ) {
      lateinit var wrapper: AddHifzEntrySheetWrapper
      wrapper = AddHifzEntrySheetWrapper(
        context = context,
        useDarkTheme = useDarkTheme,
        quranInfo = quranInfo,
        quranDisplayData = quranDisplayData,
        initialTargetType = initialTargetType,
        initialStart = initialStart,
        initialEnd = initialEnd,
        onConfirm = onConfirm,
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

@Composable
private fun SurahDropdownField(
  label: String,
  selectedSura: Int,
  allSuras: List<Triple<Int, String, Int>>,
  onSelected: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) }
  val selectedName = remember(selectedSura, allSuras) {
    val match = allSuras.firstOrNull { it.first == selectedSura }
    if (match != null) "${match.first}. ${match.second}" else "$selectedSura"
  }

  Box(modifier = modifier) {
    OutlinedTextField(
      value = selectedName,
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = {
        Icon(
          imageVector = QuranIcons.ExpandMore,
          contentDescription = null
        )
      },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )
    Box(
      modifier = Modifier
        .matchParentSize()
        .clickable { expanded = true }
    )
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.heightIn(max = 300.dp)
    ) {
      allSuras.forEach { (num, name, _) ->
        DropdownMenuItem(
          text = { Text("$num. $name") },
          onClick = {
            onSelected(num)
            expanded = false
          }
        )
      }
    }
  }
}

private fun buildDraft(
  context: Context,
  quranInfo: QuranInfo,
  quranDisplayData: QuranDisplayData,
  targetType: HifzTargetType,
  selectedSura: Int,
  selectedJuz: Int,
  fromPageText: String,
  toPageText: String,
  startSura: Int,
  startAyahText: String,
  endSura: Int,
  endAyahText: String,
  customTitle: String,
  noteText: String,
  status: HifzPageStatus
): NewHifzTargetDraft? {
  val totalPages = quranInfo.numberOfPages
  return when (targetType) {
    HifzTargetType.SURAH -> {
      val sura = selectedSura.coerceIn(1, 114)
      val maxAyah = quranInfo.getNumberOfAyahs(sura)
      val start = SuraAyah(sura, 1)
      val end = SuraAyah(sura, maxAyah)
      val pStart = quranInfo.getPageFromSuraAyah(sura, 1)
      val pEnd = quranInfo.getPageFromSuraAyah(sura, maxAyah)
      val defaultTitle = quranDisplayData.getSuraName(context, sura, false)
      NewHifzTargetDraft(
        title = customTitle.trim().ifEmpty { defaultTitle },
        targetType = HifzTargetType.SURAH,
        start = start,
        end = end,
        startPage = pStart,
        endPage = pEnd,
        status = status,
        note = noteText.trim()
      )
    }

    HifzTargetType.JUZ -> {
      val bounds = resolveJuzBounds(quranInfo, selectedJuz)
      val defaultTitle = context.getString(R.string.hifz_juz_title, bounds.juz)
      NewHifzTargetDraft(
        title = customTitle.trim().ifEmpty { defaultTitle },
        targetType = HifzTargetType.JUZ,
        start = bounds.start,
        end = bounds.end,
        startPage = bounds.startPage,
        endPage = bounds.endPage,
        status = status,
        note = noteText.trim()
      )
    }

    HifzTargetType.PAGE -> {
      val from = fromPageText.toIntOrNull() ?: return null
      if (from !in 1..totalPages) return null
      val to = toPageText.toIntOrNull() ?: from
      if (to !in 1..totalPages) return null
      val pStart = minOf(from, to)
      val pEnd = maxOf(from, to)
      val startRange = quranInfo.getVerseRangeForPage(pStart)
      val endRange = quranInfo.getVerseRangeForPage(pEnd)
      val start = SuraAyah(startRange.startSura, startRange.startAyah)
      val end = SuraAyah(endRange.endingSura, endRange.endingAyah)
      val defaultTitle = formatHifzPageRange(context, pStart, pEnd)
      NewHifzTargetDraft(
        title = customTitle.trim().ifEmpty { defaultTitle },
        targetType = HifzTargetType.PAGE,
        start = start,
        end = end,
        startPage = pStart,
        endPage = pEnd,
        status = status,
        note = noteText.trim()
      )
    }

    HifzTargetType.AYAH_RANGE -> {
      val sSura = startSura.coerceIn(1, 114)
      val eSura = endSura.coerceIn(1, 114)
      val sMax = quranInfo.getNumberOfAyahs(sSura)
      val eMax = quranInfo.getNumberOfAyahs(eSura)
      val sAyah = startAyahText.toIntOrNull() ?: return null
      val eAyah = endAyahText.toIntOrNull() ?: sAyah
      if (sAyah !in 1..sMax || eAyah !in 1..eMax) return null
      val rawStart = SuraAyah(sSura, sAyah)
      val rawEnd = SuraAyah(eSura, eAyah)
      val orderedStart = minOf(rawStart, rawEnd)
      val orderedEnd = maxOf(rawStart, rawEnd)
      val pStart = quranInfo.getPageFromSuraAyah(orderedStart.sura, orderedStart.ayah)
      val pEnd = quranInfo.getPageFromSuraAyah(orderedEnd.sura, orderedEnd.ayah)
      val startName = quranDisplayData.getSuraName(context, orderedStart.sura, false)
      val defaultTitle = when {
        orderedStart == orderedEnd -> "$startName ${orderedStart.sura}:${orderedStart.ayah}"
        orderedStart.sura == orderedEnd.sura ->
          "$startName ${orderedStart.sura}:${orderedStart.ayah}–${orderedEnd.ayah}"
        else -> {
          val endName = quranDisplayData.getSuraName(context, orderedEnd.sura, false)
          "$startName ${orderedStart.sura}:${orderedStart.ayah} – $endName ${orderedEnd.sura}:${orderedEnd.ayah}"
        }
      }
      NewHifzTargetDraft(
        title = customTitle.trim().ifEmpty { defaultTitle },
        targetType = HifzTargetType.AYAH_RANGE,
        start = orderedStart,
        end = orderedEnd,
        startPage = minOf(pStart, pEnd),
        endPage = maxOf(pStart, pEnd),
        status = status,
        note = noteText.trim()
      )
    }
  }
}

@Composable
fun HifzEntryReviewModal(
  entry: HifzEntry,
  scopeSummary: String,
  onLogReview: (strength: Int) -> Unit,
  onMarkLearning: () -> Unit,
  onRemove: () -> Unit,
  onDismiss: () -> Unit,
  footerActionLabel: String? = null,
  onFooterAction: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val useDark = isSystemInDarkTheme()

  fun closeSheet(afterClose: (() -> Unit)? = null) {
    scope.launch {
      try {
        sheetState.hide()
      } finally {
        onDismiss()
        afterClose?.invoke()
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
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
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = entry.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = scopeSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(5.dp))
          val badgeBg = when {
            entry.isDue() -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
            entry.isMemorized -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
          }
          val badgeText = when {
            entry.isDue() -> MaterialTheme.colorScheme.error
            entry.isMemorized -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSecondaryContainer
          }
          Surface(shape = RoundedCornerShape(10.dp), color = badgeBg) {
            Text(
              text = formatHifzEntryStatus(context, entry),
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
      val activeStrength = if (entry.isMemorized) entry.strength else null

      HifzReviewOptionCard(
        dotColor = solidDot,
        title = stringResource(R.string.hifz_review_solid_title),
        subtitle = stringResource(R.string.hifz_review_solid_desc),
        highlighted = activeStrength == 3,
        onClick = { closeSheet { onLogReview(3) } }
      )
      Spacer(modifier = Modifier.height(8.dp))
      HifzReviewOptionCard(
        dotColor = hesitatedDot,
        title = stringResource(R.string.hifz_review_hesitated_title),
        subtitle = stringResource(R.string.hifz_review_hesitated_desc),
        highlighted = activeStrength == 2,
        onClick = { closeSheet { onLogReview(2) } }
      )
      Spacer(modifier = Modifier.height(8.dp))
      HifzReviewOptionCard(
        dotColor = needsWorkDot,
        title = stringResource(R.string.hifz_review_needs_work_title),
        subtitle = stringResource(R.string.hifz_review_needs_work_desc),
        highlighted = activeStrength == 1,
        onClick = { closeSheet { onLogReview(1) } }
      )

      Spacer(modifier = Modifier.height(16.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
      Spacer(modifier = Modifier.height(14.dp))

      HifzReviewSectionHeader(stringResource(R.string.hifz_entry_status_section))
      Spacer(modifier = Modifier.height(8.dp))

      if (!entry.isLearning) {
        HifzSecondaryActionRow(
          title = stringResource(R.string.hifz_tracker_status_learning),
          subtitle = stringResource(R.string.hifz_entry_learning_desc),
          isDestructive = false,
          onClick = { closeSheet(onMarkLearning) }
        )
        Spacer(modifier = Modifier.height(6.dp))
      }

      HifzSecondaryActionRow(
        title = stringResource(R.string.hifz_remove_entry),
        subtitle = stringResource(R.string.hifz_entry_remove_desc),
        isDestructive = true,
        onClick = { closeSheet(onRemove) }
      )

      if (footerActionLabel != null && onFooterAction != null) {
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedButton(
          onClick = { closeSheet(onFooterAction) },
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(footerActionLabel)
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

@Composable
fun EditHifzEntryDialog(
  entry: HifzEntry,
  onDismiss: () -> Unit,
  onSave: (title: String, note: String) -> Unit
) {
  var title by remember(entry.id) { mutableStateOf(entry.title) }
  var note by remember(entry.id) { mutableStateOf(entry.note) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.hifz_edit_details)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(stringResource(R.string.hifz_custom_title_optional)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(stringResource(R.string.hifz_note_optional)) },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val clean = title.trim()
          if (clean.isNotEmpty()) {
            onSave(clean, note.trim())
            onDismiss()
          }
        },
        enabled = title.trim().isNotEmpty()
      ) {
        Text(stringResource(android.R.string.ok))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(android.R.string.cancel))
      }
    }
  )
}

@Composable
internal fun HifzReviewSectionHeader(text: String) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.onSurfaceVariant
  )
}

@Composable
internal fun HifzReviewOptionCard(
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
  val container = if (highlighted) {
    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
  } else {
    MaterialTheme.colorScheme.surface
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = container,
    border = border,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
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
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (highlighted) {
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
          imageVector = QuranIcons.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

@Composable
internal fun HifzSecondaryActionRow(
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
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = titleColor
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}
