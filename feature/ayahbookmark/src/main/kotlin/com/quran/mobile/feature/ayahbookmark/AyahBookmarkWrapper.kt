package com.quran.mobile.feature.ayahbookmark

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ComposeView
import app.cash.molecule.RecompositionMode
import app.cash.molecule.launchMolecule
import com.quran.data.core.ReadingBookmarkUpdater
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.mobile.feature.ayahbookmark.di.AyahBookmarkWrapperInjector
import com.quran.mobile.feature.ayahbookmark.presenter.AyahBookmarkPresenter
import com.quran.mobile.feature.ayahbookmark.readingbookmark.ReadingBookmarkAction
import com.quran.mobile.feature.ayahbookmark.state.AyahBookmarkEvent
import com.quran.mobile.feature.ayahbookmark.state.AyahBookmarkState
import com.quran.mobile.feature.ayahbookmark.state.AyahCollectionChoice
import com.quran.mobile.feature.ayahbookmark.ui.AyahBookmark
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
class AyahBookmarkWrapper(
  context: Context,
  private val currentAyah: SuraAyah,
  private val collectionChoicesFlow: Flow<List<AyahCollectionChoice>>,
  private val onDismissed: (isBookmarked: Boolean) -> Unit,
  private val onAddToCollection: (id: Long, name: String) -> Unit,
  private val onCreateCollection: (name: String) -> Unit,
  private val isNightMode: Boolean = false
) : FrameLayout(context) {

  @Inject
  lateinit var ayahBookmarkPresenterFactory: AyahBookmarkPresenter.Factory

  @Inject
  lateinit var readingBookmarkUpdater: ReadingBookmarkUpdater

  private var hasDismissed = false
  private var pendingReadingBookmarkAction: ReadingBookmarkAction? = null
  private var pendingCollectionAction: PendingCollectionAction? = null

  private sealed interface PendingCollectionAction {
    data class Add(val id: Long, val name: String) : PendingCollectionAction
    data class Create(val name: String) : PendingCollectionAction
  }

  private val actionSink: (ReadingBookmarkAction) -> Unit = { pendingReadingBookmarkAction = it }

  init {
    (context as? AyahBookmarkWrapperInjector)?.injectAyahBookmarkWrapper(this)

    val composeView = ComposeView(context).apply {
      setContent {
        QuranTheme(useDarkTheme = isSystemInDarkTheme() || isNightMode) {
          AyahBookmarkBottomSheet()
        }
      }
    }
    addView(composeView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
  }

  private fun notifyDismissedOnce(state: AyahBookmarkState) {
    if (hasDismissed) return
    hasDismissed = true
    val collectionAction = pendingCollectionAction
    pendingCollectionAction = null
    onDismissed(state.isSaved)
    when (collectionAction) {
      is PendingCollectionAction.Add -> onAddToCollection(collectionAction.id, collectionAction.name)
      is PendingCollectionAction.Create -> onCreateCollection(collectionAction.name)
      null -> Unit
    }

    when (val action = pendingReadingBookmarkAction) {
      is ReadingBookmarkAction.Place ->
        readingBookmarkUpdater.placeReadingBookmark(action.slot, action.target)

      is ReadingBookmarkAction.Clear -> readingBookmarkUpdater.clearReadingBookmark(action.slot)
      null -> Unit
    }
    pendingReadingBookmarkAction = null
  }

  @Composable
  private fun AyahBookmarkBottomSheet() {
    val presenter = remember(currentAyah) {
      ayahBookmarkPresenterFactory.create(currentAyah, actionSink)
    }
    val scope = rememberCoroutineScope()
    val stateFlow = remember {
      scope.launchMolecule(mode = RecompositionMode.ContextClock) {
        presenter.present()
      }
    }
    val state by stateFlow.collectAsState()
    val collectionChoices by collectionChoicesFlow.collectAsState(initial = emptyList())
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(state.isDismissed) {
      if (state.isDismissed) {
        try {
          sheetState.hide()
        } finally {
          notifyDismissedOnce(state)
        }
      }
    }

    ModalBottomSheet(
      onDismissRequest = {
        if (!state.isDismissed) {
          state.eventSink(AyahBookmarkEvent.Done)
        }
        notifyDismissedOnce(state)
      },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      AyahBookmark(
        state = state,
        collections = collectionChoices,
        onCollectionSelected = { collection ->
          pendingCollectionAction =
            PendingCollectionAction.Add(collection.id, collection.name)
          scope.launch {
            try {
              sheetState.hide()
            } finally {
              notifyDismissedOnce(state)
            }
          }
        },
        onCreateCollection = { name ->
          pendingCollectionAction = PendingCollectionAction.Create(name)
          scope.launch {
            try {
              sheetState.hide()
            } finally {
              notifyDismissedOnce(state)
            }
          }
        }
      )
    }
  }
}
