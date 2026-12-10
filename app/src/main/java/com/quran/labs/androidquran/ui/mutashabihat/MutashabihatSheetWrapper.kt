package com.quran.labs.androidquran.ui.mutashabihat

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.mutashabihat.MutashabihMatch
import com.quran.labs.androidquran.mutashabihat.MutashabihResult
import com.quran.labs.androidquran.mutashabihat.MutashabihatRepository
import com.quran.labs.androidquran.mutashabihat.WordDiffToken
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.QuranUtils
import kotlinx.coroutines.launch

/**
 * Material 3 in-reader bottom sheet inspecting Mutashabihat (similar verses across the Quran)
 * with live word-level difference highlighting between the current ayah and each match.
 */
@OptIn(ExperimentalMaterial3Api::class)
class MutashabihatSheetWrapper private constructor(
  context: Context,
  private val useDarkTheme: Boolean,
  private val ayah: SuraAyah,
  private val mutashabihatRepository: MutashabihatRepository,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  private val onJumpToAyah: (SuraAyah) -> Unit,
  private val onAddNoteForPair: (source: SuraAyah, title: String) -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        MutashabihatModalSheet()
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
  private fun MutashabihatModalSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    var loading by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<MutashabihResult?>(null) }
    var selectedMatchIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(ayah) {
      loading = true
      result = runCatching {
        mutashabihatRepository.findSimilar(ayah.sura, ayah.ayah, limit = 15)
      }.getOrNull()
      selectedMatchIndex = 0
      loading = false
    }

    val sourceSuraName = remember(ayah) {
      quranDisplayData.getSuraName(ctx, ayah.sura, false)
    }
    val sourceRef = "$sourceSuraName · ${ayah.sura}:${ayah.ayah}"
    val quranFont = remember(ctx) { FontFamily(TypefaceManager.getMeQuranTypeface(ctx)) }

    QuranTheme(useDarkTheme = useDarkTheme) {
      val sourceDiffBg = if (useDarkTheme) Color(0x4DE5A93B) else Color(0x38D98A00)
      val sourceDiffText = if (useDarkTheme) Color(0xFFFFE09E) else Color(0xFF7A4A00)
      val candDiffBg = if (useDarkTheme) Color(0x4D4CA8E0) else Color(0x2E1565C0)
      val candDiffText = if (useDarkTheme) Color(0xFFB3E0FF) else Color(0xFF0D47A1)

      ModalBottomSheet(
        onDismissRequest = ::dispatchDismissOnce,
        sheetState = sheetState
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
        ) {
          // Header
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.mutashabihat_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = sourceRef,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
              )
            }
            IconButton(
              onClick = {
                scope.launch {
                  sheetState.hide()
                  dispatchDismissOnce()
                }
              }
            ) {
              Icon(
                imageVector = QuranIcons.Close,
                contentDescription = stringResource(R.string.hafiz_close)
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          if (loading) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = stringResource(R.string.mutashabihat_loading),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          } else {
            val loaded = result
            val matches = loaded?.matches.orEmpty()
            val activeMatch = matches.getOrNull(selectedMatchIndex)

            // Pinned current verse card (highlights words that differ from the selected match)
            if (loaded != null) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp)
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = stringResource(R.string.mutashabihat_current_verse),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (activeMatch != null) {
                      DiffLegendPill(
                        label = stringResource(R.string.mutashabihat_diff_legend),
                        bgColor = sourceDiffBg,
                        textColor = sourceDiffText
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    if (activeMatch != null) {
                      DiffHighlightedArabicText(
                        tokens = activeMatch.sourceDiff,
                        quranFont = quranFont,
                        diffBg = sourceDiffBg,
                        diffText = sourceDiffText
                      )
                    } else {
                      Text(
                        text = loaded.source.text,
                        fontFamily = quranFont,
                        fontSize = 20.sp,
                        lineHeight = 34.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                      )
                    }
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (matches.isEmpty()) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 24.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(52.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = QuranIcons.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(12.dp))
                  Text(
                    text = stringResource(R.string.mutashabihat_empty_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = stringResource(R.string.mutashabihat_empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                  )
                }
              }
            } else {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = pluralStringResource(R.plurals.mutashabihat_matches_count, matches.size, matches.size),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                  text = stringResource(R.string.mutashabihat_tap_to_compare),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Spacer(modifier = Modifier.height(8.dp))

              LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(max = 400.dp)
              ) {
                itemsIndexed(matches, key = { _, m -> "${m.sura}:${m.ayah}" }) { idx, match ->
                  val isSelected = idx == selectedMatchIndex
                  val candSuraName = remember(match.sura) {
                    quranDisplayData.getSuraName(ctx, match.sura, false)
                  }
                  val candPage = remember(match.sura, match.ayah) {
                    quranInfo.getPageFromSuraAyah(match.sura, match.ayah)
                  }
                  MutashabihMatchCard(
                    match = match,
                    suraName = candSuraName,
                    page = candPage,
                    selected = isSelected,
                    quranFont = quranFont,
                    diffBg = candDiffBg,
                    diffText = candDiffText,
                    onSelect = { selectedMatchIndex = idx },
                    onJump = {
                      scope.launch {
                        sheetState.hide()
                        dispatchDismissOnce()
                        onJumpToAyah(SuraAyah(match.sura, match.ayah))
                      }
                    },
                    onAddNote = {
                      val noteTitle = ctx.getString(
                        R.string.mutashabihat_note_prefill_title,
                        "$sourceSuraName ${ayah.sura}:${ayah.ayah}",
                        "$candSuraName ${match.sura}:${match.ayah}"
                      )
                      scope.launch {
                        sheetState.hide()
                        dispatchDismissOnce()
                        onAddNoteForPair(ayah, noteTitle)
                      }
                    }
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  @Composable
  private fun MutashabihMatchCard(
    match: MutashabihMatch,
    suraName: String,
    page: Int,
    selected: Boolean,
    quranFont: FontFamily,
    diffBg: Color,
    diffText: Color,
    onSelect: () -> Unit,
    onJump: () -> Unit,
    onAddNote: () -> Unit
  ) {
    val badgeText = if (match.similarityPercent >= 100) {
      stringResource(R.string.mutashabihat_exact_match)
    } else {
      stringResource(R.string.mutashabihat_percent_match, match.similarityPercent)
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
      } else {
        MaterialTheme.colorScheme.surface
      },
      border = BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        }
      ),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onSelect)
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "$suraName · ${match.sura}:${match.ayah}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
          )
          Text(
            text = stringResource(R.string.hifz_page_single, page),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (match.similarityPercent >= 100) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceVariant
            }
          ) {
            Text(
              text = badgeText,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = if (match.similarityPercent >= 100) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          DiffHighlightedArabicText(
            tokens = match.candidateDiff,
            quranFont = quranFont,
            diffBg = diffBg,
            diffText = diffText
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onAddNote) {
            Icon(
              imageVector = QuranIcons.Notes,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.mutashabihat_add_note))
          }
          TextButton(onClick = onJump) {
            Icon(
              imageVector = QuranIcons.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.mutashabihat_jump_verse))
          }
        }
      }
    }
  }

  @Composable
  private fun DiffHighlightedArabicText(
    tokens: List<WordDiffToken>,
    quranFont: FontFamily,
    diffBg: Color,
    diffText: Color
  ) {
    val normalColor = MaterialTheme.colorScheme.onSurface
    val annotated = remember(tokens, diffBg, diffText, normalColor) {
      buildAnnotatedString {
        tokens.forEachIndexed { idx, token ->
          if (idx > 0) append(' ')
          if (token.isDifferent) {
            withStyle(
              SpanStyle(
                background = diffBg,
                color = diffText,
                fontWeight = FontWeight.SemiBold
              )
            ) {
              append(token.text)
            }
          } else {
            withStyle(SpanStyle(color = normalColor)) {
              append(token.text)
            }
          }
        }
      }
    }
    Text(
      text = annotated,
      fontFamily = quranFont,
      fontSize = 19.sp,
      lineHeight = 34.sp,
      modifier = Modifier.fillMaxWidth()
    )
  }

  @Composable
  private fun DiffLegendPill(
    label: String,
    bgColor: Color,
    textColor: Color
  ) {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = bgColor
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = textColor,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
      )
    }
  }

  companion object {
    fun show(
      context: Context,
      hostContainer: ViewGroup,
      useDarkTheme: Boolean,
      ayah: SuraAyah,
      mutashabihatRepository: MutashabihatRepository,
      quranInfo: QuranInfo,
      quranDisplayData: QuranDisplayData,
      onJumpToAyah: (SuraAyah) -> Unit,
      onAddNoteForPair: (source: SuraAyah, title: String) -> Unit,
      onDismissed: () -> Unit
    ) {
      val wrapper = MutashabihatSheetWrapper(
        context = context,
        useDarkTheme = useDarkTheme,
        ayah = ayah,
        mutashabihatRepository = mutashabihatRepository,
        quranInfo = quranInfo,
        quranDisplayData = quranDisplayData,
        onJumpToAyah = onJumpToAyah,
        onAddNoteForPair = onAddNoteForPair,
        onDismissed = onDismissed
      )
      hostContainer.removeAllViews()
      hostContainer.addView(
        wrapper,
        LayoutParams.MATCH_PARENT,
        LayoutParams.MATCH_PARENT
      )
    }
  }
}
