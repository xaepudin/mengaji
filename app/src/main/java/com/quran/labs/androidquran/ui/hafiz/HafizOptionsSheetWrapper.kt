package com.quran.labs.androidquran.ui.hafiz

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.HafizCoverStyle
import com.quran.labs.androidquran.data.HafizModeType
import com.quran.labs.androidquran.data.HafizRevealStyle
import com.quran.labs.androidquran.util.QuranSettings
import kotlinx.coroutines.launch

/**
 * Compact, visual in-reader Hifz Options bottom sheet matching PageThemeSheet's aesthetic.
 *
 * Uses miniature page-preview cards for Reveal Mode and Cover Style, 1-tap First-Words pills,
 * and a collapsible Gestures & Audio section so the mushaf stays visible above the sheet for
 * live preview.
 */
class HafizOptionsSheetWrapper(
  context: Context,
  private val quranSettings: QuranSettings,
  private val initialShowAudioBar: Boolean,
  private val onToggleAudioBar: (Boolean) -> Unit,
  private val onToggleKeepNavBar: (Boolean) -> Unit,
  private val onUpdateSettings: ((QuranSettings) -> Unit) -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        HafizOptionsModalSheet()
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
  private fun HafizOptionsModalSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val useDark = isSystemInDarkTheme() || quranSettings.isNightMode

    QuranTheme(useDarkTheme = useDark) {
      ModalBottomSheet(
        onDismissRequest = ::dispatchDismissOnce,
        sheetState = sheetState,
        scrimColor = Color.Transparent
      ) {
        HafizOptionsContent(
          isDarkPaper = quranSettings.isNightMode,
          onClose = {
            scope.launch {
              sheetState.hide()
              dispatchDismissOnce()
            }
          }
        )
      }
    }
  }

  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  private fun HafizOptionsContent(
    isDarkPaper: Boolean,
    onClose: () -> Unit
  ) {
    var modeType by remember { mutableStateOf(HafizModeType.fromKey(quranSettings.hafizModeType)) }
    var coverStyle by remember { mutableStateOf(HafizCoverStyle.fromKey(quranSettings.hafizCoverStyle)) }
    var firstWordsCount by remember { mutableIntStateOf(quranSettings.hafizFirstWordsCount) }
    var showAyahNumbers by remember { mutableStateOf(quranSettings.isHafizShowAyahNumbers) }
    var swipeEnabled by remember { mutableStateOf(quranSettings.isHafizSwipeEnabled) }
    var showAudioBar by remember { mutableStateOf(initialShowAudioBar) }
    var keepNavBar by remember { mutableStateOf(quranSettings.isHafizKeepNavigationBarVisible) }
    var gesturesExpanded by remember { mutableStateOf(true) }
    var shortPressStyle by remember {
      mutableStateOf(
        HafizRevealStyle.fromKey(
          quranSettings.getHafizShortPressStyleForMode(modeType),
          HafizRevealStyle.REVEAL
        )
      )
    }
    var longPressStyle by remember {
      mutableStateOf(
        HafizRevealStyle.fromKey(
          quranSettings.getHafizLongPressStyleForMode(modeType),
          HafizRevealStyle.REVEAL
        )
      )
    }

    val perPage = modeType == HafizModeType.PAGE

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 18.dp)
        .padding(bottom = 18.dp)
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.hafiz_options_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onClose) {
          Icon(
            imageVector = QuranIcons.Close,
            contentDescription = stringResource(R.string.hafiz_close)
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Visual Reveal Mode cards (Top to bottom vs Any ayah) with clarifying 1-line subtitles
      SectionLabel(stringResource(R.string.prefs_hafiz_mode_type_title))
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        VisualPreviewCard(
          label = stringResource(R.string.prefs_hafiz_mode_page),
          subtitle = stringResource(R.string.prefs_hafiz_mode_page_summary),
          selected = modeType == HafizModeType.PAGE,
          onClick = {
            if (modeType != HafizModeType.PAGE) {
              modeType = HafizModeType.PAGE
              shortPressStyle = HafizRevealStyle.fromKey(
                quranSettings.getHafizShortPressStyleForMode(HafizModeType.PAGE),
                HafizRevealStyle.REVEAL
              )
              longPressStyle = HafizRevealStyle.fromKey(
                quranSettings.getHafizLongPressStyleForMode(HafizModeType.PAGE),
                HafizRevealStyle.REVEAL
              )
              onUpdateSettings { settings ->
                settings.setHafizModeType(HafizModeType.PAGE.key)
              }
            }
          },
          modifier = Modifier.weight(1f)
        ) {
          ModeMiniPreview(perPage = true, isDark = isDarkPaper)
        }
        VisualPreviewCard(
          label = stringResource(R.string.prefs_hafiz_mode_ayah),
          subtitle = stringResource(R.string.prefs_hafiz_mode_ayah_summary),
          selected = modeType == HafizModeType.AYAH,
          onClick = {
            if (modeType != HafizModeType.AYAH) {
              modeType = HafizModeType.AYAH
              shortPressStyle = HafizRevealStyle.fromKey(
                quranSettings.getHafizShortPressStyleForMode(HafizModeType.AYAH),
                HafizRevealStyle.REVEAL
              )
              longPressStyle = HafizRevealStyle.fromKey(
                quranSettings.getHafizLongPressStyleForMode(HafizModeType.AYAH),
                HafizRevealStyle.REVEAL
              )
              onUpdateSettings { settings ->
                settings.setHafizModeType(HafizModeType.AYAH.key)
              }
            }
          },
          modifier = Modifier.weight(1f)
        ) {
          ModeMiniPreview(perPage = false, isDark = isDarkPaper)
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Visual Cover Appearance cards (Blank Paper vs Subtle Tint)
      SectionLabel(stringResource(R.string.prefs_hafiz_cover_style_title))
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        VisualPreviewCard(
          label = stringResource(R.string.prefs_hafiz_cover_style_blank),
          selected = coverStyle == HafizCoverStyle.BLANK,
          onClick = {
            if (coverStyle != HafizCoverStyle.BLANK) {
              coverStyle = HafizCoverStyle.BLANK
              onUpdateSettings { settings ->
                settings.setHafizCoverStyle(HafizCoverStyle.BLANK.key)
              }
            }
          },
          modifier = Modifier.weight(1f)
        ) {
          CoverMiniPreview(tinted = false, showAyahNumbers = showAyahNumbers, isDark = isDarkPaper)
        }
        VisualPreviewCard(
          label = stringResource(R.string.prefs_hafiz_cover_style_tint),
          selected = coverStyle == HafizCoverStyle.SUBTLE_TINT,
          onClick = {
            if (coverStyle != HafizCoverStyle.SUBTLE_TINT) {
              coverStyle = HafizCoverStyle.SUBTLE_TINT
              onUpdateSettings { settings ->
                settings.setHafizCoverStyle(HafizCoverStyle.SUBTLE_TINT.key)
              }
            }
          },
          modifier = Modifier.weight(1f)
        ) {
          CoverMiniPreview(tinted = true, showAyahNumbers = showAyahNumbers, isDark = isDarkPaper)
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Compact 1-tap First-Word Hints pill bar
      SectionLabel(stringResource(R.string.hafiz_first_words_stepper_title))
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        val presets = listOf(0, 1, 2, 3, 4)
        presets.forEach { count ->
          val selected = firstWordsCount == count
          val label = if (count == 0) {
            stringResource(R.string.hafiz_first_words_none_short)
          } else {
            count.toString()
          }
          PillChoice(
            label = label,
            selected = selected,
            onClick = {
              firstWordsCount = count
              onUpdateSettings { settings ->
                settings.setHafizModeEnabled(true)
                settings.setHafizFirstWordsCount(count)
              }
            },
            modifier = Modifier.weight(1f)
          )
        }
        val extraSelected = firstWordsCount > 4
        PillChoice(
          label = if (extraSelected) "$firstWordsCount+" else "+",
          selected = extraSelected,
          onClick = {
            val next = if (firstWordsCount < 4) 5 else (firstWordsCount + 1).coerceAtMost(MAX_FIRST_WORDS)
            firstWordsCount = next
            onUpdateSettings { settings ->
              settings.setHafizModeEnabled(true)
              settings.setHafizFirstWordsCount(next)
            }
          },
          modifier = Modifier.weight(0.85f)
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Quick Icon-Labeled Toggles
      IconToggleRow(
        badgeText = "۝",
        title = stringResource(R.string.prefs_hafiz_show_ayah_numbers_title),
        checked = showAyahNumbers,
        onCheckedChange = { checked ->
          showAyahNumbers = checked
          onUpdateSettings { settings ->
            settings.setHafizShowAyahNumbers(checked)
          }
        }
      )

      IconToggleRow(
        badgeText = "♪",
        title = stringResource(R.string.hafiz_options_audio_bar),
        checked = showAudioBar,
        onCheckedChange = { checked ->
          showAudioBar = checked
          onToggleAudioBar(checked)
        }
      )

      IconToggleRow(
        badgeText = "▬",
        title = stringResource(R.string.hafiz_options_keep_nav_bar),
        checked = keepNavBar,
        onCheckedChange = { checked ->
          keepNavBar = checked
          onToggleKeepNavBar(checked)
        }
      )

      Spacer(modifier = Modifier.height(4.dp))
      HorizontalDivider()

      // Gestures section (expanded by default; shows active mode badge so per-mode gestures are clear)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { gesturesExpanded = !gesturesExpanded }
          .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.hafiz_options_gestures),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        ) {
          Text(
            text = stringResource(
              if (perPage) R.string.prefs_hafiz_mode_page else R.string.prefs_hafiz_mode_ayah
            ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        Icon(
          imageVector = QuranIcons.ExpandMore,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .size(20.dp)
            .rotate(if (gesturesExpanded) 180f else 0f)
        )
      }

      AnimatedVisibility(visible = gesturesExpanded) {
        val gestureTransition = rememberInfiniteTransition(label = "hafizGesturePreviews")
        val phase by gestureTransition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
          ),
          label = "gesturePhase"
        )

        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          // Short press card with its own live preview
          GestureOptionCard(
            title = stringResource(R.string.prefs_hafiz_short_press_title),
            subtitle = stringResource(
              when {
                shortPressStyle == HafizRevealStyle.WORD_BY_WORD -> R.string.prefs_hafiz_action_word
                perPage -> R.string.prefs_hafiz_action_reveal_next_ayah
                else -> R.string.prefs_hafiz_action_reveal_ayah
              }
            ),
            preview = {
              GestureMiniCanvas(
                demoType = 0,
                phase = phase,
                perPage = perPage,
                shortPressStyle = shortPressStyle,
                longPressStyle = longPressStyle,
                isDark = isDarkPaper
              )
            }
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              FilterChip(
                selected = shortPressStyle == HafizRevealStyle.REVEAL,
                onClick = {
                  shortPressStyle = HafizRevealStyle.REVEAL
                  onUpdateSettings {
                    it.setHafizShortPressStyleForMode(modeType, HafizRevealStyle.REVEAL.key)
                  }
                },
                label = {
                  Text(
                    stringResource(
                      if (perPage) R.string.prefs_hafiz_action_reveal_next_ayah
                      else R.string.prefs_hafiz_action_reveal_ayah
                    )
                  )
                }
              )
              FilterChip(
                selected = shortPressStyle == HafizRevealStyle.WORD_BY_WORD,
                onClick = {
                  shortPressStyle = HafizRevealStyle.WORD_BY_WORD
                  onUpdateSettings {
                    it.setHafizShortPressStyleForMode(modeType, HafizRevealStyle.WORD_BY_WORD.key)
                  }
                },
                label = { Text(stringResource(R.string.prefs_hafiz_action_word)) }
              )
            }
          }

          // Long press card with its own live preview
          GestureOptionCard(
            title = stringResource(R.string.prefs_hafiz_long_press_title),
            subtitle = stringResource(
              when {
                longPressStyle == HafizRevealStyle.WORD_BY_WORD_CONTINUOUS ->
                  R.string.prefs_hafiz_action_word_continuous
                longPressStyle == HafizRevealStyle.WORD_BY_WORD -> R.string.prefs_hafiz_action_word
                perPage -> R.string.prefs_hafiz_action_reveal_until_ayah
                else -> R.string.prefs_hafiz_action_reveal_ayah
              }
            ),
            preview = {
              GestureMiniCanvas(
                demoType = 1,
                phase = phase,
                perPage = perPage,
                shortPressStyle = shortPressStyle,
                longPressStyle = longPressStyle,
                isDark = isDarkPaper
              )
            }
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              FilterChip(
                selected = longPressStyle == HafizRevealStyle.REVEAL,
                onClick = {
                  longPressStyle = HafizRevealStyle.REVEAL
                  onUpdateSettings {
                    it.setHafizLongPressStyleForMode(modeType, HafizRevealStyle.REVEAL.key)
                  }
                },
                label = {
                  Text(
                    stringResource(
                      if (perPage) R.string.prefs_hafiz_action_reveal_until_ayah
                      else R.string.prefs_hafiz_action_reveal_ayah
                    )
                  )
                }
              )
              if (!perPage) {
                FilterChip(
                  selected = longPressStyle == HafizRevealStyle.WORD_BY_WORD,
                  onClick = {
                    longPressStyle = HafizRevealStyle.WORD_BY_WORD
                    onUpdateSettings {
                      it.setHafizLongPressStyleForMode(modeType, HafizRevealStyle.WORD_BY_WORD.key)
                    }
                  },
                  label = { Text(stringResource(R.string.prefs_hafiz_action_word)) }
                )
              }
              FilterChip(
                selected = longPressStyle == HafizRevealStyle.WORD_BY_WORD_CONTINUOUS,
                onClick = {
                  longPressStyle = HafizRevealStyle.WORD_BY_WORD_CONTINUOUS
                  onUpdateSettings {
                    it.setHafizLongPressStyleForMode(
                      modeType,
                      HafizRevealStyle.WORD_BY_WORD_CONTINUOUS.key
                    )
                  }
                },
                label = { Text(stringResource(R.string.prefs_hafiz_action_word_continuous)) }
              )
            }
          }

          // Swipe card with its own live preview (per-page mode)
          if (perPage) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  val next = !swipeEnabled
                  swipeEnabled = next
                  onUpdateSettings { it.setHafizSwipeEnabled(next) }
                }
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp)
              ) {
                Box(
                  modifier = Modifier
                    .width(74.dp)
                    .height(48.dp)
                    .alpha(if (swipeEnabled) 1f else 0.35f)
                ) {
                  GestureMiniCanvas(
                    demoType = 2,
                    phase = if (swipeEnabled) phase else 0.15f,
                    perPage = true,
                    shortPressStyle = shortPressStyle,
                    longPressStyle = longPressStyle,
                    isDark = isDarkPaper
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.prefs_hafiz_swipe_enabled_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                  )
                  Text(
                    text = stringResource(R.string.prefs_hafiz_swipe_enabled_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                  checked = swipeEnabled,
                  onCheckedChange = { checked ->
                    swipeEnabled = checked
                    onUpdateSettings { settings ->
                      settings.setHafizSwipeEnabled(checked)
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

  @Composable
  private fun GestureOptionCard(
    title: String,
    subtitle: String,
    preview: @Composable () -> Unit,
    controls: @Composable () -> Unit
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            modifier = Modifier
              .width(74.dp)
              .height(48.dp)
          ) {
            preview()
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = title,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        controls()
      }
    }
  }

  @Composable
  private fun GestureMiniCanvas(
    demoType: Int,
    phase: Float,
    perPage: Boolean,
    shortPressStyle: HafizRevealStyle,
    longPressStyle: HafizRevealStyle,
    isDark: Boolean
  ) {
    val paperColor = if (isDark) Color(0xFF1F2224) else Color(0xFFFAF7EE)
    val revealedColor = if (isDark) Color(0xFFDCE2E6) else Color(0xFF33383D)
    val hiddenColor = if (isDark) Color(0x26FFFFFF) else Color(0x1A212529)
    val accent = MaterialTheme.colorScheme.primary

    Box(
      modifier = Modifier
        .fillMaxSize()
        .clip(RoundedCornerShape(8.dp))
        .border(
          width = 0.75.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
          shape = RoundedCornerShape(8.dp)
        )
        .background(paperColor)
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val padX = size.width * 0.10f
        val totalW = size.width - padX * 2
        val lineH = size.height * 0.14f
        val ys = listOf(size.height * 0.17f, size.height * 0.43f, size.height * 0.69f)

        fun drawLineFractionRtl(lineIdx: Int, fraction: Float) {
          val y = ys[lineIdx]
          val f = fraction.coerceIn(0f, 1f)
          drawRoundRect(
            color = hiddenColor,
            topLeft = Offset(padX, y),
            size = Size(totalW, lineH),
            cornerRadius = CornerRadius(lineH / 2, lineH / 2)
          )
          if (f > 0.01f) {
            val w = totalW * f
            drawRoundRect(
              color = revealedColor,
              topLeft = Offset(padX + totalW - w, y),
              size = Size(w, lineH),
              cornerRadius = CornerRadius(lineH / 2, lineH / 2)
            )
          }
        }

        when (demoType) {
          0 -> {
            // Short press demo
            val isWord = shortPressStyle == HafizRevealStyle.WORD_BY_WORD
            val step = (phase * 4f).toInt()
            val pulse = (phase * 4f) % 1f
            if (isWord) {
              val frac = when (step) {
                0 -> 0f
                1 -> 0.33f
                2 -> 0.67f
                else -> 1f
              }
              drawLineFractionRtl(0, frac)
              drawLineFractionRtl(1, 0f)
              drawLineFractionRtl(2, 0f)
            } else if (perPage) {
              drawLineFractionRtl(0, if (step >= 1) 1f else 0f)
              drawLineFractionRtl(1, if (step >= 2) 1f else 0f)
              drawLineFractionRtl(2, if (step >= 3) 1f else 0f)
            } else {
              drawLineFractionRtl(0, 0f)
              drawLineFractionRtl(1, if (step in 1..2) 1f else 0f)
              drawLineFractionRtl(2, 0f)
            }
            val tapY = if (!perPage && !isWord) ys[1] + lineH / 2 else ys[0] + lineH / 2
            val tapX = size.width * 0.56f
            if (pulse < 0.45f) {
              val p = pulse / 0.45f
              drawCircle(
                color = accent.copy(alpha = (1f - p) * 0.6f),
                radius = 5.5f + p * 11f,
                center = Offset(tapX, tapY)
              )
            }
            drawCircle(color = accent, radius = 4.5f, center = Offset(tapX, tapY))
          }

          1 -> {
            // Long press demo
            val isContinuous = longPressStyle == HafizRevealStyle.WORD_BY_WORD_CONTINUOUS
            val isWord = longPressStyle == HafizRevealStyle.WORD_BY_WORD
            val holding = phase in 0.15f..0.85f
            val holdProg = ((phase - 0.15f) / 0.70f).coerceIn(0f, 1f)
            if (isContinuous) {
              val rev = (holdProg * 9f).toInt()
              drawLineFractionRtl(0, (rev.coerceIn(0, 3)) / 3f)
              drawLineFractionRtl(1, ((rev - 3).coerceIn(0, 3)) / 3f)
              drawLineFractionRtl(2, ((rev - 6).coerceIn(0, 3)) / 3f)
            } else if (isWord) {
              val frac = if (phase < 0.35f) 0f else if (phase < 0.7f) 0.35f else 0.7f
              drawLineFractionRtl(0, 0f)
              drawLineFractionRtl(1, frac)
              drawLineFractionRtl(2, 0f)
            } else if (perPage) {
              val revealed = phase >= 0.42f
              drawLineFractionRtl(0, if (revealed) 1f else 0f)
              drawLineFractionRtl(1, if (revealed) 1f else 0f)
              drawLineFractionRtl(2, 0f)
            } else {
              val revealed = phase >= 0.42f
              drawLineFractionRtl(0, 0f)
              drawLineFractionRtl(1, if (revealed) 1f else 0f)
              drawLineFractionRtl(2, 0f)
            }
            val holdCenter = Offset(size.width * 0.52f, ys[1] + lineH / 2)
            if (holding) {
              drawCircle(
                color = accent.copy(alpha = 0.28f),
                radius = 8.5f + holdProg * 9f,
                center = holdCenter
              )
            }
            drawCircle(
              color = if (holding) accent else accent.copy(alpha = 0.5f),
              radius = 5f,
              center = holdCenter
            )
          }

          else -> {
            // Swipe down (reveal) then swipe up (hide)
            val swipingDown = phase < 0.5f
            val localP = if (swipingDown) phase * 2f else (phase - 0.5f) * 2f
            drawLineFractionRtl(0, 1f)
            drawLineFractionRtl(
              1,
              if (swipingDown && localP > 0.45f) 1f else if (!swipingDown && localP < 0.45f) 1f else 0f
            )
            drawLineFractionRtl(2, 0f)

            val x = size.width * 0.5f
            val startY = if (swipingDown) size.height * 0.22f else size.height * 0.78f
            val endY = if (swipingDown) size.height * 0.78f else size.height * 0.22f
            val curY = startY + (endY - startY) * localP
            drawLine(
              color = accent.copy(alpha = 0.35f),
              start = Offset(x, startY),
              end = Offset(x, curY),
              strokeWidth = 3.2f,
              cap = StrokeCap.Round
            )
            drawCircle(color = accent, radius = 5f, center = Offset(x, curY))
          }
        }
      }
    }
  }

  @Composable
  private fun SectionLabel(text: String) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }

  @Composable
  private fun VisualPreviewCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    preview: @Composable () -> Unit
  ) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = if (selected) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
      MaterialTheme.colorScheme.surface
    }

    Box(
      modifier = modifier
        .clip(shape)
        .background(containerColor, shape)
        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(10.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
        ) {
          preview()
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
          color = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          textAlign = TextAlign.Center
        )
        if (subtitle != null) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp
          )
        }
      }
      if (selected) {
        Icon(
          imageVector = QuranIcons.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(18.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(2.5.dp)
        )
      }
    }
  }

  @Composable
  private fun ModeMiniPreview(perPage: Boolean, isDark: Boolean) {
    val paperColor = if (isDark) Color(0xFF1F2224) else Color(0xFFFAF7EE)
    val revealedLine = if (isDark) Color(0xFFDCE2E6) else Color(0xFF33383D)
    val hiddenBar = if (isDark) Color(0x28FFFFFF) else Color(0x1C212529)
    val accent = MaterialTheme.colorScheme.primary

    Canvas(modifier = Modifier.fillMaxSize().background(paperColor)) {
      val padX = size.width * 0.12f
      val barW = size.width - padX * 2
      val lineH = size.height * 0.13f
      val ys = listOf(size.height * 0.18f, size.height * 0.44f, size.height * 0.70f)

      if (perPage) {
        // Top line revealed, middle partially revealed (RTL: right half visible), bottom hidden
        drawRoundRect(
          color = revealedLine,
          topLeft = Offset(padX, ys[0]),
          size = Size(barW, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = revealedLine,
          topLeft = Offset(padX + barW * 0.45f, ys[1]),
          size = Size(barW * 0.55f, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = hiddenBar,
          topLeft = Offset(padX, ys[1]),
          size = Size(barW * 0.38f, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = hiddenBar,
          topLeft = Offset(padX, ys[2]),
          size = Size(barW, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        // Small vertical flow arrow on the left margin
        val ax = padX * 0.48f
        drawLine(
          color = accent,
          start = Offset(ax, ys[0] + lineH / 2),
          end = Offset(ax, ys[2] + lineH / 2),
          strokeWidth = 2.2f,
          cap = StrokeCap.Round
        )
      } else {
        // Independent ayahs: top hidden, middle revealed & highlighted, bottom hidden
        drawRoundRect(
          color = hiddenBar,
          topLeft = Offset(padX, ys[0]),
          size = Size(barW, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = accent.copy(alpha = 0.22f),
          topLeft = Offset(padX - 4f, ys[1] - 4f),
          size = Size(barW + 8f, lineH + 8f),
          cornerRadius = CornerRadius(lineH, lineH)
        )
        drawRoundRect(
          color = revealedLine,
          topLeft = Offset(padX, ys[1]),
          size = Size(barW, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = hiddenBar,
          topLeft = Offset(padX, ys[2]),
          size = Size(barW, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
      }
    }
  }

  @Composable
  private fun CoverMiniPreview(
    tinted: Boolean,
    showAyahNumbers: Boolean,
    isDark: Boolean
  ) {
    val paperColor = if (isDark) Color(0xFF1F2224) else Color(0xFFFAF7EE)
    val revealedLine = if (isDark) Color(0xFFDCE2E6) else Color(0xFF33383D)
    val tintBar = if (isDark) Color(0x2AFFFFFF) else Color(0x1E212529)
    val markerColor = if (isDark) Color(0x99FFFFFF) else Color(0x8833383D)

    Canvas(modifier = Modifier.fillMaxSize().background(paperColor)) {
      val padX = size.width * 0.10f
      val barW = size.width - padX * 2
      val lineH = size.height * 0.14f
      val ys = listOf(size.height * 0.18f, size.height * 0.45f, size.height * 0.72f)

      // Top line revealed as context
      drawRoundRect(
        color = revealedLine,
        topLeft = Offset(padX + barW * 0.18f, ys[0]),
        size = Size(barW * 0.82f, lineH),
        cornerRadius = CornerRadius(lineH / 2, lineH / 2)
      )

      // Bottom two lines covered: either subtle tint bars or pure blank paper
      if (tinted) {
        drawRoundRect(
          color = tintBar,
          topLeft = Offset(padX + barW * 0.18f, ys[1]),
          size = Size(barW * 0.82f, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
        drawRoundRect(
          color = tintBar,
          topLeft = Offset(padX + barW * 0.18f, ys[2]),
          size = Size(barW * 0.82f, lineH),
          cornerRadius = CornerRadius(lineH / 2, lineH / 2)
        )
      }

      // Ayah number markers on the left (RTL end of ayah)
      if (showAyahNumbers) {
        val markerR = lineH * 0.65f
        val cx = padX + markerR
        for (y in ys) {
          drawCircle(
            color = markerColor,
            radius = markerR,
            center = Offset(cx, y + lineH / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
          )
        }
      }
    }
  }

  @Composable
  private fun PillChoice(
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
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
      },
      border = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
      } else {
        null
      },
      modifier = modifier
        .height(36.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color = if (selected) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.onSurface
          }
        )
      }
    }
  }

  @Composable
  private fun IconToggleRow(
    badgeText: String,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
      ) {
        Text(
          text = badgeText,
          fontSize = 15.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f)
      )
      Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
  }

  companion object {
    private const val MAX_FIRST_WORDS = 8
  }
}
