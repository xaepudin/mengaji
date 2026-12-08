package com.quran.labs.androidquran.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.quran.labs.androidquran.ui.hafiz.AddHifzEntrySheet
import com.quran.labs.androidquran.ui.hafiz.EditHifzEntryDialog
import com.quran.labs.androidquran.ui.hafiz.HifzEntryReviewModal
import com.quran.labs.androidquran.ui.hafiz.formatHifzEntryScope
import com.quran.labs.androidquran.ui.hafiz.formatHifzEntryStatus
import com.quran.labs.androidquran.ui.QuranActivity
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.HifzEntry
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

/**
 * Dedicated home-screen tab for user-curated Hifz memorization targets (Surahs, Pages, or Custom
 * Ayah ranges). Users explicitly add what they are memorizing, launch Hifz practice directly from
 * any entry, and log Muraja'ah reviews at their own pace.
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
    var showAddSheet by remember { mutableStateOf(false) }
    var reviewingEntry by remember { mutableStateOf<HifzEntry?>(null) }
    var editingEntry by remember { mutableStateOf<HifzEntry?>(null) }

    val dueCount = remember(entries, now) { entries.count { it.isDue(now) } }
    val learningCount = remember(entries) { entries.count { it.isLearning } }
    val memorizedCount = remember(entries) { entries.count { it.isMemorized } }

    val visibleEntries = remember(entries, activeFilter, now) {
      val filtered = when (activeFilter) {
        Filter.ALL -> entries
        Filter.DUE -> entries.filter { it.isDue(now) }
        Filter.LEARNING -> entries.filter { it.isLearning }
        Filter.MEMORIZED -> entries.filter { it.isMemorized }
      }
      filtered.sortedWith(
        compareBy<HifzEntry>(
          {
            when {
              it.isDue(now) -> 0
              it.isLearning -> 1
              else -> 2
            }
          },
          { if (it.isMemorized && it.nextReviewAt > 0L) it.nextReviewAt else Long.MAX_VALUE },
          { -it.createdAt }
        )
      )
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
    ) {
      if (entries.isEmpty()) {
        HifzEmptyState(
          onAddClick = { showAddSheet = true },
          modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = 32.dp)
        )
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          // Calm summary line
          Text(
            text = stringResource(R.string.hifz_summary_counts, dueCount, learningCount, memorizedCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
          )

          // Filter chips
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            item {
              FilterChip(
                selected = activeFilter == Filter.ALL,
                onClick = { activeFilter = Filter.ALL },
                label = { Text(stringResource(R.string.hifz_filter_all)) }
              )
            }
            item {
              val label = if (dueCount > 0) {
                "${stringResource(R.string.hifz_filter_due)} ($dueCount)"
              } else {
                stringResource(R.string.hifz_filter_due)
              }
              FilterChip(
                selected = activeFilter == Filter.DUE,
                onClick = { activeFilter = Filter.DUE },
                label = { Text(label) }
              )
            }
            item {
              FilterChip(
                selected = activeFilter == Filter.LEARNING,
                onClick = { activeFilter = Filter.LEARNING },
                label = { Text(stringResource(R.string.hifz_filter_learning)) }
              )
            }
            item {
              FilterChip(
                selected = activeFilter == Filter.MEMORIZED,
                onClick = { activeFilter = Filter.MEMORIZED },
                label = { Text(stringResource(R.string.hifz_filter_memorized)) }
              )
            }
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
  private fun HifzEmptyState(
    onAddClick: () -> Unit,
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
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(
        width = 1.dp,
        color = if (isDue) {
          MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        } else {
          MaterialTheme.colorScheme.outlineVariant
        }
      ),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = entry.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = scopeSummary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = badgeBg) {
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = badgeText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }

          Box {
            IconButton(onClick = { menuExpanded = true }) {
              Icon(
                painter = painterResource(R.drawable.ic_more_vert_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(end = 8.dp)
          ) {
            Icon(
              imageVector = QuranIcons.Notes,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = entry.note,
              style = MaterialTheme.typography.bodySmall,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilledTonalButton(
            onClick = onPractice,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_hafiz_mode_on),
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.hifz_practice))
          }

          OutlinedButton(
            onClick = onLogReview,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(
              imageVector = QuranIcons.CheckCircle,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.hifz_log_review_action))
          }
        }
      }
    }
  }

  companion object {
    fun newInstance(): HifzFragment = HifzFragment()
  }
}
