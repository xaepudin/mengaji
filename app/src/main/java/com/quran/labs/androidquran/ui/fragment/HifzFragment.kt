package com.quran.labs.androidquran.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import com.quran.data.core.QuranInfo
import com.quran.data.model.Page
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.model.collection.StarterPacks
import com.quran.labs.androidquran.ui.hafiz.AddHifzEntrySheet
import com.quran.labs.androidquran.ui.hafiz.EditHifzEntryDialog
import com.quran.labs.androidquran.ui.hafiz.HifzEntryReviewModal
import com.quran.labs.androidquran.ui.hafiz.HifzSortBy
import com.quran.labs.androidquran.ui.hafiz.formatHifzEntryScope
import com.quran.labs.androidquran.ui.hafiz.formatHifzEntryStatus
import com.quran.labs.androidquran.ui.hafiz.sortHifzEntries
import com.quran.labs.androidquran.ui.QuranActivity
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.HifzEntry
import com.quran.mobile.collection.model.HifzTargetType
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

/**
 * Dedicated home-screen tab for user-curated Hifz memorization targets (Surahs, Juz, Pages, or
 * Custom Ayah ranges). Users explicitly add what they are memorizing, launch Hifz practice
 * directly from any entry, and log Muraja'ah reviews at their own pace.
 */
class HifzFragment : Fragment() {

  @Inject lateinit var hifzEntryDao: HifzEntryDao
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranSettings: QuranSettings

  override fun onAttach(context: Context) {
    super.onAttach(context)
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View {
    return ComposeView(requireContext()).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        QuranTheme {
          HifzTabContent()
        }
      }
    }
  }

  private enum class Filter { ALL, DUE, LEARNING, MEMORIZED }

  @Composable
  private fun HifzTabContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by hifzEntryDao.entriesFlow().collectAsState(initial = emptyList())
    val now = System.currentTimeMillis()

    var activeFilter by remember { mutableStateOf(Filter.ALL) }
    var activeTypeFilter by remember { mutableStateOf<HifzTargetType?>(null) }
    var sortBy by remember { mutableStateOf(HifzSortBy.fromKey(quranSettings.hifzSortBy)) }
    var sortAscending by remember { mutableStateOf(quranSettings.isHifzSortAscending) }
    var showAddSheet by remember { mutableStateOf(false) }
    var reviewingEntry by remember { mutableStateOf<HifzEntry?>(null) }
    var editingEntry by remember { mutableStateOf<HifzEntry?>(null) }

    val dueCount = remember(entries, now) { entries.count { it.isDue(now) } }
    val learningCount = remember(entries) { entries.count { it.isLearning } }
    val memorizedCount = remember(entries) { entries.count { it.isMemorized } }

    val visibleEntries = remember(entries, activeFilter, activeTypeFilter, sortBy, sortAscending, now) {
      val byStatus = when (activeFilter) {
        Filter.ALL -> entries
        Filter.DUE -> entries.filter { it.isDue(now) }
        Filter.LEARNING -> entries.filter { it.isLearning }
        Filter.MEMORIZED -> entries.filter { it.isMemorized }
      }
      val filtered = activeTypeFilter?.let { type ->
        byStatus.filter { it.targetType == type }
      } ?: byStatus
      sortHifzEntries(
        entries = filtered,
        sortBy = sortBy,
        ascending = sortAscending,
        nowMillis = now
      )
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(colorResource(R.color.surface))
    ) {
      if (entries.isEmpty()) {
        HifzEmptyState(
          onAddClick = { showAddSheet = true },
          onImportStarterClick = {
            scope.launch {
              val count = StarterPacks.importStarterHifzTargets(context, quranInfo, hifzEntryDao)
              Toast.makeText(
                context,
                context.getString(R.string.starter_hifz_imported, count),
                Toast.LENGTH_SHORT
              ).show()
            }
          },
          modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = 32.dp)
        )
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          val dueLabel = if (dueCount > 0) {
            "${stringResource(R.string.hifz_filter_due)} ($dueCount)"
          } else {
            stringResource(R.string.hifz_filter_due)
          }
          val statusLabel = when (activeFilter) {
            Filter.ALL -> stringResource(R.string.hifz_filter_status)
            Filter.DUE -> dueLabel
            Filter.LEARNING -> stringResource(R.string.hifz_filter_learning)
            Filter.MEMORIZED -> stringResource(R.string.hifz_filter_memorized)
          }
          val typeLabel = when (activeTypeFilter) {
            null -> stringResource(R.string.hifz_filter_type)
            HifzTargetType.SURAH -> stringResource(R.string.hifz_target_surah)
            HifzTargetType.JUZ -> stringResource(R.string.hifz_target_juz)
            HifzTargetType.PAGE -> stringResource(R.string.hifz_filter_type_page)
            HifzTargetType.AYAH_RANGE -> stringResource(R.string.hifz_target_ayah)
          }
          val hasActiveFilter = activeFilter != Filter.ALL || activeTypeFilter != null

          // Calm summary line (+ quiet Clear action when filtered)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)
          ) {
            Text(
              text = stringResource(R.string.hifz_summary_counts, dueCount, learningCount, memorizedCount),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            if (hasActiveFilter) {
              TextButton(
                onClick = {
                  activeFilter = Filter.ALL
                  activeTypeFilter = null
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
              ) {
                Text(
                  text = stringResource(R.string.hifz_filter_clear),
                  style = MaterialTheme.typography.labelMedium
                )
              }
            }
          }

          // Single-row bar: 2 compact filter chips on the left + pinned Sort control on the right
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
            ) {
              HifzDropdownFilterChip(
                label = statusLabel,
                selected = activeFilter != Filter.ALL,
                options = listOf(
                  Filter.ALL to stringResource(R.string.hifz_filter_all),
                  Filter.DUE to dueLabel,
                  Filter.LEARNING to stringResource(R.string.hifz_filter_learning),
                  Filter.MEMORIZED to stringResource(R.string.hifz_filter_memorized)
                ),
                currentValue = activeFilter,
                onSelect = { activeFilter = it }
              )

              HifzDropdownFilterChip(
                label = typeLabel,
                selected = activeTypeFilter != null,
                options = listOf(
                  null to stringResource(R.string.hifz_filter_all_types),
                  HifzTargetType.SURAH to stringResource(R.string.hifz_target_surah),
                  HifzTargetType.JUZ to stringResource(R.string.hifz_target_juz),
                  HifzTargetType.PAGE to stringResource(R.string.hifz_filter_type_page),
                  HifzTargetType.AYAH_RANGE to stringResource(R.string.hifz_target_ayah)
                ),
                currentValue = activeTypeFilter,
                onSelect = { activeTypeFilter = it }
              )
            }

            Spacer(modifier = Modifier.width(8.dp))

            HifzSortAction(
              sortBy = sortBy,
              ascending = sortAscending,
              onSelectSort = { newSort, newAscending ->
                sortBy = newSort
                sortAscending = newAscending
                quranSettings.setHifzSort(newSort.name, newAscending)
              }
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          if (visibleEntries.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = stringResource(R.string.hifz_filter_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            LazyColumn(
              contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 96.dp
              ),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
            ) {
              items(visibleEntries, key = { it.id }) { entry ->
                HifzEntryCard(
                  entry = entry,
                  scopeSummary = formatHifzEntryScope(context, entry, quranInfo, quranDisplayData),
                  statusLabel = formatHifzEntryStatus(context, entry, now),
                  isDue = entry.isDue(now),
                  onPractice = {
                    (activity as? QuranActivity)?.quranNavigator?.jumpToHifzPractice(
                      start = entry.start,
                      end = entry.end,
                      startPage = entry.startPage
                    )
                  },
                  onLogReview = { reviewingEntry = entry },
                  onEdit = { editingEntry = entry },
                  onMarkLearning = {
                    scope.launch { hifzEntryDao.markLearning(entry.id) }
                  },
                  onRemove = {
                    scope.launch {
                      hifzEntryDao.deleteEntry(entry.id)
                      Toast.makeText(
                        context,
                        context.getString(R.string.hifz_entry_removed, entry.title),
                        Toast.LENGTH_SHORT
                      ).show()
                    }
                  }
                )
              }
            }
          }
        }

        ExtendedFloatingActionButton(
          onClick = { showAddSheet = true },
          icon = {
            Icon(
              painter = painterResource(R.drawable.ic_add_24),
              contentDescription = null,
              modifier = Modifier.size(20.dp)
            )
          },
          text = { Text(stringResource(R.string.hifz_add_short)) },
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(16.dp)
        )
      }
    }

    if (showAddSheet) {
      AddHifzEntrySheet(
        quranInfo = quranInfo,
        quranDisplayData = quranDisplayData,
        initialTargetType = activeTypeFilter ?: HifzTargetType.SURAH,
        onDismiss = { showAddSheet = false },
        onConfirm = { draft ->
          scope.launch {
            hifzEntryDao.addEntry(
              title = draft.title,
              targetType = draft.targetType,
              start = draft.start,
              end = draft.end,
              startPage = draft.startPage,
              endPage = draft.endPage,
              status = draft.status,
              note = draft.note
            )
            Toast.makeText(
              context,
              context.getString(R.string.hifz_entry_added, draft.title),
              Toast.LENGTH_SHORT
            ).show()
          }
        }
      )
    }

    reviewingEntry?.let { entry ->
      HifzEntryReviewModal(
        entry = entry,
        scopeSummary = formatHifzEntryScope(context, entry, quranInfo, quranDisplayData),
        onLogReview = { strength ->
          scope.launch {
            hifzEntryDao.logReview(entry.id, strength)
            Toast.makeText(
              context,
              context.getString(R.string.hifz_entry_review_saved, entry.title),
              Toast.LENGTH_SHORT
            ).show()
          }
        },
        onMarkLearning = {
          scope.launch { hifzEntryDao.markLearning(entry.id) }
        },
        onRemove = {
          scope.launch {
            hifzEntryDao.deleteEntry(entry.id)
            Toast.makeText(
              context,
              context.getString(R.string.hifz_entry_removed, entry.title),
              Toast.LENGTH_SHORT
            ).show()
          }
        },
        onDismiss = { reviewingEntry = null }
      )
    }

    editingEntry?.let { entry ->
      EditHifzEntryDialog(
        entry = entry,
        onDismiss = { editingEntry = null },
        onSave = { newTitle, newNote ->
          scope.launch { hifzEntryDao.updateDetails(entry.id, newTitle, newNote) }
        }
      )
    }
  }

  @Composable
  private fun <T> HifzDropdownFilterChip(
    label: String,
    selected: Boolean,
    options: List<Pair<T, String>>,
    currentValue: T,
    onSelect: (T) -> Unit
  ) {
    var expanded by remember { mutableStateOf(false) }
    Box {
      FilterChip(
        selected = selected,
        onClick = { expanded = true },
        label = {
          Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        },
        trailingIcon = {
          Icon(
            imageVector = QuranIcons.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
        }
      )
      DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
      ) {
        options.forEach { (value, optionLabel) ->
          val isCurrent = value == currentValue
          DropdownMenuItem(
            text = {
              Text(
                text = optionLabel,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
              )
            },
            trailingIcon = if (isCurrent) {
              {
                Icon(
                  imageVector = QuranIcons.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
              }
            } else {
              null
            },
            onClick = {
              onSelect(value)
              expanded = false
            }
          )
        }
      }
    }
  }

  @Composable
  private fun HifzSortAction(
    sortBy: HifzSortBy,
    ascending: Boolean,
    onSelectSort: (HifzSortBy, Boolean) -> Unit
  ) {
    var expanded by remember { mutableStateOf(false) }
    val arrow = if (ascending) "↑" else "↓"
    val shortLabel = when (sortBy) {
      HifzSortBy.DEADLINE -> stringResource(R.string.hifz_sort_deadline_short)
      HifzSortBy.LOCATION -> stringResource(R.string.hifz_sort_location_short)
      HifzSortBy.DATE_ADDED -> stringResource(R.string.hifz_sort_date_added_short)
      HifzSortBy.STRENGTH -> stringResource(R.string.hifz_sort_strength_short)
      HifzSortBy.LAST_REVIEWED -> stringResource(R.string.hifz_sort_last_reviewed_short)
      HifzSortBy.TITLE -> stringResource(R.string.hifz_sort_title_short)
    }
    val directionLabel = sortDirectionLabel(sortBy, ascending)
    val isNonDefault = sortBy != HifzSortBy.DEADLINE || !ascending
    val tint = if (isNonDefault) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { expanded = true }
          .padding(horizontal = 8.dp, vertical = 6.dp)
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_sort_24),
          contentDescription = null,
          tint = tint,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "$shortLabel $arrow",
          style = MaterialTheme.typography.labelLarge,
          color = tint,
          maxLines = 1
        )
      }

      DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
      ) {
        val sortOptions = listOf(
          HifzSortBy.DEADLINE to R.string.hifz_sort_deadline,
          HifzSortBy.LOCATION to R.string.hifz_sort_location,
          HifzSortBy.DATE_ADDED to R.string.hifz_sort_date_added,
          HifzSortBy.STRENGTH to R.string.hifz_sort_strength,
          HifzSortBy.LAST_REVIEWED to R.string.hifz_sort_last_reviewed,
          HifzSortBy.TITLE to R.string.hifz_sort_title
        )
        sortOptions.forEach { (option, labelRes) ->
          val isCurrent = option == sortBy
          DropdownMenuItem(
            text = {
              Text(
                text = stringResource(labelRes),
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isCurrent) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                }
              )
            },
            trailingIcon = if (isCurrent) {
              {
                Text(
                  text = arrow,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary
                )
              }
            } else {
              null
            },
            onClick = {
              if (isCurrent) {
                onSelectSort(option, !ascending)
              } else {
                onSelectSort(option, option.defaultAscending)
              }
              expanded = false
            }
          )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
          text = {
            Text(
              text = "$arrow $directionLabel",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary
            )
          },
          onClick = {
            onSelectSort(sortBy, !ascending)
            expanded = false
          }
        )
      }
    }
  }

  @Composable
  private fun sortDirectionLabel(sortBy: HifzSortBy, ascending: Boolean): String = when (sortBy) {
    HifzSortBy.DEADLINE -> stringResource(
      if (ascending) R.string.hifz_sort_deadline_asc else R.string.hifz_sort_deadline_desc
    )
    HifzSortBy.LOCATION -> stringResource(
      if (ascending) R.string.hifz_sort_location_asc else R.string.hifz_sort_location_desc
    )
    HifzSortBy.DATE_ADDED -> stringResource(
      if (ascending) R.string.hifz_sort_date_added_asc else R.string.hifz_sort_date_added_desc
    )
    HifzSortBy.STRENGTH -> stringResource(
      if (ascending) R.string.hifz_sort_strength_asc else R.string.hifz_sort_strength_desc
    )
    HifzSortBy.LAST_REVIEWED -> stringResource(
      if (ascending) R.string.hifz_sort_last_reviewed_asc else R.string.hifz_sort_last_reviewed_desc
    )
    HifzSortBy.TITLE -> stringResource(
      if (ascending) R.string.hifz_sort_title_asc else R.string.hifz_sort_title_desc
    )
  }

  @Composable
  private fun HifzEmptyState(
    onAddClick: () -> Unit,
    onImportStarterClick: () -> Unit,
    modifier: Modifier = Modifier
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = modifier
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_hafiz_mode_on),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(30.dp)
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.hifz_empty_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.hifz_empty_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(20.dp))
      Button(onClick = onAddClick) {
        Icon(
          painter = painterResource(R.drawable.ic_add_24),
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.hifz_add_target))
      }
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedButton(onClick = onImportStarterClick) {
        Icon(
          painter = painterResource(R.drawable.ic_hafiz_mode_on),
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.starter_pack_hifz_button))
      }
    }
  }

  @Composable
  private fun HifzEntryCard(
    entry: HifzEntry,
    scopeSummary: String,
    statusLabel: String,
    isDue: Boolean,
    onPractice: () -> Unit,
    onLogReview: () -> Unit,
    onEdit: () -> Unit,
    onMarkLearning: () -> Unit,
    onRemove: () -> Unit
  ) {
    var menuExpanded by remember { mutableStateOf(false) }

    val badgeBg = when {
      isDue -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
      entry.isMemorized -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
      else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    }
    val badgeText = when {
      isDue -> MaterialTheme.colorScheme.error
      entry.isMemorized -> MaterialTheme.colorScheme.primary
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = colorResource(R.color.secondary_dark_background),
      border = BorderStroke(
        width = 1.dp,
        color = if (isDue) {
          MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        } else {
          colorResource(R.color.card_stroke_color)
        }
      ),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onPractice)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = entry.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
              text = scopeSummary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier.size(34.dp)
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_more_vert_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
              )
            }
            DropdownMenu(
              expanded = menuExpanded,
              onDismissRequest = { menuExpanded = false }
            ) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.hifz_edit_details)) },
                onClick = {
                  menuExpanded = false
                  onEdit()
                }
              )
              if (entry.isMemorized) {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.hifz_tracker_status_learning)) },
                  onClick = {
                    menuExpanded = false
                    onMarkLearning()
                  }
                )
              }
              DropdownMenuItem(
                text = {
                  Text(
                    text = stringResource(R.string.hifz_remove_entry),
                    color = MaterialTheme.colorScheme.error
                  )
                },
                onClick = {
                  menuExpanded = false
                  onRemove()
                }
              )
            }
          }
        }

        if (entry.note.isNotBlank()) {
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(end = 8.dp)
          ) {
            Icon(
              imageVector = QuranIcons.Notes,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = entry.note,
              style = MaterialTheme.typography.bodySmall,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              color = badgeText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
          }

          Spacer(modifier = Modifier.weight(1f))

          Surface(
            shape = RoundedCornerShape(9.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .clickable(onClick = onPractice)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_hafiz_mode_on),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(R.string.hifz_practice),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(9.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .clickable(onClick = onLogReview)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
              Icon(
                imageVector = QuranIcons.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(R.string.hifz_log_review_action),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }
      }
    }
  }

  companion object {
    fun newInstance(): HifzFragment = HifzFragment()
  }
}
