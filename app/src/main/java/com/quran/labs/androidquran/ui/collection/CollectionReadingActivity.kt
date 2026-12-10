package com.quran.labs.androidquran.ui.collection

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ayahsearch.AyahGroupHeader
import com.quran.labs.androidquran.ayahsearch.AyahSearchAdapter
import com.quran.labs.androidquran.ayahsearch.AyahSearchResult
import com.quran.labs.androidquran.ayahsearch.AyahSearchTranslationRepository
import com.quran.labs.androidquran.ayahsearch.LafziSearchRepository
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.labs.androidquran.common.audio.model.playback.AudioRequest
import com.quran.labs.androidquran.common.audio.model.playback.AudioStatus
import com.quran.labs.androidquran.common.audio.model.playback.PlaybackStatus
import com.quran.labs.androidquran.common.audio.repository.AudioStatusRepository
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.common.audio.util.QariUtil
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.feature.reading.presenter.AudioPresenter
import com.quran.labs.androidquran.feature.reading.presenter.AudioPresenterScreen
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.service.AudioService
import com.quran.labs.androidquran.service.QuranDownloadService
import com.quran.labs.androidquran.service.util.DefaultDownloadReceiver
import com.quran.labs.androidquran.service.util.QuranDownloadNotifier
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
import com.quran.mobile.feature.share.R as ShareR
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Dedicated reading view for every ayah in a collection.
 *
 * Ayahs from all entries are expanded, de-duplicated in entry order, loaded via batched queries
 * concurrently with optional translations, and displayed in either Card or Continuous Mushaf mode
 * with live controls for audio playback, Hifz hide/reveal, translation, text size, and quick entry
 * navigation.
 */
class CollectionReadingActivity : AppCompatActivity(),
  AudioPresenterScreen,
  DefaultDownloadReceiver.SimpleDownloadListener {

  @Inject lateinit var collectionDao: AyahCollectionDao
  @Inject lateinit var lafziSearchRepository: LafziSearchRepository
  @Inject lateinit var translationRepository: AyahSearchTranslationRepository
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranNavigatorFactory: QuranNavigator.Factory
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker
  @Inject lateinit var audioPresenter: AudioPresenter
  @Inject lateinit var audioStatusRepository: AudioStatusRepository
  @Inject lateinit var currentQariManager: CurrentQariManager
  @Inject lateinit var qariUtil: QariUtil
  @Inject lateinit var audioUtils: AudioUtils

  private val quranNavigator by lazy { quranNavigatorFactory.create(this) }

  private lateinit var sheetHost: ViewGroup
  private lateinit var readingList: RecyclerView
  private lateinit var layoutManager: LinearLayoutManager
  private lateinit var adapter: AyahSearchAdapter
  private lateinit var progress: ProgressBar
  private lateinit var emptyView: View
  private lateinit var collectionNoteView: TextView

  private lateinit var hifzBar: View
  private lateinit var hifzProgressText: TextView
  private lateinit var chipHifzFirstWord: TextView
  private lateinit var chipHifzRevealAll: TextView
  private lateinit var chipHifzHideAll: TextView

  private lateinit var audioBar: View
  private lateinit var audioQariContainer: View
  private lateinit var audioTitle: TextView
  private lateinit var audioSubtitle: TextView
  private lateinit var audioLoadingSpinner: ProgressBar
  private lateinit var audioBtnRepeat: ImageButton
  private lateinit var audioBtnPrev: ImageButton
  private lateinit var audioBtnPlayPause: ImageButton
  private lateinit var audioBtnNext: ImageButton
  private lateinit var audioBtnStop: ImageButton

  private var downloadReceiver: DefaultDownloadReceiver? = null
  private var bottomInsetPx = 0

  private var collectionId: Long = -1
  private var currentSort: CollectionEntrySort = CollectionEntrySort.MANUAL
  private var showTranslation = true
  private var continuousAyahs = false
  private var hifzMode = false
  private var hifzFirstWord = false
  private var textSizeSp = 24
  private var translationsLoaded = false
  private var loadedIds: List<Int> = emptyList()
  private var orderedGroups: List<AyahGroupHeader> = emptyList()
  private var orderedEntries: List<AyahCollectionEntry> = emptyList()
  private var entryByFirstAyahId: Map<Int, AyahCollectionEntry> = emptyMap()

  private var playingEntryIndex = -1
  private var isAudioSessionActive = false
  private var sawPlaybackForCurrentEntry = false
  private var repeatCurrentEntry = false
  private var isDownloadingAudio = false
  private var lastPlaybackStatus: PlaybackStatus? = null
  private var lastScrolledAyah: SuraAyah? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    (application as QuranApplication).applicationComponent.inject(this)
    setContentView(R.layout.activity_collection_reading)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    collectionId = intent.getLongExtra(EXTRA_COLLECTION_ID, -1L)
    if (collectionId <= 0L) {
      finish()
      return
    }

    currentSort = CollectionEntrySort.fromKey(quranSettings.getCollectionSortOrder(collectionId))
    showTranslation = quranSettings.isCollectionReadingShowTranslation()
    continuousAyahs = quranSettings.isCollectionReadingContinuous()
    textSizeSp = quranSettings.collectionReadingTextSize.coerceIn(MIN_TEXT_SIZE_SP, MAX_TEXT_SIZE_SP)

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    sheetHost = findViewById(R.id.reading_sheet_host)
    readingList = findViewById(R.id.reading_list)
    progress = findViewById(R.id.reading_progress)
    emptyView = findViewById(R.id.reading_empty)
    collectionNoteView = findViewById(R.id.reading_collection_note)

    hifzBar = findViewById(R.id.reading_hifz_bar)
    hifzProgressText = findViewById(R.id.hifz_progress_text)
    chipHifzFirstWord = findViewById(R.id.chip_hifz_first_word)
    chipHifzRevealAll = findViewById(R.id.chip_hifz_reveal_all)
    chipHifzHideAll = findViewById(R.id.chip_hifz_hide_all)

    audioBar = findViewById(R.id.collection_audio_bar)
    audioQariContainer = findViewById(R.id.audio_qari_container)
    audioTitle = findViewById(R.id.audio_now_playing_title)
    audioSubtitle = findViewById(R.id.audio_now_playing_subtitle)
    audioLoadingSpinner = findViewById(R.id.audio_loading_spinner)
    audioBtnRepeat = findViewById(R.id.audio_btn_repeat)
    audioBtnPrev = findViewById(R.id.audio_btn_prev)
    audioBtnPlayPause = findViewById(R.id.audio_btn_play_pause)
    audioBtnNext = findViewById(R.id.audio_btn_next)
    audioBtnStop = findViewById(R.id.audio_btn_stop)

    adapter = AyahSearchAdapter(
      context = this,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      showPageNumber = false,
      onResultClick = ::openResultOrEntry,
      onCopyClick = ::copyAyah,
      onGroupOpenClick = ::openEntryRange,
      onGroupPlayClick = ::playEntryAt,
      onHifzProgressChanged = ::updateHifzProgress
    )
    adapter.showTranslation = showTranslation
    adapter.showContinuous = continuousAyahs
    adapter.arabicTextSizeSp = textSizeSp.toFloat()

    layoutManager = LinearLayoutManager(this)
    readingList.layoutManager = layoutManager
    readingList.adapter = adapter

    setupHifzBar()
    setupAudioBar()

    val root = findViewById<View>(R.id.root)
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      bottomInsetPx = insets.bottom
      root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        topMargin = insets.top
        leftMargin = insets.left
        rightMargin = insets.right
      }
      applyBottomInsets()
      windowInsets
    }

    observeAudioStatus()
    loadCollection()
  }

  override fun onStart() {
    super.onStart()
    audioPresenter.bind(this)
    val receiver = DefaultDownloadReceiver(this, QuranDownloadService.DOWNLOAD_TYPE_AUDIO).apply {
      setCanCancelDownload(true)
      setListener(this@CollectionReadingActivity)
    }
    LocalBroadcastManager.getInstance(this).registerReceiver(
      receiver,
      IntentFilter(QuranDownloadNotifier.ProgressIntent.INTENT_NAME)
    )
    downloadReceiver = receiver
  }

  override fun onStop() {
    downloadReceiver?.let { receiver ->
      receiver.setListener(null)
      LocalBroadcastManager.getInstance(this).unregisterReceiver(receiver)
    }
    downloadReceiver = null
    audioPresenter.unbind(this)
    super.onStop()
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    menuInflater.inflate(R.menu.collection_reading_menu, menu)
    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    val activeTint = ContextCompat.getColor(this, R.color.accent_navy_gold)
    val defaultTint = ContextCompat.getColor(this, R.color.toolbar_icon_tint)

    menu.findItem(R.id.action_play_collection)?.let { item ->
      item.isVisible = orderedEntries.isNotEmpty()
      val iconRes = if (isAudioSessionActive && lastPlaybackStatus == PlaybackStatus.PLAYING) {
        R.drawable.ic_pause_24
      } else {
        R.drawable.ic_play_arrow_24
      }
      val drawable = ContextCompat.getDrawable(this, iconRes)?.mutate()
      if (drawable != null) {
        DrawableCompat.setTint(drawable, if (isAudioSessionActive) activeTint else defaultTint)
        item.icon = drawable
      }
    }

    menu.findItem(R.id.action_toggle_hifz)?.let { item ->
      item.isVisible = orderedEntries.isNotEmpty()
      val iconRes = if (hifzMode) R.drawable.ic_hafiz_mode_on else R.drawable.ic_hafiz_mode
      val drawable = ContextCompat.getDrawable(this, iconRes)?.mutate()
      if (drawable != null) {
        DrawableCompat.setTint(drawable, if (hifzMode) activeTint else defaultTint)
        item.icon = drawable
      }
    }

    menu.findItem(R.id.action_jump_entry)?.let { item ->
      item.isVisible = orderedGroups.size >= 2
      val drawable = item.icon?.mutate()
      if (drawable != null) {
        DrawableCompat.setTint(drawable, defaultTint)
        item.icon = drawable
      }
    }

    menu.findItem(R.id.action_reading_options)?.let { item ->
      val drawable = item.icon?.mutate()
      if (drawable != null) {
        DrawableCompat.setTint(drawable, defaultTint)
        item.icon = drawable
      }
    }

    return super.onPrepareOptionsMenu(menu)
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    when (item.itemId) {
      android.R.id.home -> {
        finish()
        return true
      }

      R.id.action_play_collection -> {
        if (orderedEntries.isNotEmpty()) {
          if (isAudioSessionActive) {
            togglePlayPause()
          } else {
            playEntryAt(0)
          }
        }
        return true
      }

      R.id.action_toggle_hifz -> {
        toggleHifzMode()
        return true
      }

      R.id.action_jump_entry -> {
        showJumpToEntrySheet()
        return true
      }

      R.id.action_reading_options -> {
        showReadingOptionsSheet()
        return true
      }
    }
    return super.onOptionsItemSelected(item)
  }

  private fun setupHifzBar() {
    chipHifzFirstWord.setOnClickListener {
      hifzFirstWord = !hifzFirstWord
      adapter.hifzShowFirstWord = hifzFirstWord
      updateHifzFirstWordStyle()
    }
    chipHifzRevealAll.setOnClickListener { adapter.revealAllHifz() }
    chipHifzHideAll.setOnClickListener { adapter.hideAllHifz() }
    updateHifzFirstWordStyle()
  }

  private fun updateHifzFirstWordStyle() {
    chipHifzFirstWord.setTextColor(
      ContextCompat.getColor(
        this,
        if (hifzFirstWord) R.color.accent_navy_gold else R.color.sura_details_color
      )
    )
  }

  private fun setupAudioBar() {
    audioQariContainer.setOnClickListener { showQariPickerDialog() }
    audioBtnRepeat.setOnClickListener { toggleRepeatEntry() }
    audioBtnPrev.setOnClickListener {
      if (playingEntryIndex > 0) {
        playEntryAt(playingEntryIndex - 1)
      }
    }
    audioBtnPlayPause.setOnClickListener { togglePlayPause() }
    audioBtnNext.setOnClickListener {
      if (playingEntryIndex in 0 until orderedEntries.lastIndex) {
        playEntryAt(playingEntryIndex + 1)
      }
    }
    audioBtnStop.setOnClickListener { stopPlayback() }
    updateAudioBarState()
  }

  private fun applyBottomInsets() {
    if (audioBar.visibility == View.VISIBLE) {
      audioBar.setPadding(0, 0, 0, bottomInsetPx + dp(6))
      readingList.setPadding(
        readingList.paddingLeft,
        readingList.paddingTop,
        readingList.paddingRight,
        dp(24)
      )
    } else {
      audioBar.setPadding(0, 0, 0, 0)
      readingList.setPadding(
        readingList.paddingLeft,
        readingList.paddingTop,
        readingList.paddingRight,
        bottomInsetPx + dp(24)
      )
    }
  }

  private fun updateControlsBarState() {
    invalidateOptionsMenu()
  }

  private fun toggleHifzMode() {
    hifzMode = !hifzMode
    adapter.hifzModeEnabled = hifzMode
    adapter.hifzShowFirstWord = hifzFirstWord
    hifzBar.visibility = if (hifzMode && loadedIds.isNotEmpty()) View.VISIBLE else View.GONE
    updateControlsBarState()
  }

  private fun updateHifzProgress(revealed: Int, total: Int) {
    hifzProgressText.text = getString(R.string.collection_reading_hifz_progress, revealed, total)
  }

  private fun setContinuousMode(enabled: Boolean) {
    if (continuousAyahs == enabled) return
    continuousAyahs = enabled
    quranSettings.setCollectionReadingContinuous(continuousAyahs)
    adapter.showContinuous = continuousAyahs
    updateControlsBarState()
  }

  private fun toggleTranslation(onResolved: ((Boolean) -> Unit)? = null) {
    lifecycleScope.launch {
      val hasTranslation = translationRepository.hasDownloadedTranslation()
      if (!hasTranslation) {
        if (showTranslation) {
          showTranslation = false
          quranSettings.setCollectionReadingShowTranslation(false)
          adapter.showTranslation = false
          updateControlsBarState()
        }
        Toast.makeText(
          this@CollectionReadingActivity,
          R.string.no_translation_installed,
          Toast.LENGTH_SHORT
        ).show()
        onResolved?.invoke(false)
        return@launch
      }

      showTranslation = !showTranslation
      quranSettings.setCollectionReadingShowTranslation(showTranslation)
      adapter.showTranslation = showTranslation
      updateControlsBarState()
      onResolved?.invoke(showTranslation)
      if (showTranslation && !translationsLoaded && loadedIds.isNotEmpty()) {
        lazyLoadTranslations()
      }
    }
  }

  private fun setTextSize(nextSp: Int) {
    val clamped = nextSp.coerceIn(MIN_TEXT_SIZE_SP, MAX_TEXT_SIZE_SP)
    if (clamped == textSizeSp) return
    textSizeSp = clamped
    quranSettings.setCollectionReadingTextSize(textSizeSp)
    adapter.arabicTextSizeSp = textSizeSp.toFloat()
  }

  private fun selectSort(sort: CollectionEntrySort) {
    if (sort == currentSort) return
    currentSort = sort
    quranSettings.setCollectionSortOrder(collectionId, sort.name)
    if (isAudioSessionActive) {
      stopPlayback()
    }
    loadCollection()
  }

  private fun showReadingOptionsSheet() {
    CollectionReadingOptionsSheetWrapper.show(
      context = this,
      hostContainer = sheetHost,
      initialContinuous = continuousAyahs,
      initialShowTranslation = showTranslation,
      initialTextSizeSp = textSizeSp,
      minTextSizeSp = MIN_TEXT_SIZE_SP,
      maxTextSizeSp = MAX_TEXT_SIZE_SP,
      initialSort = currentSort,
      showSortOptions = orderedEntries.size >= 2,
      onSetContinuous = ::setContinuousMode,
      onToggleTranslation = { onResolved -> toggleTranslation(onResolved) },
      onSetTextSizeSp = ::setTextSize,
      onSelectSort = ::selectSort
    )
  }

  private fun resolveCurrentEntryIndex(): Int {
    if (isAudioSessionActive && playingEntryIndex in orderedGroups.indices) {
      return playingEntryIndex
    }
    val firstVisible = layoutManager.findFirstVisibleItemPosition()
    if (firstVisible == RecyclerView.NO_POSITION) return -1
    var active = 0
    for (i in orderedGroups.indices) {
      val groupPos = adapter.positionForGroup(i)
      if (groupPos <= firstVisible) {
        active = i
      } else {
        break
      }
    }
    return active
  }

  private fun showJumpToEntrySheet() {
    if (orderedGroups.size < 2) return
    val items = orderedGroups.mapIndexed { index, group ->
      val entry = orderedEntries.getOrNull(index)
      val ayahCount = if (entry != null) {
        CollectionDialogs.countAyahsInRange(
          quranInfo,
          entry.startSura,
          entry.startAyah,
          entry.endSura,
          entry.endAyah
        )
      } else {
        1
      }
      JumpEntryItem(
        index = index,
        name = group.name,
        range = group.range,
        ayahCount = ayahCount,
        note = group.note
      )
    }
    CollectionJumpToEntrySheetWrapper.show(
      context = this,
      hostContainer = sheetHost,
      entries = items,
      currentEntryIndex = resolveCurrentEntryIndex(),
      onSelectEntry = { which ->
        val position = adapter.positionForGroup(which)
        layoutManager.scrollToPositionWithOffset(position, 0)
      }
    )
  }

  private fun observeAudioStatus() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        audioStatusRepository.audioPlaybackFlow.collect { status ->
          when (status) {
            is AudioStatus.Playback -> {
              if (!isAudioSessionActive) return@collect
              sawPlaybackForCurrentEntry = true
              isDownloadingAudio = false
              lastPlaybackStatus = status.playbackStatus
              val currentAyah = status.currentAyah
              adapter.activePlaybackAyah = currentAyah
              if (currentAyah != lastScrolledAyah) {
                lastScrolledAyah = currentAyah
                adapter.positionForAyah(currentAyah.sura, currentAyah.ayah)?.let { pos ->
                  val first = layoutManager.findFirstCompletelyVisibleItemPosition()
                  val last = layoutManager.findLastCompletelyVisibleItemPosition()
                  if (pos < first || pos > last) {
                    layoutManager.scrollToPositionWithOffset(pos, dp(16))
                  }
                }
              }
              updateAudioBarState(currentAyah = currentAyah, qariName = status.audioRequest.qari.name)
              invalidateOptionsMenu()
            }

            AudioStatus.Stopped -> {
              adapter.activePlaybackAyah = null
              lastPlaybackStatus = null
              lastScrolledAyah = null
              if (isAudioSessionActive && sawPlaybackForCurrentEntry && !isDownloadingAudio) {
                sawPlaybackForCurrentEntry = false
                if (playingEntryIndex + 1 < orderedEntries.size) {
                  playEntryAt(playingEntryIndex + 1)
                } else {
                  isAudioSessionActive = false
                  playingEntryIndex = -1
                  updateControlsBarState()
                  updateAudioBarState()
                }
              } else if (!isAudioSessionActive) {
                updateControlsBarState()
                updateAudioBarState()
              }
            }
          }
        }
      }
    }
  }

  private fun playEntryAt(index: Int) {
    val entry = orderedEntries.getOrNull(index) ?: return
    playingEntryIndex = index
    isAudioSessionActive = true
    sawPlaybackForCurrentEntry = false
    isDownloadingAudio = false
    lastPlaybackStatus = PlaybackStatus.PREPARING
    lastScrolledAyah = null

    val groupPos = adapter.positionForGroup(index)
    layoutManager.scrollToPositionWithOffset(groupPos, dp(8))

    val qari = QariItem.fromQari(this, currentQariManager.currentQari())
    updateControlsBarState()
    updateAudioBarState(qariName = qari.name)

    audioPresenter.play(
      start = entry.start,
      end = entry.end,
      qari = qari,
      verseRepeat = 0,
      rangeRepeat = if (repeatCurrentEntry) -1 else 0,
      enforceRange = true,
      playbackSpeed = 1f,
      shouldStream = quranSettings.shouldStream()
    )
  }

  private fun togglePlayPause() {
    when (lastPlaybackStatus) {
      PlaybackStatus.PLAYING -> {
        startService(audioUtils.getAudioIntent(this, AudioService.ACTION_PAUSE))
      }

      PlaybackStatus.PAUSED -> {
        startService(audioUtils.getAudioIntent(this, AudioService.ACTION_PLAY))
      }

      else -> {
        val target = playingEntryIndex.takeIf { it in orderedEntries.indices } ?: 0
        playEntryAt(target)
      }
    }
  }

  private fun stopPlayback() {
    isAudioSessionActive = false
    sawPlaybackForCurrentEntry = false
    isDownloadingAudio = false
    playingEntryIndex = -1
    lastPlaybackStatus = null
    lastScrolledAyah = null
    adapter.activePlaybackAyah = null
    try {
      startService(audioUtils.getAudioIntent(this, AudioService.ACTION_STOP))
    } catch (e: IllegalStateException) {
      Timber.w(e, "Unable to stop audio service")
    }
    updateControlsBarState()
    updateAudioBarState()
  }

  private fun toggleRepeatEntry() {
    repeatCurrentEntry = !repeatCurrentEntry
    val currentStatus = audioStatusRepository.audioPlaybackFlow.value
    if (isAudioSessionActive && currentStatus is AudioStatus.Playback) {
      val updatedRequest = currentStatus.audioRequest.copy(
        rangeRepeatInfo = if (repeatCurrentEntry) -1 else 0
      )
      val intent = Intent(this, AudioService::class.java).apply {
        action = AudioService.ACTION_UPDATE_SETTINGS
        putExtra(AudioService.EXTRA_PLAY_INFO, updatedRequest)
      }
      try {
        startService(intent)
      } catch (e: IllegalStateException) {
        Timber.w(e, "Unable to update repeat setting")
      }
    }
    Toast.makeText(
      this,
      if (repeatCurrentEntry) {
        R.string.collection_reading_audio_repeat_on
      } else {
        R.string.collection_reading_audio_repeat_off
      },
      Toast.LENGTH_SHORT
    ).show()
    updateAudioBarState()
  }

  private fun showQariPickerDialog() {
    val qaris = qariUtil.getQariList()
    if (qaris.isEmpty()) return
    val currentId = currentQariManager.currentQariId()
    val checkedIndex = qaris.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val names = qaris.map { getString(it.nameResource) }.toTypedArray()

    AlertDialog.Builder(this)
      .setTitle(R.string.collection_reading_audio_select_qari)
      .setSingleChoiceItems(names, checkedIndex) { dialog, which ->
        val selected = qaris[which]
        currentQariManager.setCurrentQari(selected.id)
        dialog.dismiss()
        if (isAudioSessionActive && playingEntryIndex in orderedEntries.indices) {
          playEntryAt(playingEntryIndex)
        } else {
          updateAudioBarState()
        }
      }
      .setNegativeButton(android.R.string.cancel, null)
      .show()
  }

  private fun updateAudioBarState(
    currentAyah: SuraAyah? = null,
    qariName: String? = null
  ) {
    val showBar = isAudioSessionActive && playingEntryIndex in orderedEntries.indices
    val visibilityChanged = (audioBar.visibility == View.VISIBLE) != showBar
    audioBar.visibility = if (showBar) View.VISIBLE else View.GONE
    if (visibilityChanged) {
      applyBottomInsets()
    }
    if (!showBar) return

    val entry = orderedEntries[playingEntryIndex]
    val resolvedQariName = qariName ?: getString(currentQariManager.currentQari().nameResource)
    val indexPrefix = if (orderedEntries.size > 1) {
      "${playingEntryIndex + 1}/${orderedEntries.size} · "
    } else {
      ""
    }
    audioTitle.text = "$indexPrefix${entry.name}"

    audioSubtitle.text = when {
      isDownloadingAudio -> getString(R.string.collection_reading_audio_downloading)
      lastPlaybackStatus == PlaybackStatus.PREPARING && currentAyah == null ->
        "${getString(R.string.collection_reading_audio_preparing)} · $resolvedQariName"
      currentAyah != null -> {
        val suraName = quranDisplayData.getSuraName(this, currentAyah.sura, false)
        "$suraName ${currentAyah.sura}:${currentAyah.ayah} · $resolvedQariName"
      }
      else -> resolvedQariName
    }

    val isLoading = isDownloadingAudio || lastPlaybackStatus == PlaybackStatus.PREPARING
    audioLoadingSpinner.visibility = if (isLoading) View.VISIBLE else View.GONE

    audioBtnPlayPause.setImageResource(
      if (lastPlaybackStatus == PlaybackStatus.PLAYING) {
        R.drawable.ic_pause_24
      } else {
        R.drawable.ic_play_arrow_24
      }
    )

    val repeatTint = ContextCompat.getColor(
      this,
      if (repeatCurrentEntry) R.color.accent_navy_gold else R.color.sura_details_color
    )
    audioBtnRepeat.setColorFilter(repeatTint)

    val hasPrev = playingEntryIndex > 0
    val hasNext = playingEntryIndex < orderedEntries.lastIndex
    audioBtnPrev.isEnabled = hasPrev
    audioBtnPrev.alpha = if (hasPrev) 1f else 0.35f
    audioBtnNext.isEnabled = hasNext
    audioBtnNext.alpha = if (hasNext) 1f else 0.35f
  }

  override fun handlePlayback(request: AudioRequest?) {
    if (request == null) return
    val intent = Intent(this, AudioService::class.java).apply {
      action = AudioService.ACTION_PLAYBACK
      putExtra(AudioService.EXTRA_PLAY_INFO, request)
    }
    try {
      startService(intent)
    } catch (e: IllegalStateException) {
      Timber.e(e, "Unable to start audio playback")
    }
  }

  override fun handleRequiredDownload(downloadIntent: Intent?) {
    proceedWithDownload(downloadIntent)
  }

  override fun proceedWithDownload(downloadIntent: Intent?) {
    if (downloadIntent == null) return
    isDownloadingAudio = true
    updateAudioBarState()
    try {
      startService(downloadIntent)
    } catch (e: IllegalStateException) {
      Timber.e(e, "Unable to start audio download service")
      isDownloadingAudio = false
      updateAudioBarState()
    }
  }

  override fun handleDownloadSuccess() {
    isDownloadingAudio = false
    if (isAudioSessionActive) {
      audioPresenter.onDownloadSuccess()
    }
  }

  override fun handleDownloadFailure(errId: Int) {
    isDownloadingAudio = false
    Toast.makeText(this, R.string.collection_reading_audio_download_failed, Toast.LENGTH_SHORT).show()
    updateAudioBarState()
  }

  private fun loadCollection() {
    lifecycleScope.launch {
      val initialShowTranslation = showTranslation
      val loaded = try {
        withContext(Dispatchers.IO) {
          val collection = collectionDao.collection(collectionId)
            ?: return@withContext null
          val entries = sortCollectionEntries(collectionDao.entries(collectionId), currentSort)
          val ayahEntries = collectAyahIds(entries)
          val ids = ayahEntries.keys.toList()
          if (ids.isEmpty()) {
            return@withContext CollectionReadingData(
              collection = collection,
              ids = emptyList(),
              results = emptyList(),
              groupHeaders = emptyMap(),
              orderedGroups = emptyList(),
              orderedEntries = emptyList(),
              entryByFirstAyahId = emptyMap(),
              translationsLoaded = initialShowTranslation
            )
          }

          val (texts, translations) = coroutineScope {
            val textsDeferred = async { lafziSearchRepository.ayahs(ids) }
            val translationsDeferred = async {
              if (initialShowTranslation) translationRepository.translationsFor(ids) else emptyMap()
            }
            textsDeferred.await() to translationsDeferred.await()
          }

          val preParsedTranslations = withContext(Dispatchers.Default) {
            if (translations.isEmpty()) {
              emptyMap()
            } else {
              val map = HashMap<Int, CharSequence>(translations.size)
              for ((id, raw) in translations) {
                map[id] = AyahSearchAdapter.parseTranslationHtml(raw)
              }
              map
            }
          }

          val results = ArrayList<AyahSearchResult>(texts.size)
          val groupHeaders = HashMap<Int, AyahGroupHeader>()
          val orderedGroups = ArrayList<AyahGroupHeader>()
          val orderedEntries = ArrayList<AyahCollectionEntry>()
          val entryByFirstAyahId = HashMap<Int, AyahCollectionEntry>()
          var previousEntry = -1
          for (text in texts) {
            val entryIndex = ayahEntries[text.ayahId] ?: -1
            if (entryIndex != previousEntry) {
              entries.getOrNull(entryIndex)?.let { entry ->
                val header = AyahGroupHeader(
                  name = entry.name,
                  range = collectionRangeLabel(
                    this@CollectionReadingActivity,
                    quranDisplayData,
                    entry.start,
                    entry.end
                  ),
                  note = entry.note
                )
                groupHeaders[results.size] = header
                orderedGroups += header
                orderedEntries += entry
                entryByFirstAyahId[text.ayahId] = entry
              }
            }
            previousEntry = entryIndex
            results += AyahSearchResult(
              ayahId = text.ayahId,
              sura = text.sura,
              ayah = text.ayah,
              arabicText = text.text,
              highlightRanges = emptyList(),
              relevance = 0,
              translation = translations[text.ayahId],
              translationSpanned = preParsedTranslations[text.ayahId]
            )
          }
          CollectionReadingData(
            collection = collection,
            ids = ids,
            results = results,
            groupHeaders = groupHeaders,
            orderedGroups = orderedGroups,
            orderedEntries = orderedEntries,
            entryByFirstAyahId = entryByFirstAyahId,
            translationsLoaded = initialShowTranslation
          )
        }
      } catch (exception: Exception) {
        Timber.e(exception, "Unable to load collection reading data")
        null
      }

      if (loaded == null) {
        finish()
        return@launch
      }

      loadedIds = loaded.ids
      orderedGroups = loaded.orderedGroups
      orderedEntries = loaded.orderedEntries
      entryByFirstAyahId = loaded.entryByFirstAyahId
      translationsLoaded = loaded.translationsLoaded
      showCollectionTitle(loaded.collection, loaded.orderedGroups.size, loaded.results.size)
      if (loaded.collection.note.isNotBlank()) {
        collectionNoteView.visibility = View.VISIBLE
        collectionNoteView.text = loaded.collection.note
      } else {
        collectionNoteView.visibility = View.GONE
        collectionNoteView.text = null
      }
      updateControlsBarState()
      progress.visibility = View.GONE
      if (loaded.results.isEmpty()) {
        emptyView.visibility = View.VISIBLE
      } else {
        adapter.submitItems(loaded.results, loaded.groupHeaders)
      }
    }
  }

  private fun lazyLoadTranslations() {
    val ids = loadedIds
    if (ids.isEmpty()) return
    lifecycleScope.launch {
      try {
        val translations = translationRepository.translationsFor(ids)
        val preParsed = withContext(Dispatchers.Default) {
          val map = HashMap<Int, CharSequence>(translations.size)
          for ((id, raw) in translations) {
            map[id] = AyahSearchAdapter.parseTranslationHtml(raw)
          }
          map
        }
        translationsLoaded = true
        if (translations.isNotEmpty()) {
          adapter.updateTranslations(translations, preParsed)
        }
      } catch (exception: Exception) {
        Timber.w(exception, "Unable to lazily load collection translations")
      }
    }
  }

  private fun showCollectionTitle(
    collection: AyahCollection,
    groupCount: Int,
    ayahCount: Int
  ) {
    supportActionBar?.title = collection.name
    supportActionBar?.subtitle = if (ayahCount > 0) {
      val entriesPart = resources.getQuantityString(
        R.plurals.collection_entry_count,
        groupCount,
        groupCount
      )
      val ayahsPart = resources.getQuantityString(
        R.plurals.collection_ayah_count,
        ayahCount,
        ayahCount
      )
      "$entriesPart · $ayahsPart"
    } else {
      getString(R.string.collection_reading)
    }
  }

  private fun copyAyah(result: AyahSearchResult) {
    val suraName = quranDisplayData.getSuraName(this, result.sura, false)
    val reference = "$suraName ${result.sura}:${result.ayah}"
    val body = buildString {
      append(result.arabicText)
      if (showTranslation && !result.translation.isNullOrBlank()) {
        append("\n\n")
        append(result.translationSpanned ?: AyahSearchAdapter.parseTranslationHtml(result.translation))
      }
      append("\n— ")
      append(reference)
    }
    val clipboard = getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText(reference, body))
    Toast.makeText(this, ShareR.string.ayah_copied_popup, Toast.LENGTH_SHORT).show()
  }

  private fun collectAyahIds(entries: List<AyahCollectionEntry>): LinkedHashMap<Int, Int> {
    val ids = LinkedHashMap<Int, Int>()
    entries.forEachIndexed { entryIndex, entry ->
      if (entry.startSura == entry.endSura) {
        if (entry.startAyah > entry.endAyah) {
          return@forEachIndexed
        }
        for (ayah in entry.startAyah..entry.endAyah) {
          ids.putIfAbsent(quranInfo.getAyahId(entry.startSura, ayah), entryIndex)
        }
      } else {
        for (ayah in entry.startAyah..quranInfo.getNumberOfAyahs(entry.startSura)) {
          ids.putIfAbsent(quranInfo.getAyahId(entry.startSura, ayah), entryIndex)
        }
        for (sura in entry.startSura + 1 until entry.endSura) {
          for (ayah in 1..quranInfo.getNumberOfAyahs(sura)) {
            ids.putIfAbsent(quranInfo.getAyahId(sura, ayah), entryIndex)
          }
        }
        for (ayah in 1..entry.endAyah) {
          ids.putIfAbsent(quranInfo.getAyahId(entry.endSura, ayah), entryIndex)
        }
      }
    }
    return ids
  }

  private data class CollectionReadingData(
    val collection: AyahCollection,
    val ids: List<Int>,
    val results: List<AyahSearchResult>,
    val groupHeaders: Map<Int, AyahGroupHeader>,
    val orderedGroups: List<AyahGroupHeader>,
    val orderedEntries: List<AyahCollectionEntry>,
    val entryByFirstAyahId: Map<Int, AyahCollectionEntry>,
    val translationsLoaded: Boolean
  )

  private fun openResultOrEntry(result: AyahSearchResult) {
    if (continuousAyahs) {
      openEntryRange(result)
    } else {
      openAyah(result)
    }
  }

  private fun openEntryRange(result: AyahSearchResult) {
    if (!canOpenReaderDirectly()) {
      startActivity(Intent(this, QuranDataActivity::class.java))
      finish()
      return
    }
    val entry = entryByFirstAyahId[result.ayahId]
    if (entry != null) {
      quranNavigator.jumpTo(entry.start, entry.end, showTranslation = false)
    } else {
      quranNavigator.jumpTo(SuraAyah(result.sura, result.ayah), showTranslation = false)
    }
  }

  private fun openAyah(result: AyahSearchResult) {
    if (canOpenReaderDirectly()) {
      quranNavigator.jumpTo(SuraAyah(result.sura, result.ayah), showTranslation = false)
    } else {
      startActivity(Intent(this, QuranDataActivity::class.java))
      finish()
    }
  }

  private fun canOpenReaderDirectly(): Boolean {
    return quranSettings.haveMigratedLegacyBookmarksToMobileSync() &&
      readerReadinessTracker.isReady(quranSettings.pageType)
  }

  private fun dp(value: Int): Int {
    return (value * resources.displayMetrics.density).toInt()
  }

  companion object {
    private const val EXTRA_COLLECTION_ID = "collection_id"
    private const val MIN_TEXT_SIZE_SP = 18
    private const val MAX_TEXT_SIZE_SP = 36

    fun intent(context: Context, collectionId: Long): Intent {
      return Intent(context, CollectionReadingActivity::class.java)
        .putExtra(EXTRA_COLLECTION_ID, collectionId)
    }
  }
}
