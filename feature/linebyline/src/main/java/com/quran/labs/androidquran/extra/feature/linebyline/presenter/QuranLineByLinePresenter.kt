package com.quran.labs.androidquran.extra.feature.linebyline.presenter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import com.quran.analytics.CrashReporter
import com.quran.data.core.QuranFileManager
import com.quran.data.core.QuranInfo
import com.quran.data.core.QuranPageInfo
import com.quran.data.dao.BookmarksDao
import com.quran.data.dao.HighlightsDao
import com.quran.data.dao.ReadingBookmarksDao
import com.quran.data.dao.Settings
import com.quran.data.model.SuraAyah
import com.quran.data.model.bookmark.AyahReadingBookmark
import com.quran.data.model.highlight.Highlight
import com.quran.data.model.selection.AyahSelection
import com.quran.data.model.selection.SelectionIndicator
import com.quran.data.model.selection.SelectionRectangle
import com.quran.data.model.selection.endSuraAyah
import com.quran.data.model.selection.selectionIndicator
import com.quran.data.model.selection.startSuraAyah
import com.quran.data.model.selection.withSelectionIndicator
import com.quran.data.model.selection.withYScroll
import com.quran.data.source.PageProvider
import com.quran.labs.androidquran.common.audio.model.playback.currentPlaybackAyah
import com.quran.labs.androidquran.common.audio.model.playback.currentPlaybackWord
import com.quran.labs.androidquran.common.audio.repository.AudioStatusRepository
import com.quran.labs.androidquran.extra.feature.linebyline.model.DisplayText
import com.quran.labs.androidquran.extra.feature.linebyline.model.EmptyPageInfo
import com.quran.labs.androidquran.extra.feature.linebyline.model.HighlightAyah
import com.quran.labs.androidquran.extra.feature.linebyline.model.HighlightType
import com.quran.labs.androidquran.extra.feature.linebyline.model.LineModel
import com.quran.labs.androidquran.extra.feature.linebyline.model.MissingLineByLineImagesException
import com.quran.labs.androidquran.extra.feature.linebyline.model.PageInfo
import com.quran.labs.androidquran.extra.feature.linebyline.model.ReadingBookmarkAyah
import com.quran.labs.androidquran.extra.feature.linebyline.model.SidelineDirection
import com.quran.labs.androidquran.extra.feature.linebyline.model.SidelineModel
import com.quran.labs.androidquran.extra.feature.linebyline.presenter.selection.SelectionHelper
import com.quran.labs.androidquran.extra.feature.linebyline.presenter.selection.mergeWith
import com.quran.mobile.linebyline.data.dao.AyahHighlight
import com.quran.mobile.linebyline.data.dao.AyahMarkerInfo
import com.quran.mobile.linebyline.data.dao.SuraHeader
import com.quran.mobile.linebyline.data.dao.WordHighlight
import com.quran.mobile.linebyline.data.dao.asAyahHighlight
import com.quran.mobile.linebyline.data.model.PageModel
import com.quran.mobile.mapper.imlaei.data.ImlaeiUthmaniMapper
import com.quran.mobile.mapper.imlaei.data.WordAlignment
import com.quran.reading.common.LineHifzCommand
import com.quran.reading.common.LineHifzConfig
import com.quran.reading.common.LineHifzProgress
import com.quran.reading.common.ReadingEventPresenter
import dev.zacsweers.metro.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

class QuranLineByLinePresenter @Inject constructor(
  private val quranFileManager: QuranFileManager,
  private val pageModel: PageModel,
  private val pageProvider: PageProvider,
  private val bookmarksDao: BookmarksDao,
  private val highlightsDao: HighlightsDao,
  private val readingBookmarksDao: ReadingBookmarksDao,
  private val readingEventPresenter: ReadingEventPresenter,
  private val audioStatusRepository: AudioStatusRepository,
  private val selectionHelper: SelectionHelper,
  private val quranPageInfo: QuranPageInfo,
  private val settings: Settings,
  private val lineByLineSettings: QuranLineByLineSettingsPresenter,
  private val crashReporter: CrashReporter,
  private val quranInfo: QuranInfo,
  private val imlaeiUthmaniMapper: ImlaeiUthmaniMapper,
  pages: IntArray
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val page = pages[0]

  private var lastXOffset: Float = 0f
  private var lastYOffset: Float = 0f
  private var selectionStartSuraAyah: SuraAyah? = null
  // Per-ayah revealed word count: absent = use firstWordsCount baseline, 0 = explicitly hidden,
  // Int.MAX_VALUE = fully revealed.
  private val revealedHifzWords = MutableStateFlow<Map<SuraAyah, Int>>(emptyMap())
  private val peekingHifzAyah = MutableStateFlow<SuraAyah?>(null)
  private var hafizContinuousJob: Job? = null

  val hifzConfigFlow: StateFlow<LineHifzConfig>
    get() = readingEventPresenter.hifzConfigFlow

  init {
    readingEventPresenter.hifzCommandFlow
      .onEach { (targetPage, command) ->
        if (targetPage != page) return@onEach
        stopHifzContinuousReveal()
        peekingHifzAyah.value = null
        val ordered = orderedPageAyahs()
        when (command) {
          LineHifzCommand.HIDE_ALL -> revealedHifzWords.value = emptyMap()
          LineHifzCommand.REVEAL_ALL -> revealedHifzWords.value = ordered.associateWith { Int.MAX_VALUE }
          LineHifzCommand.REVEAL_FIRST_WORD -> revealedHifzWords.value = emptyMap()
        }
      }
      .launchIn(scope)

    readingEventPresenter.hifzConfigFlow
      .map { listOf(it.enabled, it.perPage, it.firstWordsCount, it.scopeStart, it.scopeEnd) }
      .distinctUntilChanged()
      .onEach {
        stopHifzContinuousReveal()
        peekingHifzAyah.value = null
        revealedHifzWords.value = emptyMap()
      }
      .launchIn(scope)
  }

  private data class PageDetails(
    val lines: ImmutableList<LineModel>,
    val suraHeaders: ImmutableList<SuraHeader>,
    val ayahMarkers: ImmutableList<AyahMarkerInfo>,
    val ayahBounds: ImmutableList<AyahHighlight>,
    val wordBounds: ImmutableList<WordHighlight>,
    val imlaeiUthmaniMappings: List<WordAlignment>
  )

  private val pageDetailsFetcher: Deferred<PageDetails> by lazy {
    scope.async {
      withContext(Dispatchers.IO) {
        val range = quranInfo.getVerseRangeForPage(page)
        val startAyah = SuraAyah(range.startSura, range.startAyah)
        val endAyah = SuraAyah(range.endingSura, range.endingAyah)

        val suraHeaders = pageModel.suraHeaders(page)
        val ayahMarkers = pageModel.ayahMarkers(page)
        val ayahBounds = pageModel.ayahHighlight(page)
        val dbWordBounds = pageModel.wordHighlights(page)
        val imlaeiMappings = imlaeiUthmaniMapper.mapWords(startAyah, endAyah)
        val needInkProfiles = dbWordBounds.isEmpty()
        val (lines, lineInkProfiles) = linesForPageWithProfiles(page, needInkProfiles)

        val effectiveWordBounds = if (dbWordBounds.isNotEmpty()) {
          dbWordBounds
        } else {
          val firstContinued = page > 1 && quranInfo.getVerseRangeForPage(page - 1).let { prev ->
            prev.endingSura == startAyah.sura && prev.endingAyah == startAyah.ayah
          }
          val lastContinues = page < quranInfo.numberOfPages && quranInfo.getVerseRangeForPage(page + 1).let { next ->
            next.startSura == endAyah.sura && next.startAyah == endAyah.ayah
          }
          LineWordBoundsEstimator.estimate(
            page = page,
            ayahBounds = ayahBounds,
            ayahMarkers = ayahMarkers,
            wordAlignments = imlaeiMappings,
            lineInkProfiles = lineInkProfiles,
            firstAyahContinuedFromPrevPage = firstContinued,
            lastAyahContinuesToNextPage = lastContinues
          ).toImmutableList()
        }

        PageDetails(
          lines = lines,
          suraHeaders = suraHeaders,
          ayahMarkers = ayahMarkers,
          ayahBounds = ayahBounds,
          wordBounds = effectiveWordBounds,
          imlaeiUthmaniMappings = imlaeiMappings
        )
      }
    }
  }

  fun loadPage(): Flow<PageInfo> {
    return combine(
      pageSelection(),
      readingBookmarksForPage(),
      lineByLineSettings.displaySettingsFlow
    ) { highlights, readingBookmarks, displaySettings ->
      val displayText = DisplayText(
        quranPageInfo.suraName(page),
        quranPageInfo.juz(page),
        quranPageInfo.displayRub3(page),
        manzilText = quranPageInfo.manzilForPage(page),
        localizedPageText = quranPageInfo.localizedPage(page)
      )

      val showSidelines = displaySettings.showSidelines && pageProvider.getDataSource().haveSidelines
      val sidelines = if (showSidelines) {
        sidelinesForPage(page)
      } else {
        persistentListOf()
      }

      val scrollItem = highlights.firstOrNull { it.shouldScroll }
      val targetScrollPosition = if (scrollItem != null) {
        selectionHelper.yForLine(scrollItem.ayahHighlights.first().lineId)
      } else {
        -1
      }

      val pageDetails = pageDetailsFetcher.await()
      PageInfo(
        page,
        pageProvider.pageType(),
        displayText,
        displaySettings,
        pageDetails.lines,
        pageDetails.suraHeaders,
        pageDetails.ayahMarkers,
        highlights,
        readingBookmarks,
        sidelines,
        targetScrollPosition,
        showSidelines,
        quranPageInfo.skippedPagesCount()
      )
    }
  }

  fun emptyState(): PageInfo {
    return EmptyPageInfo.copy(displaySettings = lineByLineSettings.latestDisplaySettings())
  }

  suspend fun fallbackToImageType(): Boolean {
    val currentPageType = settings.pageType()
    val fallbackType = pageProvider.getFallbackPageType()
    return if (fallbackType != null && currentPageType != fallbackType) {
      settings.setPageType(fallbackType)
      crashReporter.log("Line-by-line fallback from $currentPageType to $fallbackType")
      true
    } else {
      false
    }
  }

  fun onClick() {
    readingEventPresenter.onClick()
    if (readingEventPresenter.ayahSelectionFlow.value !is AyahSelection.None) {
      readingEventPresenter.onAyahSelection(AyahSelection.None)
    }
  }

  suspend fun onTap(x: Float, y: Float) {
    val config = readingEventPresenter.hifzConfigFlow.value
    if (!config.enabled) {
      onClick()
      return
    }
    if (readingEventPresenter.ayahSelectionFlow.value !is AyahSelection.None) {
      readingEventPresenter.onAyahSelection(AyahSelection.None)
      return
    }
    stopHifzContinuousReveal()
    peekingHifzAyah.value = null
    val pageDetails = pageDetailsFetcher.await()
    val ordered = orderedPageAyahs(config)
    if (ordered.isEmpty()) {
      onClick()
      return
    }
    val wordsByAyah = pageDetails.wordBounds.groupBy { SuraAyah(it.sura, it.ayah) }
    val wordByWord = config.shortPressStyleKey == STYLE_WORD_BY_WORD
    val current = revealedHifzWords.value

    if (config.perPage) {
      val nextAyah = ordered.firstOrNull { ayah ->
        val words = wordsByAyah[ayah]
        val total = words?.size ?: 1
        effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) < total
      }
      if (nextAyah != null) {
        val words = wordsByAyah[nextAyah]
        val total = words?.size ?: 1
        val hasWordData = !words.isNullOrEmpty()
        val effective = effectiveRevealedWords(nextAyah, total, hasWordData, config, current)
        val nextCount = if (wordByWord && hasWordData) {
          (effective + 1).coerceAtMost(total)
        } else {
          Int.MAX_VALUE
        }
        revealedHifzWords.value = current + (nextAyah to nextCount)
      } else {
        onClick()
      }
    } else {
      val tapped = selectionHelper.ayahAt(x, y, pageDetails.ayahBounds)
      if (tapped != null && tapped in ordered) {
        val words = wordsByAyah[tapped]
        val total = words?.size ?: 1
        val hasWordData = !words.isNullOrEmpty()
        val effective = effectiveRevealedWords(tapped, total, hasWordData, config, current)
        val nextCount = when {
          effective >= total -> 0
          wordByWord && hasWordData -> (effective + 1).coerceAtMost(total)
          else -> Int.MAX_VALUE
        }
        revealedHifzWords.value = current + (tapped to nextCount)
      } else {
        onClick()
      }
    }
  }

  suspend fun onHifzSwipe(isDown: Boolean) {
    val config = readingEventPresenter.hifzConfigFlow.value
    if (!config.enabled || !config.perPage || !config.swipeEnabled) return
    stopHifzContinuousReveal()
    peekingHifzAyah.value = null
    val pageDetails = pageDetailsFetcher.await()
    val ordered = orderedPageAyahs(config)
    if (ordered.isEmpty()) return
    val wordsByAyah = pageDetails.wordBounds.groupBy { SuraAyah(it.sura, it.ayah) }
    val current = revealedHifzWords.value

    if (isDown) {
      val nextAyah = ordered.firstOrNull { ayah ->
        val words = wordsByAyah[ayah]
        val total = words?.size ?: 1
        effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) < total
      } ?: return
      revealedHifzWords.value = current + (nextAyah to Int.MAX_VALUE)
    } else {
      val lastRevealed = ordered.lastOrNull { ayah ->
        val words = wordsByAyah[ayah]
        val total = words?.size ?: 1
        effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) > 0
      } ?: return
      revealedHifzWords.value = current + (lastRevealed to 0)
    }
  }

  private suspend fun handleHifzLongPress(x: Float, y: Float, config: LineHifzConfig) {
    stopHifzContinuousReveal()
    peekingHifzAyah.value = null
    val pageDetails = pageDetailsFetcher.await()
    val ordered = orderedPageAyahs(config)
    if (ordered.isEmpty()) return
    val wordsByAyah = pageDetails.wordBounds.groupBy { SuraAyah(it.sura, it.ayah) }
    val tapped = selectionHelper.ayahAt(x, y, pageDetails.ayahBounds)?.takeIf { it in ordered }
    val style = config.longPressStyleKey

    when {
      style == STYLE_PEEK -> {
        val current = revealedHifzWords.value
        val peekTarget = if (config.perPage) {
          // Per-page mode always peeks the first hidden (next unrevealed) ayah
          ordered.firstOrNull { ayah ->
            val words = wordsByAyah[ayah]
            val total = words?.size ?: 1
            effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) < total
          }
        } else {
          // Per-ayah mode peeks the chosen (pressed) ayah
          tapped?.takeIf { ayah ->
            val words = wordsByAyah[ayah]
            val total = words?.size ?: 1
            effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) < total
          }
        }
        peekingHifzAyah.value = peekTarget
      }
      style == STYLE_CONTINUOUS -> {
        startHifzContinuousReveal(ordered, wordsByAyah, tapped, config)
      }
      config.perPage -> {
        val current = revealedHifzWords.value.toMutableMap()
        if (tapped != null) {
          val idx = ordered.indexOf(tapped)
          for (i in 0..idx) {
            current[ordered[i]] = Int.MAX_VALUE
          }
          revealedHifzWords.value = current
        } else {
          val nextAyah = ordered.firstOrNull { ayah ->
            val words = wordsByAyah[ayah]
            val total = words?.size ?: 1
            effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), config, current) < total
          }
          if (nextAyah != null) {
            current[nextAyah] = Int.MAX_VALUE
            revealedHifzWords.value = current
          }
        }
      }
      tapped != null -> {
        val current = revealedHifzWords.value
        val words = wordsByAyah[tapped]
        val total = words?.size ?: 1
        val hasWordData = !words.isNullOrEmpty()
        val effective = effectiveRevealedWords(tapped, total, hasWordData, config, current)
        val nextCount = when {
          style == STYLE_WORD_BY_WORD && hasWordData ->
            if (effective < total) (effective + 1).coerceAtMost(total) else 0
          effective >= total -> 0
          else -> Int.MAX_VALUE
        }
        revealedHifzWords.value = current + (tapped to nextCount)
      }
    }
  }

  private fun startHifzContinuousReveal(
    ordered: List<SuraAyah>,
    wordsByAyah: Map<SuraAyah, List<WordHighlight>>,
    targetAyah: SuraAyah?,
    config: LineHifzConfig
  ) {
    stopHifzContinuousReveal()
    if (!config.perPage && targetAyah == null) return

    val endIndex = if (config.perPage && targetAyah != null) {
      ordered.indexOf(targetAyah).takeIf { it >= 0 } ?: (ordered.size - 1)
    } else {
      ordered.size - 1
    }

    hafizContinuousJob = scope.launch {
      while (isActive) {
        val currentConfig = readingEventPresenter.hifzConfigFlow.value
        if (!currentConfig.enabled || currentConfig.perPage != config.perPage) break

        val current = revealedHifzWords.value
        val ayahToAdvance = if (config.perPage) {
          (0..endIndex).map { ordered[it] }.firstOrNull { ayah ->
            val words = wordsByAyah[ayah]
            val total = words?.size ?: 1
            effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), currentConfig, current) < total
          }
        } else {
          targetAyah?.takeIf { ayah ->
            val words = wordsByAyah[ayah]
            val total = words?.size ?: 1
            effectiveRevealedWords(ayah, total, !words.isNullOrEmpty(), currentConfig, current) < total
          }
        } ?: break

        val words = wordsByAyah[ayahToAdvance]
        val total = words?.size ?: 1
        val hasWordData = !words.isNullOrEmpty()
        val effective = effectiveRevealedWords(ayahToAdvance, total, hasWordData, currentConfig, current)
        val nextCount = if (hasWordData) (effective + 1).coerceAtMost(total) else Int.MAX_VALUE
        revealedHifzWords.value = current + (ayahToAdvance to nextCount)
        delay(HAFIZ_CONTINUOUS_DELAY_MS)
      }
      hafizContinuousJob = null
    }
  }

  private fun stopHifzContinuousReveal() {
    hafizContinuousJob?.cancel()
    hafizContinuousJob = null
  }

  private fun effectiveRevealedWords(
    ayah: SuraAyah,
    totalWords: Int,
    hasWordData: Boolean,
    config: LineHifzConfig,
    revealed: Map<SuraAyah, Int>
  ): Int {
    val explicit = revealed[ayah]
    if (explicit != null) {
      return explicit.coerceIn(0, totalWords)
    }
    return if (hasWordData) config.firstWordsCount.coerceIn(0, totalWords) else 0
  }

  private suspend fun orderedPageAyahs(
    config: LineHifzConfig = readingEventPresenter.hifzConfigFlow.value
  ): List<SuraAyah> {
    val all = pageDetailsFetcher.await().ayahBounds
      .map { SuraAyah(it.sura, it.ayah) }
      .distinct()
    val start = config.scopeStart
    val end = config.scopeEnd
    if (start != null && end != null) {
      val scoped = all.filter { it in start..end }
      if (scoped.isNotEmpty()) {
        return scoped
      }
    }
    return all
  }

  suspend fun startSelection(x: Float, y: Float) {
    val config = readingEventPresenter.hifzConfigFlow.value
    if (config.enabled) {
      handleHifzLongPress(x, y, config)
      return
    }
    selectionStartSuraAyah = null
    selectionHelper.startSelection(x, y)
    modifySelectionRange(0f, 0f)
  }

  fun onPagePositioned(x: Float, y: Float, width: Int, height: Int) {
    selectionHelper.setPageDimensions(width, height)
    val changeScrollY = y != lastYOffset
    lastXOffset = x
    lastYOffset = y

    if (changeScrollY) {
      applyUpdatedSelectionScrollY(y)
    }
  }

  suspend fun modifySelectionRange(offsetX: Float, offsetY: Float) {
    if (readingEventPresenter.hifzConfigFlow.value.enabled) {
      return
    }
    val previousSelection = readingEventPresenter.ayahSelectionFlow.value
    val ayahHighlights = pageDetailsFetcher.await().ayahBounds
    val selectedAyah = selectionHelper.modifySelectionRange(offsetX, offsetY, ayahHighlights)
    if (selectedAyah != null) {
      val selectionStart = selectionStartSuraAyah ?: selectedAyah
      selectionStartSuraAyah = selectionStart

      val updatedSelection =
        previousSelection.mergeWith(AyahSelection.Ayah(selectedAyah), selectionStart)
      if (updatedSelection != previousSelection) {
        // clear the selection when the page changes for a selection range
        val clearSelection = doesSpanMultiplePages(updatedSelection)
        val selectionToUpdate =
          if (clearSelection) { updatedSelection.withSelectionIndicator(SelectionIndicator.None) }
          else { updatedSelection }
        readingEventPresenter.onAyahSelection(selectionToUpdate)
      }
    }
  }

  private fun doesSpanMultiplePages(ayahSelection: AyahSelection): Boolean {
    return if (ayahSelection is AyahSelection.AyahRange) {
      val startSuraAyah = ayahSelection.startSuraAyah
      val endSuraAyah = ayahSelection.endSuraAyah
      val start = quranPageInfo.pageForSuraAyah(startSuraAyah.sura, startSuraAyah.ayah)
      val end = quranPageInfo.pageForSuraAyah(endSuraAyah.sura, endSuraAyah.ayah)
      start != end
    } else {
      false
    }
  }

  suspend fun endSelection() {
    stopHifzContinuousReveal()
    peekingHifzAyah.value = null
    if (readingEventPresenter.hifzConfigFlow.value.enabled) {
      return
    }
    selectionStartSuraAyah = null
    selectionHelper.endSelection()
    val currentSelection = readingEventPresenter.ayahSelectionFlow.value
    if (currentSelection !is AyahSelection.None &&
      (currentSelection.selectionIndicator() is SelectionIndicator.None ||
          currentSelection.selectionIndicator() is SelectionIndicator.ScrollOnly)
    ) {
      val bounds = boundsFor(currentSelection)
      if (bounds != null) {
        val (firstBounds, lastBounds) = bounds
        val updated = currentSelection.withSelectionIndicator(
          SelectionIndicator.SelectedItemPosition(
            firstBounds,
            lastBounds,
            yScroll = lastYOffset
          )
        )

        if (updated != currentSelection) {
          readingEventPresenter.onAyahSelection(updated)
        }
      }
    }
  }

  private fun applyUpdatedSelectionScrollY(y: Float) {
    val currentSelection = readingEventPresenter.ayahSelectionFlow.value
    val selectionIndicator = currentSelection.selectionIndicator()
    if (selectionIndicator !is SelectionIndicator.None && selectionIndicator !is SelectionIndicator.ScrollOnly) {
      val updatedSelectionIndicator = selectionIndicator.withYScroll(y)
      val updatedSelection = currentSelection.withSelectionIndicator(updatedSelectionIndicator)
      readingEventPresenter.onAyahSelection(updatedSelection)
    }
  }

  private suspend fun boundsFor(selection: AyahSelection): Pair<SelectionRectangle, SelectionRectangle>? {
    val startAyah = selection.startSuraAyah() ?: return null
    val endAyah = selection.endSuraAyah() ?: return null

    val highlights = pageDetailsFetcher.await().ayahBounds
    val initialStartBounds = highlights.firstOrNull { it.sura == startAyah.sura && it.ayah == startAyah.ayah }
    val initialEndBounds = highlights.lastOrNull { it.sura == endAyah.sura && it.ayah == endAyah.ayah }

    // if the selection spans multiple pages, we might have either a start or
    // an end - use the one we have for the other one in this case.
    val startBounds = initialStartBounds ?: initialEndBounds
    val endBounds = initialEndBounds ?: initialStartBounds

    return if (startBounds != null && endBounds != null) {
      val startRectangle = selectionHelper.selectionRectangle(startBounds)
      val endRectangle = selectionHelper.selectionRectangle(endBounds)
      if (startRectangle != null && endRectangle != null) {
        // for now only offset by x, we'll use scrollY for y
        // when tablet is implemented, we should reconsider
        startRectangle.offset(lastXOffset, 0f) to
            endRectangle.offset(lastXOffset, 0f)
      } else {
        null
      }
    } else {
      null
    }
  }

  private fun pageSelection(): Flow<ImmutableList<HighlightAyah>> {
    val baseHighlights = combine(
      bookmarksDao.bookmarksForPage(page),
      highlightsForPage(),
      readingEventPresenter.ayahSelectionFlow,
      audioStatusRepository.audioPlaybackFlow,
    ) { bookmarks, highlights, selectedAyah, audioPlaybackStatus ->
      val pageDetails = pageDetailsFetcher.await()
      val ayahHighlights = pageDetails.ayahBounds
      val currentBookmarkHighlights = bookmarks.map {
          bookmark -> ayahHighlights.filter { it.sura == bookmark.sura && it.ayah == bookmark.ayah }
      }.map { HighlightAyah(HighlightType.Bookmark, it) }

      val colorHighlights = highlights.map { highlight ->
        val suraAyah = highlight.suraAyah
        HighlightAyah(
          HighlightType.Highlight(highlight.color),
          ayahHighlights.filter { it.sura == suraAyah.sura && it.ayah == suraAyah.ayah }
        )
      }

      val bookmarkHighlights =
        if (currentBookmarkHighlights.isEmpty() || settings.shouldShowBookmarks()) {
          currentBookmarkHighlights
        }
        else {
          emptyList()
        }

      val selectedAyahHighlights =
        when (selectedAyah) {
          is AyahSelection.Ayah -> {
            val suraAyah = selectedAyah.suraAyah
            ayahHighlights.filter { it.sura == suraAyah.sura && it.ayah == suraAyah.ayah }
          }
          is AyahSelection.AyahRange -> {
            val start = selectedAyah.startSuraAyah
            val end = selectedAyah.endSuraAyah
            ayahHighlights.filter { isAyahWithin(it.sura, it.ayah, start, end) }
          }
          AyahSelection.None -> emptyList()
        }
      val shouldScroll = selectedAyah is AyahSelection.Ayah &&
          selectedAyah.selectionIndicator is SelectionIndicator.ScrollOnly
      val selectedHighlights = HighlightAyah(HighlightType.Selection, selectedAyahHighlights, shouldScroll)

      val audioPlaybackAyah = audioPlaybackStatus.currentPlaybackAyah()
      val audioHighlight = if (audioPlaybackAyah == null) {
        emptyList()
      } else {
        ayahHighlights.filter {
          it.sura == audioPlaybackAyah.sura && it.ayah == audioPlaybackAyah.ayah
        }
      }

      val audioPlaybackWord = audioPlaybackStatus.currentPlaybackWord()
      val wordHighlights = if (audioPlaybackAyah == null || audioPlaybackWord == null) {
        emptyList()
      } else {
        val ayahWords = pageDetails.wordBounds.filter { it.sura == audioPlaybackAyah.sura && it.ayah == audioPlaybackAyah.ayah }

        // find the corresponding mapping from imlaei => uthmani, since audioWordNumber is imlaei
        val targetWord = pageDetails.imlaeiUthmaniMappings.find {
          it.sura == audioPlaybackAyah.sura && it.ayah == audioPlaybackAyah.ayah && it.audioWordNumber == audioPlaybackWord
        }

        // each word in imlaei might correspond to one or more words in uthmani
        targetWord?.glyphWordNumbers.orEmpty()
          .mapNotNull { ayahWords.getOrNull(it - 1) }
          .map { it.asAyahHighlight() }
      }

      val audioAyahHighlights = HighlightAyah(HighlightType.Audio, audioHighlight, wordHighlights.isEmpty())
      val audioWordHighlights = HighlightAyah(HighlightType.AudioWord, wordHighlights, true)

      (colorHighlights + bookmarkHighlights + selectedHighlights + audioAyahHighlights + audioWordHighlights)
        .filter { it.ayahHighlights.isNotEmpty() }
    }

    return combine(
      baseHighlights,
      readingEventPresenter.hifzConfigFlow,
      revealedHifzWords,
      peekingHifzAyah
    ) { base, hifzConfig, revealed, peeking ->
      if (!hifzConfig.enabled) {
        return@combine base.toImmutableList()
      }
      val pageDetails = pageDetailsFetcher.await()
      val allOnPage = pageDetails.ayahBounds.map { SuraAyah(it.sura, it.ayah) }.distinct()
      val scopeStart = hifzConfig.scopeStart
      val scopeEnd = hifzConfig.scopeEnd
      val ordered = if (scopeStart != null && scopeEnd != null) {
        val scoped = allOnPage.filter { it in scopeStart..scopeEnd }
        if (scoped.isNotEmpty()) scoped else allOnPage
      } else {
        allOnPage
      }
      val wordsByAyah = pageDetails.wordBounds.groupBy { SuraAyah(it.sura, it.ayah) }
      val ayahRectsByAyah = pageDetails.ayahBounds.groupBy { SuraAyah(it.sura, it.ayah) }

      val hiddenAyahs = LinkedHashSet<SuraAyah>()
      val coveredRects = ArrayList<AyahHighlight>()
      var revealedAyahCount = 0
      var revealedWordCount = 0

      for (ayah in ordered) {
        val words = wordsByAyah[ayah]
        val hasWordData = !words.isNullOrEmpty()
        val total = words?.size ?: 1
        val effective = effectiveRevealedWords(ayah, total, hasWordData, hifzConfig, revealed)
        revealedWordCount += effective
        if (effective >= total) {
          revealedAyahCount++
        } else if (ayah != peeking) {
          hiddenAyahs.add(ayah)
          if (effective > 0 && hasWordData) {
            val remainingByLine = words.drop(effective).groupBy { it.line }
            for ((lineId, lineWords) in remainingByLine) {
              val minLeft = lineWords.minOf { it.left }
              val maxRight = lineWords.maxOf { it.right }
              val firstWord = lineWords.first()
              coveredRects.add(
                AyahHighlight(
                  ayahId = firstWord.id,
                  page = page,
                  sura = ayah.sura,
                  ayah = ayah.ayah,
                  lineId = lineId,
                  left = minLeft,
                  right = maxRight
                )
              )
            }
          } else {
            coveredRects.addAll(ayahRectsByAyah[ayah].orEmpty())
          }
        }
      }

      readingEventPresenter.reportHifzProgress(
        LineHifzProgress(
          page = page,
          revealedAyahs = revealedAyahCount,
          totalAyahs = ordered.size,
          revealedWords = revealedWordCount
        )
      )
      if (hiddenAyahs.isEmpty()) {
        return@combine base.toImmutableList()
      }

      val hifzHighlight = HighlightAyah(
        HighlightType.HifzCover(
          showAyahNumbers = hifzConfig.showAyahNumbers,
          hiddenAyahs = hiddenAyahs,
          coverStyleKey = hifzConfig.coverStyleKey
        ),
        coveredRects
      )
      (base + hifzHighlight)
        .filter { it.ayahHighlights.isNotEmpty() }
        .toImmutableList()
    }
  }

  private fun readingBookmarksForPage(): Flow<ImmutableList<ReadingBookmarkAyah>> {
    return readingBookmarksDao.readingBookmarksFlow()
      .map { readingBookmarks ->
        val ayahBounds = pageDetailsFetcher.await().ayahBounds
        readingBookmarks
          .filterIsInstance<AyahReadingBookmark>()
          .groupBy({ it.asSuraAyah() }, { it.slot })
          .map { (suraAyah, slots) ->
            ReadingBookmarkAyah(
              slots.sorted().toImmutableList(),
              ayahBounds.filter { it.sura == suraAyah.sura && it.ayah == suraAyah.ayah }
            )
          }
          .filter { it.ayahHighlights.isNotEmpty() }
          .toImmutableList()
      }
      .distinctUntilChanged()
  }

  private fun highlightsForPage(): Flow<List<Highlight>> {
    val range = quranInfo.getVerseRangeForPage(page)
    val startAyah = SuraAyah(range.startSura, range.startAyah)
    val endAyah = SuraAyah(range.endingSura, range.endingAyah)
    return highlightsDao.highlightsFlow()
      .map { highlights -> highlights.filter { it.suraAyah in startAyah..endAyah } }
      .distinctUntilChanged()
  }

  private fun isAyahWithin(sura: Int, ayah: Int, start: SuraAyah, end: SuraAyah): Boolean {
    return SuraAyah(sura, ayah) in start..end
  }

  private suspend fun linesForPageWithProfiles(
    page: Int,
    computeProfiles: Boolean
  ): Pair<ImmutableList<LineModel>, Map<Int, IntArray>> {
    return withContext(Dispatchers.IO) {
      val lines = mutableListOf<LineModel>()
      val profiles = if (computeProfiles) HashMap<Int, IntArray>(15) else emptyMap()
      val whence = quranFileManager.quranImagesDirectory()
      var reusableBuffer: ByteArray? = null
      for (lineNumber in 1..15) {
        val file = File(File(whence, page.toString()), "$lineNumber.png")

        val fileName = file.toString()
        val sourceBitmap = BitmapFactory.decodeFile(fileName, options)
        if (sourceBitmap != null) {
          val bitmap = sourceBitmap.extractAlpha()
          sourceBitmap.recycle()
          val lineId = lineNumber - 1
          if (computeProfiles && profiles is MutableMap) {
            val needed = bitmap.rowBytes * bitmap.height
            if (reusableBuffer == null || reusableBuffer.size < needed) {
              reusableBuffer = ByteArray(needed)
            }
            profiles[lineId] = computeLineInkProfile(bitmap, reusableBuffer)
          }
          lines.add(LineModel(lineId, bitmap.asImageBitmap()))
        } else {
          val status = if (file.exists()) {
            "exists: ${file.name} with length ${file.length()}"
          } else {
            "missing"
          }
          throw MissingLineByLineImagesException("Failed to load line $lineNumber for page $page - file $status")
        }
      }
      lines.toImmutableList() to profiles
    }
  }

  private fun computeLineInkProfile(alphaBitmap: Bitmap, bufferBytes: ByteArray): IntArray {
    val w = alphaBitmap.width
    val h = alphaBitmap.height
    val profile = IntArray(w)
    if (w <= 0 || h <= 0 || alphaBitmap.config != Bitmap.Config.ALPHA_8) {
      return profile
    }
    val rowBytes = alphaBitmap.rowBytes
    val byteBuffer = ByteBuffer.wrap(bufferBytes, 0, rowBytes * h)
    alphaBitmap.copyPixelsToBuffer(byteBuffer)
    val yStart = (h * 0.28f).toInt().coerceIn(0, h - 1)
    val yEnd = (h * 0.75f).toInt().coerceIn(yStart + 1, h)
    var y = yStart
    while (y < yEnd) {
      val rowOffset = y * rowBytes
      for (x in 0 until w) {
        profile[x] += bufferBytes[rowOffset + x].toInt() and 0xFF
      }
      y += 2
    }
    return profile
  }

  private suspend fun sidelinesForPage(page: Int): ImmutableList<SidelineModel> {
    return withContext(Dispatchers.IO) {
      val whence = quranFileManager.quranImagesDirectory()
      val direction = if (page % 2 == 0) SidelineDirection.DOWN else SidelineDirection.UP
      val sidelinesDirectory = File(File(whence, page.toString()), "sidelines")
      if (sidelinesDirectory.isDirectory) {
        val files = sidelinesDirectory.listFiles()
          ?.filter {
            val filenameWithoutOverrides =
              it.nameWithoutExtension.replace("_down", "").replace("_up", "")
            it.extension == "png" &&
                filenameWithoutOverrides.toIntOrNull() != null
          } ?: emptyList()
        files.mapNotNull {
          val filenameWithoutOverrides =
            it.nameWithoutExtension.replace("_down", "").replace("_up", "")
          val number = filenameWithoutOverrides.toInt()

          val actualDirection = if ("_up" in it.nameWithoutExtension) {
            SidelineDirection.UP
          } else if ("_down" in it.nameWithoutExtension) {
            SidelineDirection.DOWN
          } else {
            direction
          }

          val sourceBitmap = BitmapFactory.decodeFile(it.toString(), options)
          if (sourceBitmap != null) {
            val bitmap = sourceBitmap.extractAlpha()
            sourceBitmap.recycle()
            SidelineModel(bitmap.asImageBitmap(), number, actualDirection)
          } else {
            crashReporter.log("failed to load sideline image [$it] on page [$page]")
            null
          }
        }.toImmutableList()
      } else {
        persistentListOf()
      }
    }
  }

  companion object {
    private const val HAFIZ_CONTINUOUS_DELAY_MS = 300L
    private const val STYLE_WORD_BY_WORD = "word"
    private const val STYLE_CONTINUOUS = "continuous"
    private const val STYLE_PEEK = "peek"

    private val options = BitmapFactory.Options()
      .apply {
        inPreferredConfig = Bitmap.Config.ALPHA_8
      }
  }
}
