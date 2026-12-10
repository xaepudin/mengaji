@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.quran.labs.androidquran.ui.collection

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import kotlinx.coroutines.launch

data class JumpEntryItem(
  val index: Int,
  val name: String,
  val range: String,
  val ayahCount: Int,
  val note: String
)

/**
 * Clean Material 3 bottom sheet for collection reading display options (layout, translation,
 * Arabic text size, and entry order) — replaces the cluttered chip bar.
 */
class CollectionReadingOptionsSheetWrapper(
  context: Context,
  private val initialContinuous: Boolean,
  private val initialShowTranslation: Boolean,
  private val initialTextSizeSp: Int,
  private val minTextSizeSp: Int,
  private val maxTextSizeSp: Int,
  private val initialSort: CollectionEntrySort,
  private val showSortOptions: Boolean,
  private val onSetContinuous: (Boolean) -> Unit,
  private val onToggleTranslation: (onResolved: (Boolean) -> Unit) -> Unit,
  private val onSetTextSizeSp: (Int) -> Unit,
  private val onSelectSort: (CollectionEntrySort) -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        QuranTheme(useDarkTheme = isSystemInDarkTheme()) {
          OptionsSheet()
        }
      }
    }
    addView(composeView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
  }

  private fun dismissOnce() {
    if (!hasDismissed) {
      hasDismissed = true
      onDismissed()
    }
  }

  @Composable
  private fun OptionsSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var continuous by remember { mutableStateOf(initialContinuous) }
    var showTranslation by remember { mutableStateOf(initialShowTranslation) }
    var textSizeSp by remember { mutableIntStateOf(initialTextSizeSp) }
    var currentSort by remember { mutableStateOf(initialSort) }

    fun closeSheet() {
      scope.launch {
        try {
          sheetState.hide()
        } finally {
          dismissOnce()
        }
      }
    }

    ModalBottomSheet(
      onDismissRequest = ::dismissOnce,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.collection_reading_display_settings),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
          )
          IconButton(onClick = ::closeSheet) {
            Icon(
              imageVector = QuranIcons.Close,
              contentDescription = stringResource(R.string.hafiz_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Layout segmented control (Cards | Continuous)
        SectionLabel(stringResource(R.string.collection_reading_layout))
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            SegmentOption(
              label = stringResource(R.string.collection_reading_mode_cards),
              selected = !continuous,
              onClick = {
                if (continuous) {
                  continuous = false
                  onSetContinuous(false)
                }
              },
              modifier = Modifier.weight(1f)
            )
            SegmentOption(
              label = stringResource(R.string.collection_reading_mode_continuous),
              selected = continuous,
              onClick = {
                if (!continuous) {
                  continuous = true
                  onSetContinuous(true)
                }
              },
              modifier = Modifier.weight(1f)
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Translation switch
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
              onToggleTranslation { resolved -> showTranslation = resolved }
            }
            .padding(vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.ayah_search_chip_translation),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
          )
          Switch(
            checked = showTranslation,
            onCheckedChange = {
              onToggleTranslation { resolved -> showTranslation = resolved }
            }
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Arabic text size stepper
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.collection_reading_text_size),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
          )
          FilledTonalButton(
            onClick = {
              val next = (textSizeSp - 2).coerceAtLeast(minTextSizeSp)
              if (next != textSizeSp) {
                textSizeSp = next
                onSetTextSizeSp(next)
              }
            },
            enabled = textSizeSp > minTextSizeSp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp)
          ) {
            Text("A−", fontWeight = FontWeight.SemiBold)
          }
          Text(
            text = "${textSizeSp}sp",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
          )
          FilledTonalButton(
            onClick = {
              val next = (textSizeSp + 2).coerceAtMost(maxTextSizeSp)
              if (next != textSizeSp) {
                textSizeSp = next
                onSetTextSizeSp(next)
              }
            },
            enabled = textSizeSp < maxTextSizeSp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp)
          ) {
            Text("A+", fontWeight = FontWeight.SemiBold)
          }
        }

        if (showSortOptions) {
          Spacer(modifier = Modifier.height(16.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
          Spacer(modifier = Modifier.height(14.dp))

          SectionLabel(stringResource(R.string.collection_reading_order))
          Spacer(modifier = Modifier.height(8.dp))

          val options = listOf(
            CollectionEntrySort.MANUAL to R.string.collection_sort_manual,
            CollectionEntrySort.LOCATION_ASC to R.string.collection_sort_location_asc,
            CollectionEntrySort.LOCATION_DESC to R.string.collection_sort_location_desc
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (sort, labelRes) ->
              val isSelected = currentSort == sort
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                } else {
                  Color.Transparent
                },
                border = BorderStroke(
                  width = 1.dp,
                  color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                  } else {
                    MaterialTheme.colorScheme.outlineVariant
                  }
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    if (currentSort != sort) {
                      currentSort = sort
                      onSelectSort(sort)
                    }
                  }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                  Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                  )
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
      }
    }
  }

  @Composable
  private fun SectionLabel(text: String) {
    Text(
      text = text.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }

  @Composable
  private fun SegmentOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
  ) {
    Surface(
      shape = RoundedCornerShape(9.dp),
      color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
      shadowElevation = if (selected) 1.dp else 0.dp,
      modifier = modifier
        .clip(RoundedCornerShape(9.dp))
        .clickable(onClick = onClick)
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(vertical = 9.dp)
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
          color = if (selected) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          }
        )
      }
    }
  }

  companion object {
    fun show(
      context: Context,
      hostContainer: ViewGroup,
      initialContinuous: Boolean,
      initialShowTranslation: Boolean,
      initialTextSizeSp: Int,
      minTextSizeSp: Int,
      maxTextSizeSp: Int,
      initialSort: CollectionEntrySort,
      showSortOptions: Boolean,
      onSetContinuous: (Boolean) -> Unit,
      onToggleTranslation: (onResolved: (Boolean) -> Unit) -> Unit,
      onSetTextSizeSp: (Int) -> Unit,
      onSelectSort: (CollectionEntrySort) -> Unit
    ) {
      lateinit var wrapper: CollectionReadingOptionsSheetWrapper
      wrapper = CollectionReadingOptionsSheetWrapper(
        context = context,
        initialContinuous = initialContinuous,
        initialShowTranslation = initialShowTranslation,
        initialTextSizeSp = initialTextSizeSp,
        minTextSizeSp = minTextSizeSp,
        maxTextSizeSp = maxTextSizeSp,
        initialSort = initialSort,
        showSortOptions = showSortOptions,
        onSetContinuous = onSetContinuous,
        onToggleTranslation = onToggleTranslation,
        onSetTextSizeSp = onSetTextSizeSp,
        onSelectSort = onSelectSort,
        onDismissed = { hostContainer.removeView(wrapper) }
      )
      hostContainer.addView(
        wrapper,
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
    }
  }
}

/**
 * Modern, searchable Material 3 bottom sheet for jumping directly to any entry in a collection.
 */
class CollectionJumpToEntrySheetWrapper(
  context: Context,
  private val entries: List<JumpEntryItem>,
  private val currentEntryIndex: Int,
  private val onSelectEntry: (Int) -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        QuranTheme(useDarkTheme = isSystemInDarkTheme()) {
          JumpSheet()
        }
      }
    }
    addView(composeView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
  }

  private fun dismissOnce() {
    if (!hasDismissed) {
      hasDismissed = true
      onDismissed()
    }
  }

  @Composable
  private fun JumpSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filtered = remember(query, entries) {
      val q = query.trim().lowercase()
      if (q.isEmpty()) entries
      else entries.filter { item ->
        (item.index + 1).toString().contains(q) ||
          item.name.lowercase().contains(q) ||
          item.range.lowercase().contains(q) ||
          item.note.lowercase().contains(q)
      }
    }

    LaunchedEffect(Unit) {
      if (currentEntryIndex in entries.indices && query.isEmpty()) {
        listState.scrollToItem((currentEntryIndex - 1).coerceAtLeast(0))
      }
    }

    fun closeSheet(afterClose: (() -> Unit)? = null) {
      scope.launch {
        try {
          sheetState.hide()
        } finally {
          dismissOnce()
          afterClose?.invoke()
        }
      }
    }

    ModalBottomSheet(
      onDismissRequest = ::dismissOnce,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .imePadding()
          .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.collection_reading_jump_entry),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = pluralStringResource(R.plurals.collection_entry_count, entries.size, entries.size),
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

        if (entries.size >= 6) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.collection_reading_jump_search_hint)) },
            leadingIcon = {
              Icon(
                imageVector = QuranIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
            },
            trailingIcon = if (query.isNotEmpty()) {
              {
                IconButton(onClick = { query = "" }) {
                  Icon(
                    imageVector = QuranIcons.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            } else {
              null
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(140.dp)
          ) {
            Text(
              text = stringResource(R.string.hifz_filter_empty),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 420.dp)
          ) {
            itemsIndexed(filtered, key = { _, item -> item.index }) { _, item ->
              val isCurrent = item.index == currentEntryIndex
              val ayahCountText = pluralStringResource(
                R.plurals.collection_ayah_count,
                item.ayahCount,
                item.ayahCount
              )
              val showRange = item.range.isNotBlank() && item.range != item.name
              val subtitle = if (showRange) "${item.range} · $ayahCountText" else ayahCountText

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCurrent) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                  MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                  width = 1.dp,
                  color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                  } else {
                    MaterialTheme.colorScheme.outlineVariant
                  }
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable {
                    closeSheet { onSelectEntry(item.index) }
                  }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(34.dp)
                      .clip(CircleShape)
                      .background(
                        if (isCurrent) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        }
                      )
                  ) {
                    Text(
                      text = "${item.index + 1}",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimary
                      } else {
                        MaterialTheme.colorScheme.primary
                      }
                    )
                  }

                  Spacer(modifier = Modifier.width(12.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      if (isCurrent) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                          Text(
                            text = stringResource(R.string.collection_reading_jump_current),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    if (item.note.isNotBlank()) {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }

                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(
                    imageVector = QuranIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  companion object {
    fun show(
      context: Context,
      hostContainer: ViewGroup,
      entries: List<JumpEntryItem>,
      currentEntryIndex: Int,
      onSelectEntry: (Int) -> Unit
    ) {
      lateinit var wrapper: CollectionJumpToEntrySheetWrapper
      wrapper = CollectionJumpToEntrySheetWrapper(
        context = context,
        entries = entries,
        currentEntryIndex = currentEntryIndex,
        onSelectEntry = onSelectEntry,
        onDismissed = { hostContainer.removeView(wrapper) }
      )
      hostContainer.addView(
        wrapper,
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
    }
  }
}
