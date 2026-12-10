package com.quran.labs.androidquran.ui.notes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ayahsearch.LafziSearchRepository
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.ui.PagerActivity
import com.quran.labs.androidquran.ui.collection.collectionRangeLabel
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.AyahNoteDao
import com.quran.mobile.collection.model.AyahNote
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

/**
 * Searchable Tadabbur Journal showing all personal Ayah Notes across the Quran.
 */
@OptIn(ExperimentalMaterial3Api::class)
class AyahNotesActivity : AppCompatActivity() {

  @Inject lateinit var ayahNoteDao: AyahNoteDao
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker
  @Inject lateinit var lafziSearchRepository: LafziSearchRepository

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    (application as QuranApplication).applicationComponent.inject(this)

    setContentView(
      ComposeView(this).apply {
        setContent {
          val useDark = isSystemInDarkTheme() || quranSettings.isNightMode
          QuranTheme(useDarkTheme = useDark) {
            AyahNotesScreen()
          }
        }
      }
    )
  }

  @Composable
  private fun AyahNotesScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allNotes by remember { ayahNoteDao.notesFlow() }.collectAsState(initial = emptyList())

    val prefs = remember(ctx) { ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember {
      mutableStateOf(AyahNoteSort.fromKey(prefs.getString(KEY_NOTES_SORT, null)))
    }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<AyahNote?>(null) }

    // Preload Arabic verse snippets for all visible notes from the bundled offline DB
    var arabicByNoteId by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    LaunchedEffect(allNotes) {
      if (allNotes.isEmpty()) {
        arabicByNoteId = emptyMap()
        return@LaunchedEffect
      }
      val idsToNoteMap = LinkedHashMap<Int, MutableList<Long>>()
      for (note in allNotes) {
        val ayahId = quranInfo.getAyahId(note.startSura, note.startAyah)
        idsToNoteMap.getOrPut(ayahId) { mutableListOf() }.add(note.id)
      }
      val loaded = runCatching {
        lafziSearchRepository.ayahs(idsToNoteMap.keys.toList())
      }.getOrNull().orEmpty()
      val textById = loaded.associate { it.ayahId to it.text }
      val result = HashMap<Long, String>(allNotes.size * 2)
      for (note in allNotes) {
        val ayahId = quranInfo.getAyahId(note.startSura, note.startAyah)
        textById[ayahId]?.let { result[note.id] = it }
      }
      arabicByNoteId = result
    }

    val filteredNotes = remember(allNotes, searchQuery, sortOption) {
      val q = searchQuery.trim().lowercase()
      val matching = if (q.isEmpty()) {
        allNotes
      } else {
        allNotes.filter { note ->
          val suraName = quranDisplayData.getSuraName(ctx, note.startSura, false).lowercase()
          val ref = "${note.startSura}:${note.startAyah}"
          note.title.lowercase().contains(q) ||
            note.body.lowercase().contains(q) ||
            suraName.contains(q) ||
            ref.contains(q)
        }
      }
      when (sortOption) {
        AyahNoteSort.RECENT ->
          matching.sortedWith(compareByDescending<AyahNote> { it.updatedAt }.thenByDescending { it.id })
        AyahNoteSort.OLDEST ->
          matching.sortedWith(compareBy<AyahNote> { it.createdAt }.thenBy { it.id })
        AyahNoteSort.QURAN_ASC ->
          matching.sortedWith(compareBy<AyahNote> { it.startSura }.thenBy { it.startAyah }.thenByDescending { it.updatedAt })
        AyahNoteSort.QURAN_DESC ->
          matching.sortedWith(compareByDescending<AyahNote> { it.startSura }.thenByDescending { it.startAyah }.thenByDescending { it.updatedAt })
        AyahNoteSort.TITLE_ASC ->
          matching.sortedWith(
            compareBy<AyahNote> { it.title.isBlank() }
              .thenBy { it.title.lowercase() }
              .thenBy { it.startSura }
              .thenBy { it.startAyah }
          )
      }
    }

    val quranFont = remember(ctx) { FontFamily(TypefaceManager.getMeQuranTypeface(ctx)) }
    val deletedMsg = stringResource(R.string.ayah_note_deleted)
    val undoLabel = stringResource(R.string.undo)

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(
                text = stringResource(R.string.ayah_notes_title),
                fontWeight = FontWeight.SemiBold
              )
              if (allNotes.isNotEmpty()) {
                Text(
                  text = pluralStringResource(R.plurals.ayah_notes_count, allNotes.size, allNotes.size),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          },
          navigationIcon = {
            IconButton(onClick = { finish() }) {
              Icon(
                imageVector = QuranIcons.ArrowBack,
                contentDescription = stringResource(R.string.ayah_note_back)
              )
            }
          },
          actions = {
            if (allNotes.size > 1) {
              Box {
                TextButton(onClick = { sortMenuExpanded = true }) {
                  Text(text = stringResource(sortOption.shortLabelRes))
                  Spacer(modifier = Modifier.width(2.dp))
                  Icon(
                    imageVector = QuranIcons.ExpandMore,
                    contentDescription = stringResource(R.string.menu_sort),
                    modifier = Modifier.size(18.dp)
                  )
                }
                DropdownMenu(
                  expanded = sortMenuExpanded,
                  onDismissRequest = { sortMenuExpanded = false }
                ) {
                  AyahNoteSort.entries.forEach { option ->
                    DropdownMenuItem(
                      text = {
                        Text(
                          text = stringResource(option.labelRes),
                          fontWeight = if (option == sortOption) FontWeight.SemiBold else FontWeight.Normal,
                          color = if (option == sortOption) {
                            MaterialTheme.colorScheme.primary
                          } else {
                            MaterialTheme.colorScheme.onSurface
                          }
                        )
                      },
                      trailingIcon = if (option == sortOption) {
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
                        sortOption = option
                        sortMenuExpanded = false
                        prefs.edit().putString(KEY_NOTES_SORT, option.key).apply()
                      }
                    )
                  }
                }
              }
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          )
        )
      },
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (allNotes.isNotEmpty()) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.ayah_notes_search_hint)) },
            leadingIcon = {
              Icon(
                imageVector = QuranIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
              )
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(
                    imageVector = QuranIcons.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp)
          )
        }

        if (filteredNotes.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(32.dp),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(64.dp)
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = QuranIcons.Notes,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                  )
                }
              }
              Spacer(modifier = Modifier.height(16.dp))
              Text(
                text = stringResource(
                  if (allNotes.isEmpty()) R.string.ayah_notes_empty_title else R.string.ayah_notes_no_matches
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = stringResource(
                  if (allNotes.isEmpty()) R.string.ayah_notes_empty_subtitle else R.string.ayah_notes_no_matches_subtitle
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
              )
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            items(filteredNotes, key = { it.id }) { note ->
              AyahNoteCard(
                note = note,
                arabicSnippet = arabicByNoteId[note.id],
                quranFont = quranFont,
                onOpenInMushaf = { openNoteInMushaf(note) },
                onEdit = { editingNote = note },
                onShare = { shareNote(note, arabicByNoteId[note.id]) },
                onDelete = {
                  scope.launch {
                    ayahNoteDao.deleteNote(note.id)
                    val res = snackbarHostState.showSnackbar(
                      message = deletedMsg,
                      actionLabel = undoLabel,
                      duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                      ayahNoteDao.addNote(
                        start = note.start,
                        end = note.end,
                        title = note.title,
                        body = note.body,
                        nowMillis = note.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                      )
                    }
                  }
                }
              )
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
          }
        }
      }
    }

    val activeEdit = editingNote
    if (activeEdit != null) {
      EditNoteBottomSheet(
        note = activeEdit,
        onDismiss = { editingNote = null },
        onSave = { newTitle, newBody ->
          scope.launch {
            ayahNoteDao.updateNote(activeEdit.id, newTitle, newBody)
            editingNote = null
          }
        }
      )
    }
  }

  @Composable
  private fun AyahNoteCard(
    note: AyahNote,
    arabicSnippet: String?,
    quranFont: FontFamily,
    onOpenInMushaf: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
  ) {
    val ctx = LocalContext.current
    val rangeLabel = remember(note.startSura, note.startAyah, note.endSura, note.endAyah) {
      collectionRangeLabel(
        context = ctx,
        quranDisplayData = quranDisplayData,
        startSura = note.startSura,
        startAyah = note.startAyah,
        endSura = note.endSura,
        endAyah = note.endAyah
      )
    }
    val dateLabel = remember(note.updatedAt) {
      if (note.updatedAt > 0L) {
        DateUtils.getRelativeTimeSpanString(
          note.updatedAt,
          System.currentTimeMillis(),
          DateUtils.MINUTE_IN_MILLIS,
          DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
      } else {
        ""
      }
    }

    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpenInMushaf)
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
          ) {
            Text(
              text = rangeLabel,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
          Spacer(modifier = Modifier.weight(1f))
          if (dateLabel.isNotEmpty()) {
            Text(
              text = dateLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (!arabicSnippet.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
              text = arabicSnippet,
              fontFamily = quranFont,
              fontSize = 18.sp,
              lineHeight = 30.sp,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.fillMaxWidth()
            )
          }
        }

        if (note.title.isNotBlank()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = note.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = note.body,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          lineHeight = 21.sp
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onOpenInMushaf) {
            Icon(
              imageVector = QuranIcons.MenuBook,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.ayah_note_open_mushaf))
          }
          TextButton(onClick = onEdit) {
            Text(stringResource(R.string.ayah_note_edit))
          }
          IconButton(onClick = onShare) {
            Icon(
              imageVector = QuranIcons.Share,
              contentDescription = stringResource(R.string.ayah_note_share),
              modifier = Modifier.size(18.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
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

  @Composable
  private fun EditNoteBottomSheet(
    note: AyahNote,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
  ) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(note.id) { mutableStateOf(note.title) }
    var body by remember(note.id) { mutableStateOf(note.body) }
    val ctx = LocalContext.current
    val rangeLabel = remember(note) {
      collectionRangeLabel(
        context = ctx,
        quranDisplayData = quranDisplayData,
        startSura = note.startSura,
        startAyah = note.startAyah,
        endSura = note.endSura,
        endAyah = note.endAyah
      )
    }

    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .imePadding()
          .padding(horizontal = 20.dp)
          .padding(bottom = 20.dp)
      ) {
        Text(
          text = stringResource(R.string.ayah_note_edit_header),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = rangeLabel,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(stringResource(R.string.ayah_note_title_hint)) },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text(stringResource(R.string.ayah_note_body_hint)) },
          minLines = 4,
          maxLines = 8,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
        ) {
          OutlinedButton(onClick = onDismiss) {
            Text(stringResource(android.R.string.cancel))
          }
          Button(
            enabled = body.isNotBlank(),
            onClick = { onSave(title.trim(), body.trim()) }
          ) {
            Text(stringResource(R.string.ayah_note_save))
          }
        }
      }
    }
  }

  private fun openNoteInMushaf(note: AyahNote) {
    val page = quranInfo.getPageFromSuraAyah(note.startSura, note.startAyah)
    val targetClass = if (readerReadinessTracker.isReady(quranSettings.pageType)) {
      PagerActivity::class.java
    } else {
      QuranDataActivity::class.java
    }
    val intent = Intent(this, targetClass).apply {
      putExtra("page", page)
      putExtra(PagerActivity.EXTRA_HIGHLIGHT_SURA, note.startSura)
      putExtra(PagerActivity.EXTRA_HIGHLIGHT_AYAH, note.startAyah)
      if (!note.isSingleAyah) {
        putExtra(PagerActivity.EXTRA_HIGHLIGHT_END_SURA, note.endSura)
        putExtra(PagerActivity.EXTRA_HIGHLIGHT_END_AYAH, note.endAyah)
      }
    }
    startActivity(intent)
  }

  private fun shareNote(note: AyahNote, arabicSnippet: String?) {
    val rangeLabel = collectionRangeLabel(
      context = this,
      quranDisplayData = quranDisplayData,
      startSura = note.startSura,
      startAyah = note.startAyah,
      endSura = note.endSura,
      endAyah = note.endAyah
    )
    val text = buildString {
      append(rangeLabel)
      if (!arabicSnippet.isNullOrBlank()) {
        append("\n\n")
        append(arabicSnippet)
      }
      if (note.title.isNotBlank()) {
        append("\n\n")
        append(note.title)
      }
      append("\n")
      append(note.body)
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(sendIntent, getString(R.string.ayah_note_share)))
  }

  private enum class AyahNoteSort(
    val key: String,
    val labelRes: Int,
    val shortLabelRes: Int
  ) {
    RECENT("recent", R.string.ayah_notes_sort_recent_full, R.string.ayah_notes_sort_recent),
    OLDEST("oldest", R.string.ayah_notes_sort_oldest_full, R.string.ayah_notes_sort_oldest),
    QURAN_ASC("quran_asc", R.string.ayah_notes_sort_quran_asc_full, R.string.ayah_notes_sort_quran),
    QURAN_DESC("quran_desc", R.string.ayah_notes_sort_quran_desc_full, R.string.ayah_notes_sort_quran_desc),
    TITLE_ASC("title_asc", R.string.ayah_notes_sort_title_full, R.string.ayah_notes_sort_title);

    companion object {
      fun fromKey(key: String?): AyahNoteSort =
        entries.firstOrNull { it.key == key } ?: RECENT
    }
  }

  companion object {
    private const val PREFS_NAME = "muroja_ayah_notes"
    private const val KEY_NOTES_SORT = "sort_order"

    fun intent(context: Context): Intent = Intent(context, AyahNotesActivity::class.java)
  }
}
