package com.quran.labs.androidquran.ui.fragment

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.quran.common.search.SearchTextUtil
import com.quran.data.core.QuranInfo
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.ui.helpers.JumpDestination
import com.quran.labs.androidquran.util.QuranUtils
import dev.zacsweers.metro.Inject
import com.quran.mobile.common.ui.core.R as UiCoreR

/**
 * Clean, single-view Material 3 bottom sheet for jumping to a page, Juz, or Surah & Ayah.
 */
class JumpFragment : BottomSheetDialogFragment() {

  @Inject
  lateinit var quranInfo: QuranInfo

  private data class SuraOption(
    val number: Int,
    val name: String,
    val displayLabel: String,
    val searchable: String,
    val ayahCount: Int,
    val startPage: Int
  )

  override fun onAttach(context: Context) {
    super.onAttach(context)
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
  }

  override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
    val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
    dialog.setOnShowListener {
      val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
      sheet?.setBackgroundColor(Color.TRANSPARENT)
      dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
      @Suppress("DEPRECATION")
      dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
      dialog.behavior.apply {
        state = BottomSheetBehavior.STATE_EXPANDED
        skipCollapsed = true
      }
    }
    return dialog
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View {
    val suraNames = resources.getStringArray(UiCoreR.array.sura_names)
    val isRtl = suraNames.firstOrNull()?.let { SearchTextUtil.isRtl(it) } == true
    val suraOptions = suraNames.mapIndexed { idx, name ->
      val num = idx + 1
      val display = "${QuranUtils.getLocalizedNumber(num)}. $name"
      SuraOption(
        number = num,
        name = name,
        displayLabel = display,
        searchable = SearchTextUtil.asSearchableString(display, isRtl),
        ayahCount = quranInfo.getNumberOfAyahs(num),
        startPage = quranInfo.getPageFromSuraAyah(num, 1)
      )
    }

    return ComposeView(requireContext()).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        QuranTheme(useDarkTheme = isSystemInDarkTheme()) {
          JumpSheetContent(
            suraOptions = suraOptions,
            isRtl = isRtl,
            onJump = { page, sura, ayah ->
              dismissAllowingStateLoss()
              (activity as? JumpDestination)?.jumpToAndHighlight(page, sura, ayah)
            },
            onClose = { dismissAllowingStateLoss() }
          )
        }
      }
    }
  }

  @Composable
  private fun JumpSheetContent(
    suraOptions: List<SuraOption>,
    isRtl: Boolean,
    onJump: (page: Int, sura: Int, ayah: Int) -> Unit,
    onClose: () -> Unit
  ) {
    val maxPages = quranInfo.numberOfPages
    var pageText by remember { mutableStateOf("") }
    var selectedSura by remember { mutableIntStateOf(1) }
    var suraFieldText by remember { mutableStateOf(suraOptions.firstOrNull()?.displayLabel.orEmpty()) }
    var isEditingSura by remember { mutableStateOf(false) }
    var ayahText by remember { mutableStateOf("1") }

    fun syncFromPage(rawPage: Int) {
      val clampedPage = rawPage.coerceIn(1, maxPages)
      val sura = quranInfo.getSuraOnPage(clampedPage).coerceIn(1, suraOptions.size)
      val ayah = quranInfo.getFirstAyahOnPage(clampedPage).coerceAtLeast(1)
      selectedSura = sura
      suraFieldText = suraOptions.getOrNull(sura - 1)?.displayLabel.orEmpty()
      isEditingSura = false
      ayahText = ayah.toString()
    }

    fun syncPageFromSuraAyah(sura: Int, ayah: Int) {
      val maxAyah = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(1)
      val clampedAyah = ayah.coerceIn(1, maxAyah)
      val page = quranInfo.getPageFromSuraAyah(sura, clampedAyah).coerceIn(1, maxPages)
      pageText = page.toString()
    }

    val targetPage = (pageText.trim().toIntOrNull() ?: quranInfo.getPageFromSuraAyah(selectedSura, ayahText.toIntOrNull() ?: 1))
      .coerceIn(1, maxPages)
    val maxAyah = quranInfo.getNumberOfAyahs(selectedSura).coerceAtLeast(1)
    val targetAyah = (ayahText.trim().toIntOrNull() ?: 1).coerceIn(1, maxAyah)
    val targetSuraName = suraOptions.getOrNull(selectedSura - 1)?.name.orEmpty()
    val targetJuz = quranInfo.getJuzFromPage(targetPage)

    val filteredSuras = remember(suraFieldText, isEditingSura, suraOptions) {
      if (!isEditingSura) {
        emptyList()
      } else {
        val currentDisplay = suraOptions.getOrNull(selectedSura - 1)?.displayLabel
        val trimmed = suraFieldText.trim()
        if (trimmed.isEmpty() || trimmed == currentDisplay) {
          suraOptions
        } else {
          val needle = SearchTextUtil.asSearchableString(trimmed, isRtl)
          suraOptions.filter {
            it.searchable.contains(needle, ignoreCase = true) ||
              it.number.toString() == trimmed
          }
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .padding(top = 10.dp, bottom = 18.dp)
      ) {
        Box(
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .width(36.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.menu_jump),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "$targetSuraName · ${stringResource(R.string.page_description, targetPage, targetJuz)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          IconButton(onClick = onClose) {
            Icon(
              imageVector = QuranIcons.Close,
              contentDescription = stringResource(R.string.hafiz_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Page input
        OutlinedTextField(
          value = pageText,
          onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(4)
            pageText = digits
            digits.toIntOrNull()?.let { syncFromPage(it) }
          },
          label = { Text(stringResource(R.string.jump_page_hint, maxPages)) },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Go
          ),
          keyboardActions = KeyboardActions(
            onGo = { onJump(targetPage, selectedSura, targetAyah) }
          ),
          modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Juz 1–30 strip
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(horizontal = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          items((1..30).toList()) { juz ->
            val juzPage = quranInfo.getStartingPageForJuz(juz)
            val isSelected = targetJuz == juz && pageText.isNotEmpty()
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surface
              },
              border = BorderStroke(
                1.dp,
                if (isSelected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.outlineVariant
                }
              ),
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  pageText = juzPage.toString()
                  syncFromPage(juzPage)
                }
            ) {
              Text(
                text = stringResource(R.string.jump_juz_chip, juz),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Aligned Surah & Ayah row
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = suraFieldText,
            onValueChange = { input ->
              suraFieldText = input
              isEditingSura = true
            },
            label = { Text(stringResource(R.string.jump_sura_label)) },
            trailingIcon = if (isEditingSura && suraFieldText.isNotEmpty()) {
              {
                IconButton(onClick = { suraFieldText = "" }) {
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
            modifier = Modifier
              .weight(1.6f)
              .onFocusChanged { focus ->
                if (focus.isFocused) {
                  isEditingSura = true
                  suraFieldText = ""
                } else if (suraFieldText.isBlank()) {
                  suraFieldText = suraOptions.getOrNull(selectedSura - 1)?.displayLabel.orEmpty()
                }
              }
          )

          OutlinedTextField(
            value = ayahText,
            onValueChange = { input ->
              val digits = input.filter { it.isDigit() }.take(3)
              ayahText = digits
              isEditingSura = false
              digits.toIntOrNull()?.let { syncPageFromSuraAyah(selectedSura, it) }
            },
            label = { Text(stringResource(R.string.jump_ayah_hint, maxAyah)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Number,
              imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(
              onGo = { onJump(targetPage, selectedSura, targetAyah) }
            ),
            modifier = Modifier.weight(1f)
          )
        }

        // Inline filtered Surah list (only shown while picking/filtering a Surah)
        AnimatedVisibility(visible = isEditingSura && filteredSuras.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp)
          ) {
            LazyColumn(
              contentPadding = PaddingValues(4.dp),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
            ) {
              items(filteredSuras, key = { it.number }) { option ->
                val isSelected = option.number == selectedSura
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                      if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                      } else {
                        androidx.compose.ui.graphics.Color.Transparent
                      }
                    )
                    .clickable {
                      selectedSura = option.number
                      suraFieldText = option.displayLabel
                      isEditingSura = false
                      val curAyah = (ayahText.toIntOrNull() ?: 1).coerceIn(1, option.ayahCount)
                      ayahText = curAyah.toString()
                      syncPageFromSuraAyah(option.number, curAyah)
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                  Text(
                    text = option.displayLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  Text(
                    text = QuranUtils.getLocalizedNumber(option.startPage),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
          onClick = { onJump(targetPage, selectedSura, targetAyah) },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
        ) {
          Text(
            text = stringResource(
              R.string.jump_go_to_page_cta,
              QuranUtils.getLocalizedNumber(targetPage)
            ),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
  }

  companion object {
    const val TAG = "JumpFragment"
  }
}
