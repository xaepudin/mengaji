package com.quran.labs.androidquran.ui.notes

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ayahsearch.LafziSearchRepository
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.ui.collection.collectionRangeLabel
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.mobile.collection.AyahNoteDao
import com.quran.mobile.collection.model.AyahNote
import kotlinx.coroutines.launch

/**
 * Material 3 in-reader bottom sheet to add, view, edit, or delete Tadabbur notes attached to the
 * selected ayah or ayah range.
 */
@OptIn(ExperimentalMaterial3Api::class)
class AyahNoteSheetWrapper private constructor(
  context: Context,
  private val useDarkTheme: Boolean,
  private val start: SuraAyah,
  private val end: SuraAyah,
  private val initialTitle: String,
  private val ayahNoteDao: AyahNoteDao,
  private val quranInfo: QuranInfo,
  private val quranDisplayData: QuranDisplayData,
  private val lafziSearchRepository: LafziSearchRepository,
  private val onOpenAllNotes: () -> Unit,
  private val onSavedToast: () -> Unit,
  private val onDismissed: () -> Unit
) : FrameLayout(context) {

  private var hasDismissed = false

  init {
    val composeView = ComposeView(context).apply {
      setContent {
        AyahNoteModalSheet()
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
  private fun AyahNoteModalSheet() {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val existingNotes by remember(start) {
      ayahNoteDao.notesForAyahFlow(start.sura, start.ayah)
    }.collectAsState(initial = emptyList())

    var arabicPreview by remember(start, end) { mutableStateOf<String?>(null) }
    LaunchedEffect(start, end) {
      val orderedStart = minOf(start, end)
      val orderedEnd = maxOf(start, end)
      val ids = ArrayList<Int>()
      var curSura = orderedStart.sura
      var curAyah = orderedStart.ayah
      while ((curSura < orderedEnd.sura || (curSura == orderedEnd.sura && curAyah <= orderedEnd.ayah)) && ids.size < 3) {
        ids.add(quranInfo.getAyahId(curSura, curAyah))
        val maxAyah = quranInfo.getNumberOfAyahs(curSura)
        if (curAyah < maxAyah) {
          curAyah++
        } else {
          curSura++
          curAyah = 1
        }
      }
      val loaded = runCatching { lafziSearchRepository.ayahs(ids) }.getOrNull().orEmpty()
      if (loaded.isNotEmpty()) {
        arabicPreview = loaded.joinToString(" ۝ ") { it.text }
      }
    }

    var editingNoteId by remember { mutableStateOf<Long?>(null) }
    var titleText by remember { mutableStateOf(initialTitle) }
    var bodyText by remember { mutableStateOf("") }

    val rangeLabel = remember(start, end) {
      collectionRangeLabel(
        context = ctx,
        quranDisplayData = quranDisplayData,
        startSura = minOf(start, end).sura,
        startAyah = minOf(start, end).ayah,
        endSura = maxOf(start, end).sura,
        endAyah = maxOf(start, end).ayah
      )
    }
    val quranFont = remember(ctx) { FontFamily(TypefaceManager.getMeQuranTypeface(ctx)) }

    QuranTheme(useDarkTheme = useDarkTheme) {
      ModalBottomSheet(
        onDismissRequest = ::dispatchDismissOnce,
        sheetState = sheetState
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
        ) {
          // Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.ayah_note_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = rangeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
              )
            }
            TextButton(
              onClick = {
                scope.launch {
                  sheetState.hide()
                  dispatchDismissOnce()
                  onOpenAllNotes()
                }
              }
            ) {
              Text(stringResource(R.string.ayah_note_view_all))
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

          // Subtle Arabic verse preview
          val preview = arabicPreview
          if (!preview.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth()
            ) {
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                  text = preview,
                  fontFamily = quranFont,
                  fontSize = 19.sp,
                  lineHeight = 32.sp,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                )
              }
            }
          }

          // Existing notes for this ayah
          if (existingNotes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = stringResource(R.string.ayah_note_existing_header),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              existingNotes.forEach { note ->
                ExistingNoteMiniCard(
                  note = note,
                  isEditing = editingNoteId == note.id,
                  onEdit = {
                    editingNoteId = note.id
                    titleText = note.title
                    bodyText = note.body
                  },
                  onDelete = {
                    scope.launch {
                      if (editingNoteId == note.id) {
                        editingNoteId = null
                        titleText = ""
                        bodyText = ""
                      }
                      ayahNoteDao.deleteNote(note.id)
                    }
                  }
                )
              }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = stringResource(
              if (editingNoteId != null) R.string.ayah_note_edit_header else R.string.ayah_note_new_header
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(8.dp))

          OutlinedTextField(
            value = titleText,
            onValueChange = { titleText = it },
            label = { Text(stringResource(R.string.ayah_note_title_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = bodyText,
            onValueChange = { bodyText = it },
            label = { Text(stringResource(R.string.ayah_note_body_hint)) },
            minLines = 3,
            maxLines = 7,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          )

          Spacer(modifier = Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
          ) {
            if (editingNoteId != null) {
              OutlinedButton(
                onClick = {
                  editingNoteId = null
                  titleText = ""
                  bodyText = ""
                }
              ) {
                Text(stringResource(android.R.string.cancel))
              }
            }
            Button(
              enabled = bodyText.isNotBlank(),
              onClick = {
                val idToUpdate = editingNoteId
                val cleanTitle = titleText.trim()
                val cleanBody = bodyText.trim()
                scope.launch {
                  if (idToUpdate != null) {
                    ayahNoteDao.updateNote(idToUpdate, cleanTitle, cleanBody)
                  } else {
                    ayahNoteDao.addNote(start, end, cleanTitle, cleanBody)
                  }
                  onSavedToast()
                  sheetState.hide()
                  dispatchDismissOnce()
                }
              }
            ) {
              Text(stringResource(R.string.ayah_note_save))
            }
          }
        }
      }
    }
  }

  @Composable
  private fun ExistingNoteMiniCard(
    note: AyahNote,
    isEditing: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = if (isEditing) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
      } else {
        MaterialTheme.colorScheme.surface
      },
      border = BorderStroke(
        width = 1.dp,
        color = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
      ),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(12.dp)) {
        if (note.title.isNotBlank()) {
          Text(
            text = note.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(modifier = Modifier.height(3.dp))
        }
        Text(
          text = note.body,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onEdit) {
            Text(stringResource(R.string.ayah_note_edit))
          }
          Spacer(modifier = Modifier.width(4.dp))
          TextButton(onClick = onDelete) {
            Text(
              text = stringResource(R.string.ayah_note_delete),
              color = MaterialTheme.colorScheme.error
            )
          }
        }
      }
    }
  }

  companion object {
    fun show(
      context: Context,
      hostContainer: ViewGroup,
      useDarkTheme: Boolean,
      start: SuraAyah,
      end: SuraAyah,
      initialTitle: String = "",
      ayahNoteDao: AyahNoteDao,
      quranInfo: QuranInfo,
      quranDisplayData: QuranDisplayData,
      lafziSearchRepository: LafziSearchRepository,
      onOpenAllNotes: () -> Unit,
      onSavedToast: () -> Unit,
      onDismissed: () -> Unit
    ) {
      val wrapper = AyahNoteSheetWrapper(
        context = context,
        useDarkTheme = useDarkTheme,
        start = start,
        end = end,
        initialTitle = initialTitle,
        ayahNoteDao = ayahNoteDao,
        quranInfo = quranInfo,
        quranDisplayData = quranDisplayData,
        lafziSearchRepository = lafziSearchRepository,
        onOpenAllNotes = onOpenAllNotes,
        onSavedToast = onSavedToast,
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
