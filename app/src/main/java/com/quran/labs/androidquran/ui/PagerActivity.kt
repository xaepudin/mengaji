package com.quran.labs.androidquran.ui

import android.Manifest

import android.content.DialogInterface
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.TypedValue
import android.preference.PreferenceManager
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.Toolbar
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager.widget.NonRestoringViewPager
import androidx.viewpager.widget.ViewPager
import androidx.viewpager.widget.ViewPager.OnPageChangeListener
import androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.quran.data.core.QuranInfo
import com.quran.data.dao.BookmarksDao
import com.quran.data.model.Page
import com.quran.data.model.SuraAyah
import com.quran.data.model.bookmark.ReadingBookmarkTarget
import com.quran.data.model.selection.AyahSelection
import com.quran.data.model.selection.SelectionIndicator
import com.quran.data.model.selection.endSuraAyah
import com.quran.data.model.selection.selectionIndicator
import com.quran.data.model.selection.startSuraAyah
import com.quran.data.model.selection.withXScroll
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.HelpActivity
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranPreferenceActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ayahsearch.AyahSearchActivity
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.labs.androidquran.common.audio.model.QariItem.Companion.fromQari
import com.quran.labs.androidquran.common.audio.model.playback.AudioRequest
import com.quran.labs.androidquran.common.audio.repository.AudioStatusRepository
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.view.DraggableMiniBarLayout
import com.quran.labs.androidquran.data.HafizModeType
import com.quran.labs.androidquran.data.HafizPageAction
import com.quran.labs.androidquran.data.QuranDataProvider
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.di.component.activity.PagerActivityComponent
import com.quran.labs.androidquran.feature.reading.bridge.AudioStatusRepositoryBridge
import com.quran.labs.androidquran.feature.reading.bridge.DownloadBridge
import com.quran.labs.androidquran.feature.reading.bridge.ReadingEventPresenterBridge
import com.quran.labs.androidquran.feature.reading.presenter.AudioPresenter
import com.quran.labs.androidquran.feature.reading.presenter.AudioPresenterScreen
import com.quran.labs.androidquran.feature.reading.presenter.ReadingBookmarkChange
import com.quran.labs.androidquran.feature.reading.presenter.ReadingBookmarkPresenter
import com.quran.labs.androidquran.feature.reading.presenter.RecentPagePresenter
import com.quran.labs.androidquran.feature.reading.presenter.recitation.PagerActivityRecitationPresenter
import com.quran.labs.androidquran.presenter.data.QuranEventLogger
import com.quran.labs.androidquran.presenter.translationlist.TranslationListPresenter
import com.quran.labs.androidquran.service.AudioService
import com.quran.labs.androidquran.service.QuranDownloadService
import com.quran.labs.androidquran.service.util.PermissionUtil.buildPostPermissionDialog
import com.quran.labs.androidquran.service.util.PermissionUtil.canRequestPostNotificationPermission
import com.quran.labs.androidquran.service.util.PermissionUtil.havePostNotificationPermission
import com.quran.labs.androidquran.service.util.ServiceIntentHelper.getDownloadIntent
import com.quran.labs.androidquran.ui.fragment.AddTagDialog
import com.quran.labs.androidquran.ui.fragment.JumpFragment
import com.quran.labs.androidquran.ui.fragment.TabletFragment
import com.quran.labs.androidquran.ui.fragment.TagBookmarkDialog.OnBookmarkTagsUpdateListener
import com.quran.labs.androidquran.ui.fragment.TranslationFragment
import com.quran.labs.androidquran.ui.helpers.AyahSelectedListener
import com.quran.labs.androidquran.ui.helpers.AyahTracker
import com.quran.labs.androidquran.ui.helpers.JumpDestination
import com.quran.labs.androidquran.ui.helpers.QuranDisplayHelper
import com.quran.labs.androidquran.model.collection.UnifiedCollectionMigrator
import com.quran.labs.androidquran.ayahsearch.LafziSearchRepository
import com.quran.labs.androidquran.khatam.KhatamPlanRepository
import com.quran.labs.androidquran.mutashabihat.MutashabihatRepository
import com.quran.labs.androidquran.ui.collection.collectionRangeLabel
import com.quran.labs.androidquran.ui.hafiz.HafizOptionsSheetWrapper
import com.quran.labs.androidquran.ui.hafiz.AddHifzEntrySheetWrapper
import com.quran.labs.androidquran.ui.hafiz.HifzPageReviewSheetWrapper
import com.quran.labs.androidquran.ui.mutashabihat.MutashabihatSheetWrapper
import com.quran.labs.androidquran.ui.notes.AyahNoteSheetWrapper
import com.quran.labs.androidquran.ui.notes.AyahNotesActivity
import com.quran.mobile.collection.AyahNoteDao
import com.quran.mobile.collection.model.HifzTargetType
import com.quran.labs.androidquran.view.HafizPageProgress
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.ui.helpers.QuranPage
import com.quran.labs.androidquran.ui.helpers.QuranPageAdapter
import com.quran.labs.androidquran.ui.helpers.SlidingPagerAdapter
import com.quran.labs.androidquran.ui.listener.AudioBarListener
import com.quran.labs.androidquran.ui.readingbookmark.createReadingBookmarkToastView
import com.quran.labs.androidquran.ui.util.ToastCompat.makeText
import com.quran.labs.androidquran.ui.util.TranslationsSpinnerAdapter
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.OrientationLockUtils
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranScreenInfo
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.QuranUtils
import com.quran.labs.androidquran.view.IconPageIndicator
import com.quran.labs.androidquran.view.QuranSpinner
import com.quran.labs.androidquran.view.SlidingUpPanelLayout
import com.quran.mobile.common.download.DownloadInfoStreams
import com.quran.mobile.di.AyahActionFragmentProvider
import com.quran.mobile.di.QuranReadingActivityComponent
import com.quran.mobile.di.QuranReadingActivityComponentProvider
import com.quran.mobile.di.QuranReadingPageComponent
import com.quran.mobile.di.QuranReadingPageComponentProvider
import com.quran.mobile.feature.audiobar.AudioBarInjector
import com.quran.mobile.feature.audiobar.AudioBarWrapper
import com.quran.mobile.feature.audiobar.presenter.AudioBarEventRepository
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.feature.ayahbookmark.AyahBookmarkWrapper
import com.quran.mobile.feature.ayahbookmark.state.AyahCollectionChoice
import com.quran.mobile.feature.ayahbookmark.di.AyahBookmarkWrapperInjector
import com.quran.mobile.feature.ayahbookmark.readingbookmark.ReadingBookmarkSheetWrapper
import com.quran.mobile.feature.ayahbookmark.readingbookmark.di.ReadingBookmarkSheetWrapperInjector
import com.quran.mobile.feature.ayahmenu.AyahMenuAction
import com.quran.mobile.feature.ayahmenu.AyahMenuWrapper
import com.quran.mobile.feature.pagetheme.PageThemeSheetWrapper
import com.quran.mobile.feature.qarilist.QariListWrapper
import com.quran.mobile.feature.qarilist.di.QariListWrapperInjector
import com.quran.mobile.feature.share.AyahShareText
import com.quran.mobile.feature.share.AyahSharer
import com.quran.mobile.feature.share.R as ShareR
import com.quran.mobile.translation.model.LocalTranslation
import com.quran.mobile.translation.verse.QuranAyahInfo
import com.quran.page.common.data.QuranNaming
import com.quran.page.common.factory.PageViewFactoryProvider
import com.quran.reading.common.LineHifzCommand
import com.quran.reading.common.LineHifzConfig
import com.quran.reading.common.ReadingEventPresenter
import dev.zacsweers.metro.Inject
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.disposables.CompositeDisposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.lang.ref.WeakReference
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Activity that displays the Quran (in Arabic or translation mode).
 *
 *
 * Essentially, this activity consists of a [ViewPager] of Quran pages (using [ ]).
 * [AudioService] is used to handle playing audio, and this is synced with
 * the display of the Quran.
 */
class PagerActivity : AppCompatActivity(), AudioBarListener, OnBookmarkTagsUpdateListener,
  AyahSelectedListener, JumpDestination, QuranReadingActivityComponentProvider,
  QuranReadingPageComponentProvider, QariListWrapperInjector,
  AudioBarInjector, AyahBookmarkWrapperInjector, ReadingBookmarkSheetWrapperInjector,
  ActivityCompat.OnRequestPermissionsResultCallback, AudioPresenterScreen,
  ReadingBookmarkPresenter.Screen {
  private var lastPopupTime: Long = 0
  private var isActionBarHidden = true
  private var shouldReconnect = false
  private var showingTranslation = false
  private var needsPermissionToDownloadOver3g = true
  private var promptDialog: AlertDialog? = null
  private var isDualPages = false
  private var hafizActionView: ImageButton? = null
  private var hafizMiniBar: View? = null
  private var hafizMiniProgress: TextView? = null
  private var hafizMiniCollapseToggle: ImageButton? = null
  private var hafizMiniActionsGroup: View? = null
  private var hafizMiniHideAll: ImageButton? = null
  private var hafizMiniFirstWordContainer: View? = null
  private var hafizMiniFirstWordIcon: ImageView? = null
  private var hafizMiniFirstWordBadge: TextView? = null
  private var hafizMiniRevealAll: ImageButton? = null
  private var hafizMiniLogReview: ImageButton? = null
  private var hafizMiniCollapsed: Boolean = false
  private var showAudioBarInHifz: Boolean = false
  private var lastHafizProgress: HafizPageProgress? = null
  private var hafizBottomInsetPx: Int = 0
  private var hafizTopInsetPx: Int = 0
  private var isUpdatingHafizSettings = false
  private var promptedForExtraDownload = false
  private var isFoldableDeviceOpenAndVertical = false

  private var bookmarksMenuItem: MenuItem? = null
  private var isCurrentPageReadingBookmarked = false
  private var readingBookmarkToastView: View? = null

  private var translationNames: Array<String> = emptyArray()
  private var translations: List<LocalTranslation>? = null
  private var activeTranslationsFilesNames: Set<String?>? = null
  private var translationsSpinnerAdapter: TranslationsSpinnerAdapter? = null

  private lateinit var audioStatusBar: AudioBarWrapper
  private lateinit var viewPager: ViewPager
  private val themePreferencesListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
    if (key in PAGE_COLOR_PREFERENCES) {
      refreshQuranPages()
    } else if (key in HAFIZ_PREFERENCES && !isUpdatingHafizSettings) {
      refreshQuranPages()
      updateHafizActionIcon()
      updateHafizMiniBar()
      bindCurrentPageHafizProgress()
    }
  }
  private lateinit var pagerAdapter: QuranPageAdapter
  private lateinit var slidingPanel: SlidingUpPanelLayout
  private lateinit var slidingPager: ViewPager
  private lateinit var slidingPagerAdapter: SlidingPagerAdapter
  private lateinit var translationsSpinner: QuranSpinner
  private lateinit var overlay: FrameLayout
  private lateinit var toolBarArea: View

  private var requestPermissionLauncher: ActivityResultLauncher<String>? = null

  private var isSplitScreen = false

  private lateinit var onClearAyahModeBackCallback: OnBackPressedCallback
  private lateinit var onShowingTranslationBackCallback: OnBackPressedCallback
  private lateinit var onEndSessionBackCallback: OnBackPressedCallback

  private var lastSelectedTranslationAyah: QuranAyahInfo? = null

  @Inject lateinit var quranNavigator: QuranNavigator

  @Inject lateinit var bookmarksDao: BookmarksDao
  @Inject lateinit var collectionDao: AyahCollectionDao
  @Inject lateinit var hifzEntryDao: HifzEntryDao
  @Inject lateinit var ayahNoteDao: AyahNoteDao
  @Inject lateinit var lafziSearchRepository: LafziSearchRepository
  @Inject lateinit var mutashabihatRepository: MutashabihatRepository
  @Inject lateinit var khatamPlanRepository: KhatamPlanRepository
  private var khatamDwellJob: kotlinx.coroutines.Job? = null
  private var lastKhatamVisitedPage: Int? = null
  private var isKhatamSession = false
  @Inject lateinit var unifiedCollectionMigrator: UnifiedCollectionMigrator
  @Inject lateinit var recentPagePresenter: RecentPagePresenter
  @Inject lateinit var readingBookmarkPresenter: ReadingBookmarkPresenter
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var quranNaming: QuranNaming
  @Inject lateinit var quranScreenInfo: QuranScreenInfo
  @Inject lateinit var ayahSharer: AyahSharer
  @Inject lateinit var audioUtils: AudioUtils
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranFileUtils: QuranFileUtils
  @Inject lateinit var audioPresenter: AudioPresenter
  @Inject lateinit var quranEventLogger: QuranEventLogger
  @Inject lateinit var audioStatusRepository: AudioStatusRepository
  @Inject lateinit var readingEventPresenter: ReadingEventPresenter
  @Inject lateinit var pageProviderFactoryProvider: PageViewFactoryProvider
  @Inject lateinit var additionalAyahPanels: Set<@JvmSuppressWildcards AyahActionFragmentProvider>
  @Inject lateinit var pagerActivityRecitationPresenter: PagerActivityRecitationPresenter
  @Inject lateinit var translationListPresenter: TranslationListPresenter
  @Inject lateinit var audioBarEventRepository: AudioBarEventRepository
  @Inject lateinit var downloadInfoStreams: DownloadInfoStreams
  @Inject lateinit var qariManager: CurrentQariManager
  @Inject lateinit var downloadBridge: DownloadBridge

  private lateinit var audioStatusRepositoryBridge: AudioStatusRepositoryBridge
  private lateinit var readingEventPresenterBridge: ReadingEventPresenterBridge
  private lateinit var windowInsetsController: WindowInsetsControllerCompat

  private var translationJob: Job? = null
  private lateinit var compositeDisposable: CompositeDisposable
  private val foregroundDisposable = CompositeDisposable()
  private val scope = MainScope()

  val pagerActivityComponent: PagerActivityComponent by lazy {
    (application as QuranApplication)
      .applicationComponent
      .activityComponentFactory()
      .generate(this)
      .pagerActivityComponentFactory()
      .generate(this)
  }

  private val handler = PagerHandler(this)

  private class PagerHandler(activity: PagerActivity) : Handler(Looper.getMainLooper()) {
    private val activity = WeakReference(activity)

    override fun handleMessage(msg: Message) {
      val activity = activity.get()
      if (activity != null) {
        if (msg.what == MSG_HIDE_ACTIONBAR) {
          activity.toggleActionBarVisibility(false)
        } else {
          super.handleMessage(msg)
        }
      }
    }
  }

  public override fun onCreate(savedInstanceState: Bundle?) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    super.onCreate(savedInstanceState)

    // field injection
    pagerActivityComponent.inject(this)

    if (savedInstanceState == null) {
      applyHifzIntentState(intent)
    }

    isFoldableDeviceOpenAndVertical =
      savedInstanceState?.getBoolean(LAST_FOLDING_STATE, isFoldableDeviceOpenAndVertical)
        ?: isFoldableDeviceOpenAndVertical

    lifecycleScope.launch {
      lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        WindowInfoTracker.getOrCreate(this@PagerActivity)
          .windowLayoutInfo(this@PagerActivity)
          .map { it.displayFeatures }
          .collectLatest {
            val foldingFeatures = it.filterIsInstance<FoldingFeature>().firstOrNull()
            if (foldingFeatures != null) {
              val localState =
                foldingFeatures.orientation == FoldingFeature.Orientation.VERTICAL &&
                    (foldingFeatures.state == FoldingFeature.State.FLAT || foldingFeatures.state == FoldingFeature.State.HALF_OPENED)
              if (isFoldableDeviceOpenAndVertical != localState) {
                isFoldableDeviceOpenAndVertical = localState
                updateDualPageMode()
              }
            } else if (isFoldableDeviceOpenAndVertical) {
              // this else case suggests that the device is not open and vertical, otherwise
              // we'd have some information given via the folding features.
              isFoldableDeviceOpenAndVertical = false
              updateDualPageMode()
            }
          }
      }
    }

    setContentView(R.layout.quran_page_activity_slider)

    val lightStatusBar = resources.getBoolean(R.bool.light_navigation_bar)
    windowInsetsController = WindowInsetsControllerCompat(
      window, findViewById<ViewGroup>(R.id.sliding_panel)
    ).apply {
      isAppearanceLightStatusBars = lightStatusBar
      isAppearanceLightNavigationBars = lightStatusBar
    }
    registerBackPressedCallbacks()
    initialize(savedInstanceState)
    requestPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean? ->
        audioPresenter.onPostNotificationsPermissionResponse(
          isGranted!!
        )
      }

    // read the list of translations
    requestTranslationsList()

    downloadBridge.subscribeToDownloads {
      onDownloadSuccess()
    }

  }

  private fun updateDualPageMode() {
    val lastIsDualPages = isDualPages
    val nextIsDualPages = QuranUtils.isDualPages(this, quranScreenInfo, isFoldableDeviceOpenAndVertical)
    if (lastIsDualPages != nextIsDualPages) {
      // due to the conversion after setting the adapter, we need this page to be
      // the page _before_ we switched from dual to single or vice versa. otherwise,
      // we end up double-converting the page.
      //
      // might be worth trying later to undo this and just remove the conversion below.
      val page = currentPage
      readingEventPresenterBridge.clearMenuForSelection()
      isDualPages = nextIsDualPages

      pagerAdapter = QuranPageAdapter(
        supportFragmentManager,
        isDualPages,
        showingTranslation,
        quranInfo,
        isSplitScreen,
        pageProviderFactoryProvider.providePageViewFactory(quranSettings.pageType)
      )
      viewPager.adapter = pagerAdapter
      // when going from two page per screen to one or vice versa, we adjust the page number,
      // such that the first page is always selected.
      val curPage = if (isDualPageVisible) {
        quranInfo.mapSinglePageToDualPage(page)
      } else {
        quranInfo.mapDualPageToSinglePage(page)
      }

      val pageIndex = quranInfo.getPositionFromPage(curPage, isDualPageVisible)
      viewPager.setCurrentItem(pageIndex)
    }
  }

  private fun initialize(savedInstanceState: Bundle?) {
    var shouldAdjustPageNumber = false
    isDualPages = QuranUtils.isDualPages(this, quranScreenInfo, isFoldableDeviceOpenAndVertical)
    isSplitScreen = quranSettings.isQuranSplitWithTranslation
    audioStatusRepositoryBridge = AudioStatusRepositoryBridge(
      audioStatusRepository,
      audioBarEventRepository,
      { suraAyah: SuraAyah? ->
        onAudioPlaybackAyahChanged(suraAyah)
      },
      this,
      pagerActivityRecitationPresenter
    )
    readingEventPresenterBridge = ReadingEventPresenterBridge(
      readingEventPresenter,
      {
        onPageClicked()
      },
      handleSelection = { ayahSelection: AyahSelection ->
        onAyahSelectionChanged(ayahSelection)
      }
    )

    // remove the window background to avoid overdraw. note that, per Romain's blog, this is
    // acceptable (as long as we don't set the background color to null in the theme, since
    // that is used to generate preview windows).
    window.setBackgroundDrawable(null)

    var page = -1
    isActionBarHidden = true
    if (savedInstanceState != null) {
      Timber.d("non-null saved instance state!")
      page = savedInstanceState.getInt(LAST_READ_PAGE, -1)
      recentPagePresenter.restoreSessionId(savedInstanceState.getString(LAST_READING_SESSION_ID))
      showingTranslation = savedInstanceState
        .getBoolean(LAST_READING_MODE_IS_TRANSLATION, false)
      if (savedInstanceState.containsKey(LAST_ACTIONBAR_STATE)) {
        isActionBarHidden = !savedInstanceState.getBoolean(LAST_ACTIONBAR_STATE)
      }
      val lastWasDualPages = savedInstanceState.getBoolean(LAST_WAS_DUAL_PAGES, isDualPages)
      shouldAdjustPageNumber = (lastWasDualPages != isDualPages)
    } else {
      val intent = intent
      val extras = intent.extras
      if (extras != null) {
        page = extras.getInt("page", Constants.PAGES_FIRST)
        showingTranslation =
          extras.getBoolean(EXTRA_JUMP_TO_TRANSLATION, showingTranslation)
        val highlightedSura = extras.getInt(EXTRA_HIGHLIGHT_SURA, -1)
        val highlightedAyah = extras.getInt(EXTRA_HIGHLIGHT_AYAH, -1)
        val highlightedEndSura = extras.getInt(EXTRA_HIGHLIGHT_END_SURA, highlightedSura)
        val highlightedEndAyah = extras.getInt(EXTRA_HIGHLIGHT_END_AYAH, -1)

        if (highlightedSura > -1 && highlightedAyah > -1) {
          if (highlightedEndAyah > -1) {
            readingEventPresenterBridge.setMultiAyahSelection(
              highlightedSura,
              highlightedAyah,
              if (highlightedEndSura > 0) highlightedEndSura else highlightedSura,
              highlightedEndAyah,
              true
            )
          } else {
            readingEventPresenterBridge.setSelection(
              highlightedSura,
              highlightedAyah,
              true
            )
          }
        }
      }
    }
    onShowingTranslationBackCallback.isEnabled = showingTranslation
    isKhatamSession = savedInstanceState?.getBoolean(LAST_KHATAM_SESSION, false)
      ?: (intent?.getBooleanExtra(EXTRA_KHATAM_SESSION, false) == true)

    compositeDisposable = CompositeDisposable()

    audioStatusBar = findViewById(R.id.audio_area)
    setupHafizMiniBar()

    toolBarArea = findViewById(R.id.toolbar_area)
    translationsSpinner = findViewById(R.id.spinner)
    overlay = findViewById(R.id.overlay)

    ViewCompat.setOnApplyWindowInsetsListener(toolBarArea) { view, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.statusBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.navigationBars()
      )
      view.updatePadding(insets.left, insets.top, insets.right, 0)
      windowInsets
    }

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)

    supportActionBar?.setDisplayShowHomeEnabled(true)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    initAyahActionPanel()

    if (showingTranslation && translationNames.isNotEmpty()) {
      updateActionBarSpinner()
    } else {
      updateActionBarTitle(page)
    }

    lastPopupTime = System.currentTimeMillis()
    pagerAdapter = QuranPageAdapter(
      supportFragmentManager,
      isDualPages,
      showingTranslation,
      quranInfo,
      isSplitScreen,
      pageProviderFactoryProvider.providePageViewFactory(quranSettings.pageType)
    )
    findViewById<AyahMenuWrapper>(R.id.ayah_menu).bind(this, BuildConfig.FLAVOR != "qaloon", ::onAyahMenuAction)

    val nonRestoringViewPager = findViewById<NonRestoringViewPager>(R.id.quran_pager)
    nonRestoringViewPager.setIsDualPagesInLandscape(
      QuranUtils.isDualPagesInLandscape(this, quranScreenInfo)
    )

    viewPager = nonRestoringViewPager
    viewPager.setAdapter(pagerAdapter)

    val onPageChangeListener: OnPageChangeListener = object : OnPageChangeListener {
      override fun onPageScrollStateChanged(state: Int) {
      }

      override fun onPageScrolled(
        position: Int,
        positionOffset: Float,
        positionOffsetPixels: Int
      ) {
        val currentSelection = readingEventPresenter.currentAyahSelection()
        val selectionIndicator =
          currentSelection.selectionIndicator()
        val suraAyah = currentSelection.startSuraAyah()
        if (selectionIndicator !== SelectionIndicator.None && selectionIndicator !== SelectionIndicator.ScrollOnly && suraAyah != null) {
          val startPage = quranInfo.getPageFromSuraAyah(suraAyah.sura, suraAyah.ayah)
          val barPos = quranInfo.getPositionFromPage(startPage, isDualPageVisible)
          if (abs(barPos - position) <= 1) {
            val offset = (barPos - position) * viewPager.width - positionOffsetPixels
            readingEventPresenterBridge.withSelectionIndicator(selectionIndicator.withXScroll(offset.toFloat()))
          } else {
            readingEventPresenterBridge.clearSelectedAyah()
          }
        }
      }

      override fun onPageSelected(position: Int) {
        Timber.d("onPageSelected(): %d", position)
        val page = quranInfo.getPageFromPosition(position, isDualPageVisible)

        if (quranSettings.shouldDisplayMarkerPopup()) {
          lastPopupTime = QuranDisplayHelper.displayMarkerPopup(
            this@PagerActivity, quranInfo, page, isDualPageVisible, lastPopupTime
          )
        }

        if (!showingTranslation) {
          updateActionBarTitle(page)
        } else {
          refreshActionBarSpinner()
        }
        bindCurrentPageHafizProgress()
        scheduleKhatamPageRead(page)

        // If we're more than 1 page away from ayah selection end ayah mode
        val suraAyah: SuraAyah? = selectionStart
        if (suraAyah != null) {
          val startPage = quranInfo.getPageFromSuraAyah(suraAyah.sura, suraAyah.ayah)
          val ayahPos = quranInfo.getPositionFromPage(startPage, isDualPageVisible)
          if (abs((ayahPos - position).toDouble()) > 1) {
            endAyahMode()
          }
        }
      }
    }
    viewPager.addOnPageChangeListener(onPageChangeListener)

    setUiVisibilityListener()
    updateAudioBarVisibility()
    toggleActionBarVisibility(true)

    if (shouldAdjustPageNumber) {
      // when going from two page per screen to one or vice versa, we adjust the page number,
      // such that the first page is always selected.
      val curPage = if (isDualPageVisible) {
        quranInfo.mapSinglePageToDualPage(page)
      } else {
        quranInfo.mapDualPageToSinglePage(page)
      }
      page = curPage
    }

    val pageIndex = quranInfo.getPositionFromPage(page, isDualPageVisible)
    viewPager.setCurrentItem(pageIndex)
    if (page == 0) {
      onPageChangeListener.onPageSelected(0)
    }

    // just got created, need to reconnect to service
    shouldReconnect = true

    // enforce orientation lock
    if (quranSettings.isLockOrientation &&
      OrientationLockUtils.isOrientationLockSupported(resources.configuration)
    ) {
      val current = resources.configuration.orientation
      if (quranSettings.isLandscapeOrientation) {
        if (current == Configuration.ORIENTATION_PORTRAIT) {
          requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
          return
        }
      } else if (current == Configuration.ORIENTATION_LANDSCAPE) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        return
      }
    }

    quranEventLogger.logAnalytics(isDualPages, showingTranslation, isSplitScreen)

    // Setup recitation (if enabled)
    pagerActivityRecitationPresenter.bind(
      this, PagerActivityRecitationPresenter.Bridge(
        { isDualPageVisible },
        { currentPage },
        { ayah: SuraAyah -> ensurePage(ayah.sura, ayah.ayah) },
        { sliderPage: Int -> showSlider(slidingPagerAdapter.getPagePosition(sliderPage)) }
      ))
  }

  private fun registerBackPressedCallbacks() {
    val isSessionEnabled = false
    onEndSessionBackCallback = object : OnBackPressedCallback(isSessionEnabled) {
      override fun handleOnBackPressed() {
        onSessionEnd()
      }
    }
    onBackPressedDispatcher.addCallback(this, onEndSessionBackCallback)

    onShowingTranslationBackCallback = object : OnBackPressedCallback(showingTranslation) {
      override fun handleOnBackPressed() {
        switchToQuran()
      }
    }
    onBackPressedDispatcher.addCallback(this, onShowingTranslationBackCallback)

    onClearAyahModeBackCallback = object : OnBackPressedCallback(selectionStart != null) {
      override fun handleOnBackPressed() {
        endAyahMode()
      }
    }
    onBackPressedDispatcher.addCallback(this, onClearAyahModeBackCallback)
  }

  override fun onRequestPermissionsResult(
    requestCode: Int, permissions: Array<String>, grantResults: IntArray
  ) {
    pagerActivityRecitationPresenter.onPermissionsResult(requestCode, grantResults)
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
  }

  private val isDualPageVisible: Boolean
    get() = isDualPages && !(isSplitScreen && showingTranslation)

  private fun shouldUpdatePageNumber(): Boolean {
    return isDualPages && isSplitScreen
  }

  private val currentPageFlow: Flow<Int> =
    callbackFlow {
      val pageChangedListener: OnPageChangeListener =
        object : SimpleOnPageChangeListener() {
          override fun onPageSelected(position: Int) {
            val page = quranInfo.getPageFromPosition(position, isDualPageVisible)
            trySend(page)
          }
        }
      viewPager.addOnPageChangeListener(pageChangedListener)
      awaitClose { viewPager.removeOnPageChangeListener(pageChangedListener) }
    }
      .onStart { emit(currentPage) }
      .buffer(onBufferOverflow = BufferOverflow.DROP_OLDEST)
      .shareIn(scope, SharingStarted.Eagerly, 1)

  private fun initAyahActionPanel() {
    slidingPanel = findViewById(R.id.sliding_panel)
    val slidingLayout =
      slidingPanel.findViewById<ViewGroup>(R.id.sliding_layout)
    slidingPager = slidingPanel
      .findViewById(R.id.sliding_layout_pager)
    val slidingPageIndicator =
      slidingPanel
        .findViewById<IconPageIndicator>(R.id.sliding_pager_indicator)

    // Find close button and set listener
    val closeButton = slidingPanel
      .findViewById<View>(R.id.sliding_menu_close)
    closeButton.setOnClickListener { v: View? -> endAyahMode() }

    // Create and set fragment pager adapter
    slidingPagerAdapter = SlidingPagerAdapter(
      supportFragmentManager,
      QuranUtils.isRtl(),
      additionalAyahPanels
    )
    slidingPager.setAdapter(slidingPagerAdapter)

    // Attach the view pager to the action bar
    slidingPageIndicator.setViewPager(slidingPager)

    // Set sliding layout parameters
    val displayHeight = resources.displayMetrics.heightPixels
    slidingLayout.layoutParams.height = (displayHeight * PANEL_MAX_HEIGHT).toInt()
    slidingPanel.setEnableDragViewTouchEvents(true)
    slidingPanel.setPanelSlideListener(SlidingPanelListener())
    slidingLayout.visibility = View.GONE

    // When clicking any menu items, expand the panel
    slidingPageIndicator.setOnClickListener { v: View? ->
      if (!slidingPanel.isExpanded) {
        slidingPanel.expandPane()
      }
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      handler.sendEmptyMessageDelayed(MSG_HIDE_ACTIONBAR, DEFAULT_HIDE_AFTER_TIME)
    } else {
      handler.removeMessages(MSG_HIDE_ACTIONBAR)
    }
  }

  private fun onPageClicked() {
    toggleActionBar()
  }

  private fun onAudioPlaybackAyahChanged(suraAyah: SuraAyah?) {
    if (suraAyah != null) {
      // continue to snap back to the page when the playback ayah changes
      ensurePage(suraAyah.sura, suraAyah.ayah)
    }
  }

  private fun onAyahSelectionChanged(ayahSelection: AyahSelection) {
    val haveSelection = ayahSelection !== AyahSelection.None
    val currentSelection = ayahSelection.selectionIndicator()
    if (currentSelection is SelectionIndicator.None && haveSelection) {
      viewPager.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    if (haveSelection) {
      updateSelectedTranslationAyah(ayahSelection.startSuraAyah())
      onClearAyahModeBackCallback.isEnabled = selectionStart != null
    } else {
      endAyahMode()
      onClearAyahModeBackCallback.isEnabled = false
    }
  }

  private fun setUiVisibility(isVisible: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      setUiVisibilityR(isVisible)
    } else {
      setUiVisibilityKitKat(isVisible)
    }
  }

  private fun shouldKeepNavigationBarVisible(): Boolean {
    return if (quranSettings.isHafizModeEnabled && !showingTranslation) {
      quranSettings.isHafizKeepNavigationBarVisible
    } else {
      quranSettings.isKeepNavigationBarVisible()
    }
  }

  private fun setUiVisibilityR(isVisible: Boolean) {
    if (isVisible) {
      windowInsetsController.show(
        WindowInsetsCompat.Type.statusBars() or
            WindowInsetsCompat.Type.navigationBars()
      )
    } else {
      if (shouldKeepNavigationBarVisible()) {
        // Hide the status bar but leave the system navigation bar in place.
        windowInsetsController.hide(WindowInsetsCompat.Type.statusBars())
        windowInsetsController.show(WindowInsetsCompat.Type.navigationBars())
      } else {
        windowInsetsController.hide(
          WindowInsetsCompat.Type.statusBars() or
              WindowInsetsCompat.Type.navigationBars()
        )
      }
      windowInsetsController.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode) {
      animateToolBar(isVisible)
    }
  }

  private fun setUiVisibilityKitKat(isVisible: Boolean) {
    var flags = (View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
    if (!isVisible) {
      flags = flags or (View.SYSTEM_UI_FLAG_LOW_PROFILE
          or View.SYSTEM_UI_FLAG_FULLSCREEN)
      if (!shouldKeepNavigationBarVisible()) {
        flags = flags or (View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE)
      }
    }
    viewPager.systemUiVisibility = flags

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode) {
      animateToolBar(isVisible)
    }
  }

  private fun setUiVisibilityListener() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
        val isStatusBarVisible = insets.isVisible(WindowInsetsCompat.Type.statusBars())
        // on devices with "hide full screen indicator" or "hide the bottom bar,"
        // this always returns false, which causes the touches to not work.
        val isNavigationBarVisible = insets.isVisible(WindowInsetsCompat.Type.navigationBars())

        // as a fix for the aforementioned point, make either one's visibility suggest
        // visibility (instead of requiring both to agree).
        val isVisible = if (shouldKeepNavigationBarVisible()) {
          // The navigation bar is intentionally always present in this mode, so only the
          // status bar should drive the auto-hiding reader toolbar.
          isStatusBarVisible
        } else {
          isStatusBarVisible || isNavigationBarVisible
        }

        animateToolBar(isVisible)
        insets
      }
    } else {
      viewPager.setOnSystemUiVisibilityChangeListener { flags: Int ->
        val visible = (flags and View.SYSTEM_UI_FLAG_FULLSCREEN) == 0
        animateToolBar(visible)
      }
    }
  }

  private fun clearUiVisibilityListener() {
    viewPager.setOnSystemUiVisibilityChangeListener(null)
  }

  private fun animateToolBar(visible: Boolean) {
    isActionBarHidden = !visible

    // animate toolbar
    toolBarArea.animate()
      .translationY((if (visible) 0 else -toolBarArea.height).toFloat())
      .setDuration(250)
      .start()

    // and audio bar (keep audio bar pinned visible if user explicitly turned it on in Hifz mode)
    val keepAudioVisible = visible || isAudioBarPinnedInHifz()
    audioStatusBar.animate()
      .translationY((if (keepAudioVisible) 0 else audioStatusBar.height).toFloat())
      .setDuration(250)
      .start()

    updateHafizMiniBarPosition(animated = true)
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
    val navigate = (audioStatusRepositoryBridge.audioRequest() == null
        && quranSettings.navigateWithVolumeKeys())
    if (navigate && keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
      viewPager.currentItem -= 1
      return true
    } else if (navigate && keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
      viewPager.currentItem += 1
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
    return (((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
        keyCode == KeyEvent.KEYCODE_VOLUME_UP) && (
        audioStatusRepositoryBridge.audioRequest() == null) &&
        PreferenceManager.getDefaultSharedPreferences(this)
          .getBoolean(Constants.PREF_USE_VOLUME_KEY_NAV, false))
        || super.onKeyUp(keyCode, event))
  }

  public override fun onResume() {
    super.onResume()
    quranSettings.registerPreferencesListener(themePreferencesListener)
    refreshQuranPages()
    updateHafizActionIcon()
    updateHafizMiniBar()
    viewPager.post {
      bindCurrentPageHafizProgress()
      scheduleKhatamPageRead(currentPage)
    }

    audioPresenter.bind(this)
    recentPagePresenter.bind(currentPageFlow)
    readingBookmarkPresenter.bind(currentPageFlow, this)

    if (shouldReconnect) {
      foregroundDisposable.add(
        Completable.timer(500, TimeUnit.MILLISECONDS)
          .observeOn(AndroidSchedulers.mainThread())
          .subscribe {
            try {
              startService(
                audioUtils.getAudioIntent(
                  this@PagerActivity,
                  AudioService.ACTION_CONNECT
                )
              )
            } catch (ise: IllegalStateException) {
              // we're likely in the background, so ignore.
            }
            shouldReconnect = false
          })
    }
  }

  override fun inject(audioBarWrapper: AudioBarWrapper) {
    pagerActivityComponent.inject(audioBarWrapper)
  }

  override fun injectQariListWrapper(qariListWrapper: QariListWrapper) {
    pagerActivityComponent.inject(qariListWrapper)
  }

  override fun injectAyahBookmarkWrapper(ayahBookmarkWrapper: AyahBookmarkWrapper) {
    pagerActivityComponent.inject(ayahBookmarkWrapper)
  }

  override fun injectReadingBookmarkSheetWrapper(
    readingBookmarkSheetWrapper: ReadingBookmarkSheetWrapper
  ) {
    pagerActivityComponent.inject(readingBookmarkSheetWrapper)
  }

  override fun provideQuranReadingActivityComponent(): QuranReadingActivityComponent {
    return pagerActivityComponent
  }

  override fun provideQuranReadingPageComponent(vararg pages: Int): QuranReadingPageComponent {
    return pagerActivityComponent
      .quranPageComponentFactory()
      .generate(pages)
  }

  private fun canShowUi(): Boolean {
    return !isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
  }

  fun showGetRequiredFilesDialog() {
    if (canShowUi() && promptDialog == null) {
      val builder = AlertDialog.Builder(this)
      builder.setMessage(R.string.download_extra_data)
        .setPositiveButton(
          R.string.downloadPrompt_ok
        ) { dialog: DialogInterface, _: Int ->
          scope.launch { downloadRequiredFiles() }
          dialog.dismiss()
          promptDialog = null
        }
        .setNegativeButton(
          R.string.downloadPrompt_no
        ) { dialog: DialogInterface, _: Int ->
          dialog.dismiss()
          promptDialog = null
        }
      val dialog = builder.create()
      promptDialog = dialog
      dialog.show()
    }
  }

  private suspend fun downloadRequiredFiles() {
    val hasArabicDatabase = withContext(Dispatchers.IO) {
      quranFileUtils.hasArabicSearchDatabase()
    }

    if (canShowUi()) {
      var downloadType = QuranDownloadService.DOWNLOAD_TYPE_AUDIO
      if (audioStatusRepositoryBridge.audioRequest() == null) {
        // if we're not playing any audio, use audio download bar as our progress bar
        if (isActionBarHidden) {
          toggleActionBar()
        }
      } else {
        // if audio is playing, let's not disrupt it - do this using a
        // different type so the broadcast receiver ignores it.
        downloadType = QuranDownloadService.DOWNLOAD_TYPE_ARABIC_SEARCH_DB
      }

      var haveDownload = false
      if (!quranFileUtils.haveAyaPositionFile()) {
        var url = quranFileUtils.ayaPositionFileUrl
        if (isDualPages) {
          url = quranFileUtils.getAyaPositionFileUrl(
            quranScreenInfo.tabletWidthParam
          )
        }
        val destination = quranFileUtils.quranAyahDatabaseDirectory
        // start the download
        val notificationTitle = getString(R.string.highlighting_database)
        val intent = getDownloadIntent(
          this, url,
          destination.absolutePath, notificationTitle, AUDIO_DOWNLOAD_KEY,
          downloadType
        )
        Timber.d("starting service to download ayah position file")
        startService(intent)

        haveDownload = true
      }

      if (!hasArabicDatabase) {
        val url = quranFileUtils.arabicSearchDatabaseUrl

        // show "downloading required files" unless we already showed that for
        // highlighting database, in which case show "downloading search data"
        var notificationTitle = getString(R.string.highlighting_database)
        if (haveDownload) {
          notificationTitle = getString(R.string.search_data)
        }

        val extension = if (url.endsWith(".zip")) ".zip" else ""
        val intent = getDownloadIntent(
          this, url,
          quranFileUtils.getQuranDatabaseDirectory().absolutePath, notificationTitle,
          AUDIO_DOWNLOAD_KEY, downloadType
        )
        intent.putExtra(
          QuranDownloadService.EXTRA_OUTPUT_FILE_NAME,
          QuranDataProvider.QURAN_ARABIC_DATABASE + extension
        )
        Timber.d("starting service to download arabic database")
        startService(intent)
      }

      if (downloadType != QuranDownloadService.DOWNLOAD_TYPE_AUDIO) {
        // if audio is playing, just show a status notification
        makeText(
          this, com.quran.mobile.common.download.R.string.downloading,
          Toast.LENGTH_SHORT
        ).show()
      }
    }
  }

  public override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    isKhatamSession = intent.getBooleanExtra(EXTRA_KHATAM_SESSION, false)
    lastKhatamVisitedPage = null
    applyHifzIntentState(intent)
    updateHafizActionIcon()
    refreshQuranPages()
    updateHafizMiniBar()
    bindCurrentPageHafizProgress()

    val extras = intent.extras
    if (extras != null) {
      val page = extras.getInt("page", Constants.PAGES_FIRST)

      val currentValue = showingTranslation
      showingTranslation = extras.getBoolean(EXTRA_JUMP_TO_TRANSLATION, showingTranslation)
      val highlightedSura = extras.getInt(EXTRA_HIGHLIGHT_SURA, -1)
      val highlightedAyah = extras.getInt(EXTRA_HIGHLIGHT_AYAH, -1)
      val highlightedEndSura = extras.getInt(EXTRA_HIGHLIGHT_END_SURA, highlightedSura)
      val highlightedEndAyah = extras.getInt(EXTRA_HIGHLIGHT_END_AYAH, -1)

      if (highlightedSura > 0 && highlightedAyah > 0) {
        if (highlightedEndAyah > 0) {
          readingEventPresenterBridge.setMultiAyahSelection(
            highlightedSura,
            highlightedAyah,
            if (highlightedEndSura > 0) highlightedEndSura else highlightedSura,
            highlightedEndAyah,
            true
          )
        } else {
          readingEventPresenterBridge.setSelection(highlightedSura, highlightedAyah, true)
        }
      }

      if (showingTranslation != currentValue) {
        if (showingTranslation) {
          pagerAdapter.setTranslationMode()
          updateActionBarSpinner()
          onShowingTranslationBackCallback.isEnabled = true
        } else {
          pagerAdapter.setQuranMode()
          updateActionBarTitle(page)
          onShowingTranslationBackCallback.isEnabled = false
        }

        supportInvalidateOptionsMenu()
      }

      if (highlightedAyah > 0 && highlightedSura > 0) {
        val highlightedPage = quranInfo.getPageFromSuraAyah(highlightedSura, highlightedAyah)
        if (quranInfo.isValidPage(highlightedPage)) {
          val pagePosition = quranInfo.getPositionFromPage(highlightedPage, isDualPageVisible)
          recentPagePresenter.onJump(quranInfo.getPageFromPosition(pagePosition, isDualPageVisible))
        }
        // this will jump to the right page automagically
        ensurePage(highlightedSura, highlightedAyah)
      } else {
        val pagePosition = quranInfo.getPositionFromPage(page, isDualPageVisible)
        recentPagePresenter.onJump(quranInfo.getPageFromPosition(pagePosition, isDualPageVisible))
        viewPager.currentItem = pagePosition
      }

      setIntent(intent)
    }
  }

  override fun jumpTo(page: Int) {
    quranNavigator.jumpTo(Page(page))
  }

  override fun jumpToAndHighlight(page: Int, sura: Int, ayah: Int) {
    quranNavigator.jumpTo(SuraAyah(sura, ayah))
  }

  private fun scheduleKhatamPageRead(page: Int) {
    khatamDwellJob?.cancel()
    if (!isKhatamSession ||
      quranSettings.isHafizModeEnabled ||
      !khatamPlanRepository.stateFlow.value.isActive
    ) {
      lastKhatamVisitedPage = null
      return
    }
    val previous = lastKhatamVisitedPage
    lastKhatamVisitedPage = page
    khatamPlanRepository.onPageEntered(
      page = page,
      previousPage = previous,
      totalPages = quranInfo.numberOfPages
    )
    khatamDwellJob = scope.launch {
      kotlinx.coroutines.delay(KHATAM_DWELL_MS)
      khatamPlanRepository.recordPageRead(page, quranInfo.numberOfPages)
    }
  }

  public override fun onPause() {
    khatamDwellJob?.cancel()
    khatamDwellJob = null
    lastKhatamVisitedPage = null
    quranSettings.unregisterPreferencesListener(themePreferencesListener)
    foregroundDisposable.clear()
    promptDialog?.dismiss()
    promptDialog = null
    recentPagePresenter.unbind()
    readingBookmarkPresenter.unbind(this)
    quranSettings.wasShowingTranslation = pagerAdapter.isShowingTranslation

    super.onPause()
  }

  override fun onStop() {
    // the activity will be paused when requesting notification
    // permissions, which will otherwise break audio presenter.
    audioPresenter.unbind(this)
    super.onStop()
  }

  override fun onDestroy() {
    Timber.d("onDestroy()")
    clearUiVisibilityListener()

    translationJob?.cancel(CancellationException())
    compositeDisposable.dispose()
    audioStatusRepositoryBridge.dispose()
    readingEventPresenterBridge.dispose()
    downloadBridge.unsubscribe()
    handler.removeCallbacksAndMessages(null)
    scope.cancel()
    super.onDestroy()
  }

  private fun onSessionEnd() {
    onEndSessionBackCallback.isEnabled = false
    pagerActivityRecitationPresenter.onSessionEnd()
  }

  public override fun onSaveInstanceState(state: Bundle) {
    val lastPage = quranInfo.getPageFromPosition(viewPager.currentItem, isDualPageVisible)
    state.putInt(LAST_READ_PAGE, lastPage)
    state.putString(LAST_READING_SESSION_ID, recentPagePresenter.sessionId)
    state.putBoolean(LAST_READING_MODE_IS_TRANSLATION, showingTranslation)
    state.putBoolean(LAST_ACTIONBAR_STATE, isActionBarHidden)
    state.putBoolean(LAST_WAS_DUAL_PAGES, isDualPages)
    state.putBoolean(LAST_FOLDING_STATE, isFoldableDeviceOpenAndVertical)
    state.putBoolean(LAST_KHATAM_SESSION, isKhatamSession)
    super.onSaveInstanceState(state)
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    super.onCreateOptionsMenu(menu)
    val inflater = menuInflater
    inflater.inflate(R.menu.quran_menu, menu)

    // cache because invalidateOptionsMenu in a toolbar world always calls both
    // onCreateOptionsMenu and onPrepareOptionsMenu, which can be expensive due
    // to inflation. we can directly modify the bookmark item using a reference
    // to this instead.
    bookmarksMenuItem = menu.findItem(R.id.favorite_item)
    setupHafizActionView(menu)
    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    super.onPrepareOptionsMenu(menu)

    if (bookmarksMenuItem != null) {
      refreshBookmarksMenu()
    }

    val quran = menu.findItem(R.id.goto_quran)
    val translation = menu.findItem(R.id.goto_translation)
    if (quran != null && translation != null) {
      if (!showingTranslation) {
        quran.isVisible = false
        translation.isVisible = true
      } else {
        quran.isVisible = true
        translation.isVisible = false
      }
    }

    val hafizMode = menu.findItem(R.id.hafiz_mode)
    if (hafizMode != null) {
      hafizMode.isVisible = !showingTranslation
      hafizMode.isChecked = quranSettings.isHafizModeEnabled
      updateHafizActionIcon()
    }

    val translationStyle = menu.findItem(R.id.translation_view_style)
    if (translationStyle != null) {
      translationStyle.isVisible = showingTranslation
      translationStyle.setTitle(
        if (quranSettings.isTranslationModernMode) {
          R.string.menu_translation_switch_classic
        } else {
          R.string.menu_translation_switch_modern
        }
      )
    }
    return true
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    val itemId = item.itemId
    if (itemId == R.id.favorite_item) {
      showReadingBookmarkSheet(ReadingBookmarkTarget.Page(currentPage))
      return true
    } else if (itemId == R.id.goto_quran) {
      switchToQuran()
      return true
    } else if (itemId == R.id.goto_translation) {
      if (translations != null) {
        quranEventLogger.switchToTranslationMode(translations!!.size)
        switchToTranslation()
      }
      return true
    } else if (itemId == R.id.hafiz_mode) {
      toggleHafizMode()
      return true
    } else if (itemId == R.id.translation_view_style) {
      quranSettings.isTranslationModernMode = !quranSettings.isTranslationModernMode
      invalidateOptionsMenu()
      refreshQuranPages()
      return true
    } else if (itemId == R.id.page_theme) {
      showPageThemeSheet()
      return true
    } else if (itemId == R.id.search) {
      startActivity(Intent(this, AyahSearchActivity::class.java))
      return true
    } else if (itemId == R.id.settings) {
      val i = Intent(this, QuranPreferenceActivity::class.java)
      startActivity(i)
      return true
    } else if (itemId == R.id.help) {
      val i = Intent(this, HelpActivity::class.java)
      startActivity(i)
      return true
    } else if (itemId == android.R.id.home) {
      onSessionEnd()
      finish()
      return true
    } else if (itemId == R.id.jump) {
      val fm = supportFragmentManager
      val jumpDialog = JumpFragment()
      jumpDialog.show(fm, JumpFragment.TAG)
      return true
    }
    return super.onOptionsItemSelected(item)
  }

  private fun refreshQuranPages() {
    syncLineByLineHifzConfig()
    val pos = viewPager.currentItem
    val start = if (pos == 0) 0 else pos - 1
    val end = if (pos == pagerAdapter.count - 1) pos else pos + 1
    for (i in start..end) {
      val f = pagerAdapter.getFragmentIfExists(i)
      if (f is QuranPage) {
        (f as QuranPage).updateView()
      }
    }
  }

  private fun setupHafizActionView(menu: Menu) {
    val item = menu.findItem(R.id.hafiz_mode) ?: return
    val actionView = hafizActionView ?: ImageButton(this).apply {
      val size = (48 * resources.displayMetrics.density).toInt()
      layoutParams = Toolbar.LayoutParams(size, size)
      scaleType = ImageView.ScaleType.CENTER_INSIDE
      setBackgroundResource(selectableItemBackground())
      contentDescription = getString(R.string.menu_hafiz_mode)
      imageTintList = ColorStateList.valueOf(
        ContextCompat.getColor(this@PagerActivity, R.color.toolbar_icon_tint)
      )
      setOnClickListener { toggleHafizMode() }
      setOnLongClickListener {
        showHafizOptionsSheet()
        true
      }
    }.also { hafizActionView = it }
    item.actionView = actionView
    updateHafizActionIcon()
  }

  private fun setupHafizMiniBar() {
    val miniBar = findViewById<View>(R.id.hafiz_mini_bar) ?: return
    hafizMiniBar = miniBar
    hafizMiniProgress = miniBar.findViewById(R.id.hafiz_mini_progress)
    hafizMiniCollapseToggle = miniBar.findViewById(R.id.hafiz_mini_collapse_toggle)
    hafizMiniActionsGroup = miniBar.findViewById(R.id.hafiz_mini_actions_group)
    hafizMiniHideAll = miniBar.findViewById(R.id.hafiz_mini_hide_all)
    hafizMiniFirstWordContainer = miniBar.findViewById(R.id.hafiz_mini_first_word_container)
    hafizMiniFirstWordIcon = miniBar.findViewById(R.id.hafiz_mini_first_word_icon)
    hafizMiniFirstWordBadge = miniBar.findViewById(R.id.hafiz_mini_first_word_badge)
    hafizMiniRevealAll = miniBar.findViewById(R.id.hafiz_mini_reveal_all)
    hafizMiniLogReview = miniBar.findViewById(R.id.hafiz_mini_log_review)

    hafizMiniLogReview?.setOnClickListener {
      showHifzReviewSheet()
    }
    lifecycleScope.launch {
      unifiedCollectionMigrator.migrateIfNeeded()
    }
    lifecycleScope.launch {
      readingEventPresenter.hifzProgressFlow.collect { lineProgress ->
        if (lineProgress != null && lineProgress.page == currentPage) {
          renderHafizProgress(
            HafizPageProgress(
              revealedAyahs = lineProgress.revealedAyahs,
              totalAyahs = lineProgress.totalAyahs,
              revealedWords = lineProgress.revealedWords,
              totalWords = lineProgress.totalAyahs
            )
          )
        }
      }
    }

    val draggableBar = miniBar as? DraggableMiniBarLayout
    draggableBar?.onDragMove = { rawX, rawY ->
      val bounds = computeHafizMiniBarBounds(miniBar)
      if (bounds != null) {
        miniBar.translationX = rawX.coerceIn(bounds.minX, bounds.maxX)
        miniBar.translationY = rawY.coerceIn(bounds.minY, bounds.maxY)
      }
    }
    draggableBar?.onDragEnd = {
      val bounds = computeHafizMiniBarBounds(miniBar)
      if (bounds != null) {
        val spanX = (bounds.maxX - bounds.minX).coerceAtLeast(1f)
        val spanY = (bounds.maxY - bounds.minY).coerceAtLeast(1f)
        val xFrac = ((miniBar.translationX - bounds.minX) / spanX).coerceIn(0f, 1f)
        val yFrac = ((miniBar.translationY - bounds.minY) / spanY).coerceIn(0f, 1f)
        quranSettings.setHafizBarPosition(xFrac, yFrac)
      }
    }
    miniBar.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
      if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
        updateHafizMiniBarPosition(animated = false)
      }
    }
    (miniBar.parent as? View)?.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
      if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
        updateHafizMiniBarPosition(animated = false)
      }
    }

    val toggleCollapse = View.OnClickListener {
      hafizMiniCollapsed = !hafizMiniCollapsed
      updateHafizMiniBarCollapsedState(animated = true)
      updateHafizMiniBarPosition(animated = false)
    }
    hafizMiniProgress?.setOnClickListener(toggleCollapse)
    hafizMiniCollapseToggle?.setOnClickListener(toggleCollapse)
    hafizMiniHideAll?.setOnClickListener {
      applyHafizPageAction(HafizPageAction.HIDE_ALL)
    }
    hafizMiniFirstWordContainer?.setOnClickListener {
      val current = quranSettings.hafizFirstWordsCount
      val next = if (current >= MAX_HAFIZ_FIRST_WORDS) 0 else current + 1
      if (next == 0) {
        applyHafizPageAction(HafizPageAction.HIDE_ALL)
      } else {
        applyHafizFirstWordsCount(next)
      }
    }
    hafizMiniRevealAll?.setOnClickListener {
      applyHafizPageAction(HafizPageAction.REVEAL_ALL)
    }
    miniBar.findViewById<View>(R.id.hafiz_mini_options)?.setOnClickListener {
      showHafizOptionsSheet()
    }
    miniBar.findViewById<View>(R.id.hafiz_mini_close)?.setOnClickListener {
      disableHafizMode()
    }

    ViewCompat.setOnApplyWindowInsetsListener(miniBar) { _, windowInsets ->
      // Use ignoring-visibility insets so the mini-bar stays locked in place instead of jumping
      // vertically whenever the system navigation bar hides or reappears in immersive mode.
      val stableNav = windowInsets.getInsetsIgnoringVisibility(
        WindowInsetsCompat.Type.navigationBars()
      ).bottom
      val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout()).bottom
      val stableBottom = maxOf(stableNav, cutout)
      if (stableBottom > 0 || hafizBottomInsetPx == 0) {
        hafizBottomInsetPx = stableBottom
      }
      val stableStatus = windowInsets.getInsetsIgnoringVisibility(
        WindowInsetsCompat.Type.statusBars()
      ).top
      val topCutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout()).top
      val stableTop = maxOf(stableStatus, topCutout)
      if (stableTop > 0 || hafizTopInsetPx == 0) {
        hafizTopInsetPx = stableTop
      }
      updateHafizMiniBarPosition(animated = false)
      windowInsets
    }
    audioStatusBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
      updateHafizMiniBarPosition(animated = false)
    }
    updateHafizMiniBar()
  }

  private fun applyHifzIntentState(intent: Intent?) {
    val startHifz = intent?.getBooleanExtra(EXTRA_START_HIFZ_MODE, false) == true
    if (startHifz) {
      val sSura = intent?.getIntExtra(EXTRA_HIFZ_SCOPE_START_SURA, -1) ?: -1
      val sAyah = intent?.getIntExtra(EXTRA_HIFZ_SCOPE_START_AYAH, -1) ?: -1
      val eSura = intent?.getIntExtra(EXTRA_HIFZ_SCOPE_END_SURA, -1) ?: -1
      val eAyah = intent?.getIntExtra(EXTRA_HIFZ_SCOPE_END_AYAH, -1) ?: -1
      if (sSura > 0 && sAyah > 0 && eSura > 0 && eAyah > 0) {
        quranSettings.setActiveHifzScope(SuraAyah(sSura, sAyah), SuraAyah(eSura, eAyah))
      } else {
        quranSettings.setActiveHifzScope(null, null)
      }
      hafizMiniCollapsed = false
      updateHafizSettingsSilently {
        it.setHafizModeEnabled(true)
        it.setHafizFirstWordsCount(0)
      }
    } else {
      quranSettings.setActiveHifzScope(null, null)
      if (quranSettings.isHafizModeEnabled) {
        hafizMiniCollapsed = false
        showAudioBarInHifz = false
        lastHafizProgress = null
        updateHafizSettingsSilently {
          it.setHafizModeEnabled(false)
          it.setHafizFirstWordsCount(0)
        }
      }
    }
  }

  private fun syncLineByLineHifzConfig() {
    val enabled = quranSettings.isHafizModeEnabled && !showingTranslation
    readingEventPresenter.updateHifzConfig(
      LineHifzConfig(
        enabled = enabled,
        perPage = HafizModeType.fromKey(quranSettings.hafizModeType) == HafizModeType.PAGE,
        showAyahNumbers = quranSettings.isHafizShowAyahNumbers,
        firstWordsCount = quranSettings.hafizFirstWordsCount,
        scopeStart = quranSettings.activeHifzScopeStart,
        scopeEnd = quranSettings.activeHifzScopeEnd,
        coverStyleKey = quranSettings.hafizCoverStyle,
        shortPressStyleKey = quranSettings.hafizShortPressStyle,
        longPressStyleKey = quranSettings.hafizLongPressStyle,
        swipeEnabled = quranSettings.isHafizSwipeEnabled
      )
    )
  }

  private fun showAyahNoteSheet(start: SuraAyah, end: SuraAyah, initialTitle: String = "") {
    overlay.removeAllViews()
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
    val useDark = quranSettings.isNightMode ||
      (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    AyahNoteSheetWrapper.show(
      context = this,
      hostContainer = overlay,
      useDarkTheme = useDark,
      start = start,
      end = end,
      initialTitle = initialTitle,
      ayahNoteDao = ayahNoteDao,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      lafziSearchRepository = lafziSearchRepository,
      onOpenAllNotes = { startActivity(AyahNotesActivity.intent(this)) },
      onSavedToast = {
        makeText(this, R.string.ayah_note_saved, Toast.LENGTH_SHORT).show()
      },
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        setUiVisibility(!isActionBarHidden)
      }
    )
  }

  private fun showMutashabihatSheet(ayah: SuraAyah) {
    overlay.removeAllViews()
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
    val useDark = quranSettings.isNightMode ||
      (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    MutashabihatSheetWrapper.show(
      context = this,
      hostContainer = overlay,
      useDarkTheme = useDark,
      ayah = ayah,
      mutashabihatRepository = mutashabihatRepository,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      onJumpToAyah = { target ->
        val page = quranInfo.getPageFromSuraAyah(target.sura, target.ayah)
        jumpToAndHighlight(page, target.sura, target.ayah)
      },
      onAddNoteForPair = { source, prefillTitle ->
        showAyahNoteSheet(source, source, initialTitle = prefillTitle)
      },
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        setUiVisibility(!isActionBarHidden)
      }
    )
  }

  private fun showAddHifzSheet(start: SuraAyah, end: SuraAyah) {
    overlay.removeAllViews()
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
    val useDark = quranSettings.isNightMode ||
      (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    AddHifzEntrySheetWrapper.show(
      context = this,
      hostContainer = overlay,
      useDarkTheme = useDark,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      initialTargetType = HifzTargetType.AYAH_RANGE,
      initialStart = start,
      initialEnd = end,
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
          makeText(
            this@PagerActivity,
            getString(R.string.hifz_entry_added, draft.title),
            Toast.LENGTH_SHORT
          ).show()
        }
      },
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        setUiVisibility(!isActionBarHidden)
      }
    )
  }

  private fun showHifzReviewSheet() {
    val page = currentPage
    overlay.removeAllViews()
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
    HifzPageReviewSheetWrapper.show(
      activity = this,
      quranSettings = quranSettings,
      hifzEntryDao = hifzEntryDao,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      page = page,
      hostContainer = overlay,
      onOpenHifzTab = { startActivity(QuranActivity.openHifzTabIntent(this)) },
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        setUiVisibility(!isActionBarHidden)
      }
    )
  }

  private fun isAudioBarPinnedInHifz(): Boolean {
    return quranSettings.isHafizModeEnabled && !showingTranslation && showAudioBarInHifz
  }

  private fun updateAudioBarVisibility() {
    val hideForHifz = quranSettings.isHafizModeEnabled &&
      !showingTranslation &&
      !showAudioBarInHifz &&
      audioStatusRepositoryBridge.audioRequest() == null
    audioStatusBar.visibility = if (hideForHifz) View.GONE else View.VISIBLE
    if (isAudioBarPinnedInHifz()) {
      audioStatusBar.translationY = 0f
    }
  }

  private fun updateHafizMiniBarCollapsedState(animated: Boolean = false) {
    hafizMiniActionsGroup?.visibility = if (hafizMiniCollapsed) View.GONE else View.VISIBLE
    val toggleDesc = getString(
      if (hafizMiniCollapsed) R.string.hafiz_mini_expand else R.string.hafiz_mini_collapse
    )
    hafizMiniProgress?.contentDescription = toggleDesc
    hafizMiniCollapseToggle?.contentDescription = toggleDesc
    val targetRotation = if (hafizMiniCollapsed) 0f else 180f
    val targetAlpha = if (hafizMiniCollapsed) 0.80f else 0.96f
    if (animated) {
      hafizMiniCollapseToggle?.animate()?.rotation(targetRotation)?.setDuration(180)?.start()
      hafizMiniBar?.animate()?.alpha(targetAlpha)?.setDuration(160)?.start()
    } else {
      hafizMiniCollapseToggle?.rotation = targetRotation
      hafizMiniBar?.alpha = targetAlpha
    }
  }

  private fun updateHafizMiniBar() {
    syncLineByLineHifzConfig()
    updateAudioBarVisibility()
    val miniBar = hafizMiniBar ?: return
    val visible = quranSettings.isHafizModeEnabled && !showingTranslation
    if (visible && miniBar.visibility != View.VISIBLE) {
      miniBar.alpha = 0f
      miniBar.visibility = View.VISIBLE
      updateHafizMiniBarCollapsedState()
      updateHafizMiniBarPosition(animated = false)
      miniBar.animate().alpha(if (hafizMiniCollapsed) 0.78f else 0.96f).setDuration(180).start()
    } else if (!visible && miniBar.visibility == View.VISIBLE) {
      miniBar.visibility = View.GONE
    }
    if (!visible) return

    updateHafizMiniBarCollapsedState()
    updateHafizMiniBarActiveIndicators()
    updateHafizMiniBarPosition(animated = false)
  }

  private fun updateHafizMiniBarActiveIndicators() {
    val firstWords = quranSettings.hafizFirstWordsCount
    val progress = lastHafizProgress
    val allHidden = firstWords == 0 && progress != null && progress.totalAyahs > 0 && progress.revealedWords == 0
    val allRevealed = firstWords == 0 && progress != null && progress.totalAyahs > 0 && progress.revealedAyahs >= progress.totalAyahs

    val accentTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.accent_navy_gold))
    val defaultTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.toolbar_icon_tint))
    val borderlessBg = selectableItemBackground()

    hafizMiniHideAll?.apply {
      setBackgroundResource(if (allHidden) R.drawable.hafiz_chip_selected_background else borderlessBg)
      imageTintList = if (allHidden) accentTint else defaultTint
    }

    val firstWordActive = firstWords > 0
    hafizMiniFirstWordContainer?.setBackgroundResource(
      if (firstWordActive) R.drawable.hafiz_chip_selected_background else borderlessBg
    )
    hafizMiniFirstWordIcon?.imageTintList = if (firstWordActive) accentTint else defaultTint
    hafizMiniFirstWordBadge?.apply {
      if (firstWords >= 1) {
        visibility = View.VISIBLE
        text = firstWords.toString()
      } else {
        visibility = View.GONE
      }
    }

    hafizMiniRevealAll?.apply {
      setBackgroundResource(if (allRevealed) R.drawable.hafiz_chip_selected_background else borderlessBg)
      imageTintList = if (allRevealed) accentTint else defaultTint
    }

    hafizMiniLogReview?.apply {
      setBackgroundResource(if (allRevealed) R.drawable.hafiz_chip_selected_background else borderlessBg)
      imageTintList = if (allRevealed) accentTint else defaultTint
    }
  }

  private data class MiniBarBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
  )

  private fun computeHafizMiniBarBounds(miniBar: View): MiniBarBounds? {
    val parent = miniBar.parent as? View ?: return null
    val parentW = parent.width
    val parentH = parent.height
    val barW = miniBar.width
    val barH = miniBar.height
    if (parentW <= 0 || parentH <= 0 || barW <= 0 || barH <= 0) return null

    val margin = 12f * resources.displayMetrics.density
    val topBarShowing = !isActionBarHidden && toolBarArea.height > 0
    val topObstruction = if (topBarShowing) toolBarArea.height.toFloat() else hafizTopInsetPx.toFloat()
    val audioBarShowing = (!isActionBarHidden || isAudioBarPinnedInHifz()) &&
      audioStatusBar.visibility == View.VISIBLE &&
      audioStatusBar.height > 0
    val bottomObstruction = if (audioBarShowing) {
      audioStatusBar.height.toFloat()
    } else {
      hafizBottomInsetPx.toFloat()
    }

    val minX = margin
    val maxX = (parentW - barW - margin).coerceAtLeast(minX)
    val minY = topObstruction + margin
    val maxY = (parentH - barH - bottomObstruction - margin).coerceAtLeast(minY)
    return MiniBarBounds(minX, maxX, minY, maxY)
  }

  private fun updateHafizMiniBarPosition(animated: Boolean) {
    val miniBar = hafizMiniBar ?: return
    if (miniBar.visibility != View.VISIBLE) return
    val bounds = computeHafizMiniBarBounds(miniBar)
    if (bounds == null) {
      miniBar.post { updateHafizMiniBarPosition(animated = false) }
      return
    }
    val xFrac = quranSettings.hafizBarXFraction
    val yFrac = quranSettings.hafizBarYFraction
    val targetX = (bounds.minX + xFrac * (bounds.maxX - bounds.minX)).coerceIn(bounds.minX, bounds.maxX)
    val targetY = (bounds.minY + yFrac * (bounds.maxY - bounds.minY)).coerceIn(bounds.minY, bounds.maxY)
    if (animated) {
      miniBar.animate().translationX(targetX).translationY(targetY).setDuration(220).start()
    } else {
      miniBar.animate().cancel()
      miniBar.translationX = targetX
      miniBar.translationY = targetY
    }
  }

  private fun bindCurrentPageHafizProgress() {
    if (!quranSettings.isHafizModeEnabled || showingTranslation) {
      lastHafizProgress = null
      hafizMiniProgress?.visibility = View.GONE
      return
    }
    val fragment = pagerAdapter.getFragmentIfExists(viewPager.currentItem) as? QuranPage
    if (fragment == null) {
      val lineProgress = readingEventPresenter.hifzProgressFlow.value
      if (lineProgress != null && lineProgress.page == currentPage) {
        renderHafizProgress(
          HafizPageProgress(
            revealedAyahs = lineProgress.revealedAyahs,
            totalAyahs = lineProgress.totalAyahs,
            revealedWords = lineProgress.revealedWords,
            totalWords = lineProgress.totalAyahs
          )
        )
      } else {
        lastHafizProgress = null
      }
      return
    }
    val tracker = fragment.getAyahTracker()
    tracker.setOnHafizProgressChangedListener(currentPage) { progress ->
      renderHafizProgress(progress)
    }
    tracker.getHafizProgress(currentPage)?.let(::renderHafizProgress)
  }

  private fun renderHafizProgress(progress: HafizPageProgress) {
    lastHafizProgress = progress
    val progressView = hafizMiniProgress ?: return
    if (!quranSettings.isHafizModeEnabled || showingTranslation || progress.totalAyahs <= 0) {
      progressView.visibility = View.GONE
      return
    }
    progressView.visibility = View.VISIBLE
    progressView.text = "${progress.revealedAyahs}/${progress.totalAyahs}"
    updateHafizMiniBarActiveIndicators()
  }

  private fun updateHafizActionIcon() {
    val icon = when {
      !quranSettings.isHafizModeEnabled -> R.drawable.ic_hafiz_mode
      quranSettings.hafizFirstWordsCount > 0 -> R.drawable.ic_hafiz_mode_first_word
      else -> R.drawable.ic_hafiz_mode_on
    }
    hafizActionView?.setImageResource(icon)
  }

  private fun selectableItemBackground(): Int {
    val outValue = TypedValue()
    theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
    return outValue.resourceId
  }

  private fun updateHafizSettingsSilently(block: (QuranSettings) -> Unit) {
    isUpdatingHafizSettings = true
    try {
      block(quranSettings)
    } finally {
      isUpdatingHafizSettings = false
    }
  }

  private fun toggleHafizMode() {
    if (quranSettings.isHafizModeEnabled) {
      disableHafizMode()
    } else {
      endAyahMode()
      hafizMiniCollapsed = false
      quranSettings.setActiveHifzScope(null, null)
      updateHafizSettingsSilently {
        it.setHafizModeEnabled(true)
        it.setHafizFirstWordsCount(0)
      }
      updateHafizActionIcon()
      refreshQuranPages()
      updateHafizMiniBar()
      bindCurrentPageHafizProgress()
      // Enter distraction-free immersive reading immediately
      toggleActionBarVisibility(false)
    }
  }

  private fun disableHafizMode() {
    hafizMiniCollapsed = false
    showAudioBarInHifz = false
    lastHafizProgress = null
    quranSettings.setActiveHifzScope(null, null)
    updateHafizSettingsSilently {
      it.setHafizModeEnabled(false)
      it.setHafizFirstWordsCount(0)
    }
    updateHafizActionIcon()
    refreshQuranPages()
    updateHafizMiniBar()
    setUiVisibility(!isActionBarHidden)
  }

  private fun showHafizOptionsSheet() {
    if (!quranSettings.isHafizModeEnabled) {
      hafizMiniCollapsed = false
      updateHafizSettingsSilently { it.setHafizModeEnabled(true) }
      updateHafizActionIcon()
      refreshQuranPages()
      updateHafizMiniBar()
      bindCurrentPageHafizProgress()
    }
    val sheetWrapper = HafizOptionsSheetWrapper(
      context = this,
      quranSettings = quranSettings,
      initialShowAudioBar = showAudioBarInHifz || audioStatusRepositoryBridge.audioRequest() != null,
      onToggleAudioBar = { show ->
        showAudioBarInHifz = show
        updateAudioBarVisibility()
        if (show) {
          audioStatusBar.translationY = 0f
        }
        updateHafizMiniBarPosition(animated = true)
      },
      onToggleKeepNavBar = { keep ->
        updateHafizSettingsSilently { it.setHafizKeepNavigationBarVisible(keep) }
        setUiVisibility(!isActionBarHidden)
      },
      onResetBarPosition = {
        updateHafizMiniBarPosition(animated = true)
      },
      onUpdateSettings = { mutate ->
        updateHafizSettingsSilently(mutate)
        updateHafizActionIcon()
        refreshQuranPages()
        updateHafizMiniBar()
        bindCurrentPageHafizProgress()
      },
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        updateHafizActionIcon()
        updateHafizMiniBar()
        bindCurrentPageHafizProgress()
        setUiVisibility(!isActionBarHidden)
      }
    )
    overlay.removeAllViews()
    overlay.addView(
      sheetWrapper,
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    overlay.visibility = View.VISIBLE
    // Match PageThemeSheetWrapper: hide auto-hiding chrome so it never fights the sheet's insets
    toggleActionBarVisibility(false)
  }

  private fun applyHafizFirstWordsCount(count: Int) {
    val clamped = count.coerceIn(1, MAX_HAFIZ_FIRST_WORDS)
    updateHafizSettingsSilently {
      it.setHafizModeEnabled(true)
      it.setHafizFirstWordsCount(clamped)
    }
    refreshQuranPages()
    updateHafizActionIcon()
    updateHafizMiniBar()
    bindCurrentPageHafizProgress()
  }

  private fun applyHafizPageAction(action: HafizPageAction) {
    val firstWords = if (action == HafizPageAction.REVEAL_FIRST_WORD) 1 else 0
    if (!quranSettings.isHafizModeEnabled ||
      quranSettings.hafizFirstWordsCount != firstWords
    ) {
      updateHafizSettingsSilently {
        it.setHafizModeEnabled(true)
        it.setHafizFirstWordsCount(firstWords)
      }
      refreshQuranPages()
    }
    updateHafizActionIcon()
    updateHafizMiniBar()
    applyHafizActionToPage(viewPager.currentItem, currentPage, action)
    if (isDualPages) {
      applyHafizActionToPage(viewPager.currentItem + 1, currentPage + 1, action)
    }
    bindCurrentPageHafizProgress()
  }

  private fun applyHafizActionToPage(position: Int, page: Int, action: HafizPageAction) {
    val lineCommand = when (action) {
      HafizPageAction.HIDE_ALL -> LineHifzCommand.HIDE_ALL
      HafizPageAction.REVEAL_ALL -> LineHifzCommand.REVEAL_ALL
      HafizPageAction.REVEAL_FIRST_WORD -> LineHifzCommand.REVEAL_FIRST_WORD
    }
    readingEventPresenter.sendHifzCommand(page, lineCommand)
    val fragment = pagerAdapter.getFragmentIfExists(position) as? QuranPage ?: return
    fragment.getAyahTracker().applyHafizPageAction(page, action)
  }

  private fun switchToQuran() {
    if (selectionStart != null) {
      endAyahMode()
    }
    val page = currentPage
    pagerAdapter.setQuranMode()
    showingTranslation = false
    onShowingTranslationBackCallback.isEnabled = false
    if (shouldUpdatePageNumber()) {
      val position = quranInfo.getPositionFromPage(page, true)
      viewPager.currentItem = position
    }

    supportInvalidateOptionsMenu()
    updateActionBarTitle(page)
    updateHafizMiniBar()
    bindCurrentPageHafizProgress()
  }

  private fun switchToTranslation() {
    if (selectionStart != null) {
      endAyahMode()
    }

    if (translations!!.isEmpty()) {
      startTranslationManager()
    } else {
      val page = currentPage
      pagerAdapter.setTranslationMode()
      showingTranslation = true
      onShowingTranslationBackCallback.isEnabled = true
      if (shouldUpdatePageNumber()) {
        val position = quranInfo.getPositionFromPage(page, false)
        viewPager.currentItem = position
      }
      supportInvalidateOptionsMenu()
      updateActionBarSpinner()
      updateHafizMiniBar()
    }

    scope.launch {
      val hasArabicDatabase = withContext(Dispatchers.IO) {
        quranFileUtils.hasArabicSearchDatabase()
      }
      if (!canShowUi()) {
        return@launch
      }
      if (!hasArabicDatabase && !promptedForExtraDownload) {
        promptedForExtraDownload = true
        showGetRequiredFilesDialog()
      }
    }
  }

  fun startTranslationManager() {
    startActivity(Intent(this, TranslationManagerActivity::class.java))
  }

  private val translationItemChangedListener =
    TranslationsSpinnerAdapter.OnSelectionChangedListener { selectedItems: Set<String?>? ->
      quranSettings.activeTranslations = selectedItems
      val pos = viewPager.currentItem - 1
      for (count in 0..2) {
        if (pos + count < 0) {
          continue
        }
        val f = pagerAdapter.getFragmentIfExists(pos + count)
        if (f is TranslationFragment) {
          f.refresh()
        } else if (f is TabletFragment) {
          f.refresh()
        }
      }
    }

  override fun onAddTagSelected() {
    val fm = supportFragmentManager
    val dialog = AddTagDialog()
    dialog.show(fm, AddTagDialog.TAG)
  }

  private fun updateActionBarTitle(page: Int) {
    val sura = quranDisplayData.getSuraNameFromPage(this, page, true)
    val actionBar = supportActionBar
    if (actionBar != null) {
      translationsSpinner.visibility = View.GONE
      actionBar.setDisplayShowTitleEnabled(true)
      actionBar.title = sura
      val desc = quranDisplayData.getPageSubtitle(this, page)
      actionBar.subtitle = desc
    }
  }

  private fun refreshActionBarSpinner() {
    if (translationsSpinnerAdapter != null) {
      translationsSpinnerAdapter!!.notifyDataSetChanged()
    } else {
      updateActionBarSpinner()
    }
  }

  private val currentPage: Int
    get() = quranInfo.getPageFromPosition(viewPager.currentItem, isDualPageVisible)

  private fun updateActionBarSpinner() {
    if (translationNames.isEmpty()) {
      val page = currentPage
      updateActionBarTitle(page)
      return
    }

    if (translationsSpinnerAdapter == null) {
      translationsSpinnerAdapter = object : TranslationsSpinnerAdapter(
        this,
        R.layout.translation_ab_spinner_item, translationNames, translations,
        if (activeTranslationsFilesNames == null) quranSettings.activeTranslations else activeTranslationsFilesNames,
        translationItemChangedListener
      ) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
          val type = super.getItemViewType(position)
          val view = super.getView(position, convertView, parent)
          if (type == 0) {
            val holder = view.tag as SpinnerHolder
            val page: Int = currentPage

            val sura =
              quranDisplayData.getSuraNameFromPage(this@PagerActivity, page, true)
            holder.title.text = sura
            holder.title.setTextColor(ResourcesCompat.getColor(resources, R.color.toolbar_text, null))
            val desc = quranDisplayData.getPageSubtitle(this@PagerActivity, page)
            holder.subtitle.text = desc
            holder.subtitle.visibility = View.VISIBLE
            holder.subtitle.setTextColor(ResourcesCompat.getColor(resources, R.color.toolbar_secondary_text, null))
          }
          return view
        }
      }
      translationsSpinner.adapter = translationsSpinnerAdapter
    }

    val actionBar = supportActionBar
    if (actionBar != null) {
      actionBar.setDisplayShowTitleEnabled(false)
      translationsSpinner.visibility = View.VISIBLE
    }
  }

  private fun onDownloadSuccess() {
    refreshQuranPages()
    audioPresenter.onDownloadSuccess()
  }

  fun toggleActionBarVisibility(visible: Boolean) {
    if (visible == isActionBarHidden) {
      toggleActionBar()
    }
  }

  fun toggleActionBar() {
    if (isActionBarHidden) {
      setUiVisibility(true)

      isActionBarHidden = false
    } else {
      handler.removeMessages(MSG_HIDE_ACTIONBAR)
      setUiVisibility(false)

      isActionBarHidden = true
    }
  }

  private fun ensurePage(sura: Int, ayah: Int) {
    val page = quranInfo.getPageFromSuraAyah(sura, ayah)
    if (quranInfo.isValidPage(page)) {
      val position = quranInfo.getPositionFromPage(page, isDualPageVisible)
      if (position != viewPager.currentItem) {
        viewPager.currentItem = position
      }
    }
  }

  private fun requestTranslationsList() {
    translationJob =
      translationListPresenter.registerForTranslations { titles: Array<String>, updatedTranslations: List<LocalTranslation> ->
        var currentActiveTranslationsFilesNames = quranSettings.activeTranslations
        if (currentActiveTranslationsFilesNames.isEmpty() && updatedTranslations.isNotEmpty()) {
          currentActiveTranslationsFilesNames = HashSet()
          val items = updatedTranslations.size
          for (i in 0 until items) {
            currentActiveTranslationsFilesNames.add(updatedTranslations[i].filename)
          }
        }
        activeTranslationsFilesNames = currentActiveTranslationsFilesNames

        if (translationsSpinnerAdapter != null) {
          translationsSpinnerAdapter!!
            .updateItems(titles, updatedTranslations, activeTranslationsFilesNames)
        }
        translationNames = titles
        translations = updatedTranslations
        if (showingTranslation) {
          // Since translation items have changed, need to
          updateActionBarSpinner()
        }
      }
  }

  private fun refreshBookmarksMenu() {
    refreshBookmarksMenu(isCurrentPageReadingBookmarked)
  }

  private fun refreshBookmarksMenu(isBookmarked: Boolean) {
    val menuItem = bookmarksMenuItem
    if (menuItem != null) {
      menuItem.setIcon(if (isBookmarked) R.drawable.ic_favorite else R.drawable.ic_not_favorite)
    } else {
      supportInvalidateOptionsMenu()
    }
  }

  override fun setPageReadingBookmarkSelected(isBookmarked: Boolean) {
    isCurrentPageReadingBookmarked = isBookmarked
    refreshBookmarksMenu(isBookmarked)
  }

  override fun showReadingBookmarkChangedToast(
    change: ReadingBookmarkChange,
    isEducation: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
  ) {
    val rootView = findViewById<ViewGroup>(android.R.id.content)
    readingBookmarkToastView?.let { rootView.removeView(it) }

    val toastView = createReadingBookmarkToastView(
      this,
      change,
      isEducation,
      quranNaming,
      onUndo = onUndo,
      onDismiss = onDismiss
    )
    readingBookmarkToastView = toastView
    rootView.addView(
      toastView,
      FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.BOTTOM
      )
    )
    // the sliding panel that hosts the rest of the reading UI claims every touch within its
    // collapsed (audio bar) region for its own drag/tap handling, regardless of what's drawn on
    // top of it there - so rather than fight that, sit the toast just above the audio bar (when
    // one is visible, its own height already accounts for the navigation bar inset) or above the
    // navigation bar directly (when it isn't, e.g. three-button navigation in edge-to-edge mode).
    // side padding covers landscape three-button navigation and display cutouts.
    ViewCompat.setOnApplyWindowInsetsListener(toastView) { view, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
      )
      view.updatePadding(left = insets.left, right = insets.right)
      val params = view.layoutParams as FrameLayout.LayoutParams
      params.bottomMargin = if (audioStatusBar.isVisible) {
        audioStatusBar.height
      } else {
        insets.bottom
      }
      view.layoutParams = params
      windowInsets
    }
    ViewCompat.requestApplyInsets(toastView)
  }

  override fun dismissReadingBookmarkChangedToast() {
    readingBookmarkToastView?.let {
      findViewById<ViewGroup>(android.R.id.content).removeView(it)
    }
    readingBookmarkToastView = null
  }

  // region Audio playback
  private fun currentQariItem(): QariItem {
    return fromQari(this, qariManager.currentQari())
  }

  override fun onContinuePlaybackPressed() {
    handlePlayback(null)
  }

  override fun onPlayPressed() {
    val position = viewPager.currentItem
    val page = quranInfo.getPageFromPosition(position, isDualPageVisible)

    // log the event
    quranEventLogger.logAudioPlayback(
      QuranEventLogger.AudioPlaybackSource.PAGE,
      currentQariItem(), isDualPages, showingTranslation, isSplitScreen
    )

    val startSura = quranDisplayData.safelyGetSuraOnPage(page)
    val startAyah = quranInfo.getFirstAyahOnPage(page)
    val startingSuraList = quranInfo.getListOfSurahWithStartingOnPage(page)
    if (startingSuraList.isEmpty() ||
      (startingSuraList.size == 1 && startingSuraList[0] == startSura)
    ) {
      playFromAyah(startSura, startAyah)
    } else {
      promptForMultipleChoicePlay(page, startSura, startAyah, startingSuraList)
    }
  }

  private fun playFromAyah(startSura: Int, startAyah: Int) {
    val page = quranInfo.getPageFromSuraAyah(startSura, startAyah)
    val start = SuraAyah(startSura, startAyah)
    val end = selectionEnd
    // handle the case of multiple ayat being selected and play them as a range if so
    val ending = if ((end == null || start == end || start.after(end))) null else end
    playFromAyah(start, ending, page, 0, 0, ending != null, 1.0f)
  }

  fun playFromAyah(
    start: SuraAyah,
    end: SuraAyah?,
    page: Int,
    verseRepeat: Int,
    rangeRepeat: Int,
    enforceRange: Boolean,
    playbackSpeed: Float
  ) {
    val ending = end
      ?: audioUtils.getLastAyahToPlay(
        start, page,
        quranSettings.preferredDownloadAmount, isDualPageVisible
      )

    if (ending != null) {
      Timber.d(
        "playFromAyah - " + start + ", ending: " +
            ending + " - original: " + end + " -- " +
            quranSettings.preferredDownloadAmount
      )
      val item = currentQariItem()
      val shouldStream = quranSettings.shouldStream()
      audioPresenter.play(
        start,
        ending,
        item,
        verseRepeat,
        rangeRepeat,
        enforceRange,
        playbackSpeed,
        shouldStream
      )
    }
  }

  override fun handleRequiredDownload(downloadIntent: Intent?) {
    var needsPermission = needsPermissionToDownloadOver3g
    if (needsPermission) {
      if (QuranUtils.isOnWifiNetwork(this)) {
        Timber.d("on wifi, don't need permission for download...")
        needsPermission = false
      }
    }

    if (needsPermission) {
      downloadInfoStreams.requestDownloadNetworkPermission()
    } else if (!havePostNotificationPermission(this)) {
      if (canRequestPostNotificationPermission(this)) {
        promptDialog = buildPostPermissionDialog(
          this,
          {
            promptDialog = null
            requestPermissionLauncher!!.launch(Manifest.permission.POST_NOTIFICATIONS)
          }, {
            proceedWithDownload(downloadIntent)
            promptDialog = null
          })
        promptDialog!!.show()
      } else {
        requestPermissionLauncher!!.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      proceedWithDownload(downloadIntent)
    }
  }

  override fun proceedWithDownload(downloadIntent: Intent?) {
    if (isActionBarHidden) {
      toggleActionBar()
    }
    downloadInfoStreams.downloadRequested()
    Timber.d("starting service in handleRequiredDownload")
    startService(downloadIntent)
  }

  override fun handlePlayback(request: AudioRequest?) {
    needsPermissionToDownloadOver3g = true
    val intent = Intent(this, AudioService::class.java)
    intent.setAction(AudioService.ACTION_PLAYBACK)
    if (request != null) {
      intent.putExtra(AudioService.EXTRA_PLAY_INFO, request)
    }

    Timber.d("starting service for audio playback")
    startService(intent)
  }

  override fun onPausePressed() {
    startService(
      audioUtils.getAudioIntent(
        this, AudioService.ACTION_PAUSE
      )
    )
  }

  override fun setPlaybackSpeed(speed: Float) {
    val lastAudioRequest = audioStatusRepositoryBridge.audioRequest()
    if (lastAudioRequest != null) {
      val updatedAudioRequest = lastAudioRequest.copy(playbackSpeed = speed)

      val i = Intent(this, AudioService::class.java)
      i.setAction(AudioService.ACTION_UPDATE_SETTINGS)
      i.putExtra(AudioService.EXTRA_PLAY_INFO, updatedAudioRequest)
      startService(i)
    }
  }

  override fun onNextPressed() {
    startService(
      audioUtils.getAudioIntent(
        this,
        AudioService.ACTION_SKIP
      )
    )
  }

  override fun onPreviousPressed() {
    startService(
      audioUtils.getAudioIntent(
        this,
        AudioService.ACTION_REWIND
      )
    )
  }

  override fun onAudioSettingsPressed() {
    showSlider(slidingPagerAdapter.getPagePosition(SlidingPagerAdapter.AUDIO_PAGE))
  }

  override fun onShowQariList() {
    val page = currentPage
    val start = selectionStart
    val end = selectionEnd

    val startSura = quranDisplayData.safelyGetSuraOnPage(page)
    val startAyah = quranInfo.getFirstAyahOnPage(page)

    val starting = start ?: SuraAyah(startSura, startAyah)
    val ending = end
      ?: audioUtils.getLastAyahToPlay(
        starting, page,
        quranSettings.preferredDownloadAmount, isDualPageVisible
      )!!
    val qariListWrapper = QariListWrapper(this, starting, ending)
    overlay.removeAllViews()
    overlay.addView(
      qariListWrapper,
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
  }

  private fun showReadingBookmarkSheet(target: ReadingBookmarkTarget) {
    val readingBookmarkSheetWrapper = ReadingBookmarkSheetWrapper(
      context = this,
      target = target,
      onDismissed = {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        toggleActionBarVisibility(true)
      }
    )
    overlay.removeAllViews()
    overlay.addView(
      readingBookmarkSheetWrapper,
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
  }

  private fun showPageThemeSheet() {
    val pageThemeSheetWrapper = PageThemeSheetWrapper(this, quranSettings) {
      overlay.removeAllViews()
      overlay.visibility = View.GONE
      toggleActionBarVisibility(true)
    }
    overlay.removeAllViews()
    overlay.addView(
      pageThemeSheetWrapper,
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
  }

  private fun showAyahBookmarkSheet(suraAyah: SuraAyah, endSuraAyah: SuraAyah = suraAyah) {
    val ayahBookmarkWrapper = AyahBookmarkWrapper(
      context = this,
      currentAyah = suraAyah,
      collectionChoicesFlow = combine(
        collectionDao.collectionsFlow(),
        collectionDao.collectionIdsContainingFlow(suraAyah)
      ) { collections, includedIds ->
        collections.map { collection ->
          AyahCollectionChoice(
            id = collection.id,
            name = collection.name,
            entryCount = collection.entryCount,
            isIncluded = collection.id in includedIds,
            color = collection.color
          )
        }
      },
      onDismissed = { _ ->
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        toggleActionBarVisibility(true)
      },
      onAddToCollection = { id, name ->
        addAyahToCollection(id, name, suraAyah, endSuraAyah)
      },
      onCreateCollection = { name ->
        createCollectionAndAdd(name, suraAyah, endSuraAyah)
      },
      isNightMode = quranSettings.isNightMode
    )
    overlay.removeAllViews()
    overlay.addView(
      ayahBookmarkWrapper,
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    overlay.visibility = View.VISIBLE
    toggleActionBarVisibility(false)
  }

  private fun addAyahToCollection(
    collectionId: Long,
    collectionName: String,
    start: SuraAyah,
    end: SuraAyah
  ) {
    lifecycleScope.launch {
      val existing = collectionDao.entries(collectionId).firstOrNull { entry ->
        entry.start == start && entry.end == end
      }
      if (existing != null) {
        collectionDao.deleteEntry(existing.id)
        Toast.makeText(
          this@PagerActivity,
          getString(R.string.collection_removed, collectionName),
          Toast.LENGTH_SHORT
        ).show()
      } else {
        val entryName = collectionRangeLabel(this@PagerActivity, quranDisplayData, start, end)
        collectionDao.addEntry(collectionId, entryName, start, end)
        Toast.makeText(
          this@PagerActivity,
          getString(R.string.collection_added, collectionName),
          Toast.LENGTH_SHORT
        ).show()
      }
    }
  }

  private fun createCollectionAndAdd(name: String, start: SuraAyah, end: SuraAyah) {
    lifecycleScope.launch {
      val collectionId = collectionDao.createCollection(name)
      val entryName = collectionRangeLabel(this@PagerActivity, quranDisplayData, start, end)
      collectionDao.addEntry(collectionId, entryName, start, end)
      Toast.makeText(
        this@PagerActivity,
        getString(R.string.collection_added, name),
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun updatePlayOptions(
    rangeRepeat: Int,
    verseRepeat: Int,
    enforceRange: Boolean,
    playbackSpeed: Float
  ): Boolean {
    val lastAudioRequest = audioStatusRepositoryBridge.audioRequest()
    if (lastAudioRequest != null) {
      val updatedAudioRequest = lastAudioRequest.copy(
        repeatInfo = verseRepeat,
        rangeRepeatInfo = rangeRepeat,
        enforceBounds = enforceRange,
        playbackSpeed = playbackSpeed
      )
      val i = Intent(this, AudioService::class.java)
      i.setAction(AudioService.ACTION_UPDATE_SETTINGS)
      i.putExtra(AudioService.EXTRA_PLAY_INFO, updatedAudioRequest)
      startService(i)
      return true
    } else {
      return false
    }
  }

  override fun setRepeatCount(repeatCount: Int) {
    val lastAudioRequest = audioStatusRepositoryBridge.audioRequest()
    if (lastAudioRequest != null) {
      val updatedAudioRequest = lastAudioRequest.copy(repeatInfo = repeatCount)

      val i = Intent(this, AudioService::class.java)
      i.setAction(AudioService.ACTION_UPDATE_SETTINGS)
      i.putExtra(AudioService.EXTRA_PLAY_INFO, updatedAudioRequest)
      startService(i)
    }
  }

  override fun onStopPressed() {
    startService(audioUtils.getAudioIntent(this, AudioService.ACTION_STOP))
  }

  override fun onCancelPressed(cancelDownload: Boolean) {
    if (cancelDownload) {
      needsPermissionToDownloadOver3g = true

      val i = Intent(this, QuranDownloadService::class.java)
      i.setAction(QuranDownloadService.ACTION_CANCEL_DOWNLOADS)
      startService(i)
    } else {
      startService(audioUtils.getAudioIntent(this, AudioService.ACTION_STOP))
    }
  }

  override fun onAcceptPressed() {
    needsPermissionToDownloadOver3g = false
    audioPresenter.onDownloadPermissionGranted()
  }

  //endregion

  private val selectionStart: SuraAyah?
    // region Ayah selection
    get() {
      val currentSelection = readingEventPresenter.currentAyahSelection()
      return currentSelection.startSuraAyah()
    }

  private val selectionEnd: SuraAyah?
    get() {
      val currentSelection = readingEventPresenter.currentAyahSelection()
      return currentSelection.endSuraAyah()
    }

  val lastAudioRequest: AudioRequest?
    get() = audioStatusRepositoryBridge.audioRequest()

  fun endAyahMode() {
    readingEventPresenterBridge.clearSelectedAyah()
    slidingPanel.collapsePane()
  }

  //endregion
  private fun updateSelectedTranslationAyah(start: SuraAyah?) {
    val ayahTracker = resolveCurrentTracker()
    if (ayahTracker != null) {
      lastSelectedTranslationAyah = ayahTracker.getQuranAyahInfo(start!!.sura, start.ayah)
    }
  }

  private fun resolveCurrentTracker(): AyahTracker? {
    val position = viewPager.currentItem
    val f = pagerAdapter.getFragmentIfExists(position)
    return if (f is QuranPage && f.isVisible) {
      (f as QuranPage).getAyahTracker()
    } else {
      null
    }
  }

  private fun onAyahMenuAction(action: AyahMenuAction) {
    when (action) {
      is AyahMenuAction.Play -> {
        quranEventLogger.logAudioPlayback(
          QuranEventLogger.AudioPlaybackSource.AYAH,
          currentQariItem(), isDualPages, showingTranslation, isSplitScreen
        )
        playFromAyah(action.start.sura, action.start.ayah)
        toggleActionBarVisibility(true)
      }
      AyahMenuAction.ShowTranslation -> {
        showSlider(slidingPagerAdapter.getPagePosition(SlidingPagerAdapter.TRANSLATION_PAGE))
        return
      }
      AyahMenuAction.Recite -> {
        onEndSessionBackCallback.isEnabled = true
        pagerActivityRecitationPresenter.onRecitationPressed()
      }
      is AyahMenuAction.Copy -> shareAyah(action.start, action.end, isCopy = true)
      is AyahMenuAction.ShareLink -> shareAyahLink(action.start, action.end)
      is AyahMenuAction.ShareText -> shareAyah(action.start, action.end, isCopy = false)
      is AyahMenuAction.ShowReadingBookmarks -> showReadingBookmarkSheet(ReadingBookmarkTarget.Ayah(action.ayah))
      is AyahMenuAction.ShowCollections -> {
        val currentSelection = readingEventPresenter.currentAyahSelection()
        val start = currentSelection.startSuraAyah() ?: action.ayah
        val end = currentSelection.endSuraAyah() ?: action.ayah
        showAyahBookmarkSheet(start, end)
      }
      is AyahMenuAction.AddToHifz -> {
        showAddHifzSheet(action.start, action.end)
      }
      is AyahMenuAction.ShowNote -> {
        showAyahNoteSheet(action.start, action.end)
      }
      is AyahMenuAction.ShowMutashabihat -> {
        showMutashabihatSheet(action.ayah)
      }
    }
    endAyahMode()
  }

  private fun shareAyah(start: SuraAyah, end: SuraAyah, isCopy: Boolean) {
    val translation = if (showingTranslation && !translations.isNullOrEmpty()) {
      updateSelectedTranslationAyah(start)
      lastSelectedTranslationAyah
    } else null

    scope.launch {
      val result = ayahSharer.prepareText(this@PagerActivity, start, end, translation)
      if (!canShowUi()) return@launch
      when (result) {
        AyahShareText.MissingDatabase -> showGetRequiredFilesDialog()
        AyahShareText.Empty -> Unit
        is AyahShareText.Ready -> if (isCopy) {
          result.copyToClipboard(this@PagerActivity, getString(R.string.app_name))
          makeText(this@PagerActivity, ShareR.string.ayah_copied_popup, Toast.LENGTH_SHORT).show()
        } else {
          result.share(this@PagerActivity)
        }
      }
    }
  }

  fun shareAyahLink(start: SuraAyah, end: SuraAyah) {
    if (canShowUi()) ayahSharer.shareLink(this, start, end)
  }

  private fun showSlider(sliderPage: Int) {
    readingEventPresenterBridge.clearMenuForSelection()
    if (selectionStart == null && lastAudioRequest == null) {
      // start from the same ayah as the play button
      val page = currentPage
      readingEventPresenter.setDetailsPanelAyah(
        SuraAyah(quranDisplayData.safelyGetSuraOnPage(page), quranInfo.getFirstAyahOnPage(page))
      )
    }
    slidingPager.currentItem = sliderPage
    slidingPanel.showPane()
    // TODO there's got to be a better way than this hack
    // The issue is that smoothScrollTo returns if mCanSlide is false
    // and it's false when the panel is GONE and showPane only calls
    // requestLayout, and only in onLayout does mCanSlide become true.
    // So by posting this later it gives time for onLayout to run.
    handler.post { slidingPanel.expandPane() }
  }

  private fun promptForMultipleChoicePlay(
    page: Int, startSura: Int, startAyah: Int, startingSuraList: List<Int>
  ) {
    val adapter = ArrayAdapter<String>(this, android.R.layout.select_dialog_item)
    startingSuraList
      .map { quranDisplayData.getSuraName(this, it, false) }
      .onEach { adapter.add(it) }

    val suraList = if (startSura != startingSuraList[0]) {
      adapter.insert(getString(R.string.starting_page_label), 0)
      listOf(startSura) + startingSuraList
    } else {
      startingSuraList
    }

    val builder = AlertDialog.Builder(this)
      .setTitle(getString(R.string.playback_prompt_title))
      .setAdapter(adapter) { dialog: DialogInterface, i: Int ->
        if (i == 0) {
          playFromAyah(startSura, startAyah)
        } else {
          playFromAyah(suraList[i], 1)
        }
        dialog.dismiss()
        promptDialog = null
      }
    promptDialog = builder.create()
    promptDialog!!.show()
  }

  private inner class SlidingPanelListener : SlidingUpPanelLayout.PanelSlideListener {
    override fun onPanelSlide(panel: View, slideOffset: Float) {
    }

    override fun onPanelCollapsed(panel: View) {
      if (selectionStart != null) {
        endAyahMode()
      }
      slidingPanel.hidePane()
      readingEventPresenter.onPanelClosed()
      onClearAyahModeBackCallback.isEnabled = false
    }

    override fun onPanelExpanded(panel: View) {
      readingEventPresenter.onPanelOpened()
      onClearAyahModeBackCallback.isEnabled = true
    }

    override fun onPanelAnchored(panel: View) {
    }
  }

  companion object {
    private val PAGE_COLOR_PREFERENCES = setOf(
      Constants.PREF_PAGE_THEME,
      Constants.PREF_PAGE_APPEARANCE,
      Constants.PREF_APP_THEME,
      Constants.PREF_NIGHT_MODE_TEXT_BRIGHTNESS,
      Constants.PREF_NIGHT_MODE_BACKGROUND_BRIGHTNESS,
      Constants.PREF_USE_OLD_BACKGROUND
    )
    private val HAFIZ_PREFERENCES = setOf(
      Constants.PREF_HAFIZ_MODE,
      Constants.PREF_HAFIZ_MODE_TYPE,
      Constants.PREF_HAFIZ_SHOW_AYAH_NUMBERS,
      Constants.PREF_HAFIZ_FIRST_WORDS_COUNT,
      Constants.PREF_HAFIZ_COVER_STYLE
    )
    private const val AUDIO_DOWNLOAD_KEY = "AUDIO_DOWNLOAD_KEY"
    private const val LAST_READ_PAGE = "LAST_READ_PAGE"
    private const val LAST_READING_SESSION_ID = "LAST_READING_SESSION_ID"
    private const val LAST_READING_MODE_IS_TRANSLATION = "LAST_READING_MODE_IS_TRANSLATION"
    private const val LAST_ACTIONBAR_STATE = "LAST_ACTIONBAR_STATE"
    private const val LAST_FOLDING_STATE = "LAST_FOLDING_STATE"
    private const val LAST_KHATAM_SESSION = "LAST_KHATAM_SESSION"
    private const val MAX_HAFIZ_FIRST_WORDS = 5
    private const val KHATAM_DWELL_MS = 1_800L

    const val EXTRA_JUMP_TO_TRANSLATION: String = "jumpToTranslation"
    const val EXTRA_HIGHLIGHT_SURA: String = "highlightSura"
    const val EXTRA_HIGHLIGHT_AYAH: String = "highlightAyah"
    const val EXTRA_HIGHLIGHT_END_SURA: String = "highlightEndSura"
    const val EXTRA_HIGHLIGHT_END_AYAH: String = "highlightEndAyah"
    const val EXTRA_START_HIFZ_MODE: String = "startHifzMode"
    const val EXTRA_HIFZ_SCOPE_START_SURA: String = "hifzScopeStartSura"
    const val EXTRA_HIFZ_SCOPE_START_AYAH: String = "hifzScopeStartAyah"
    const val EXTRA_HIFZ_SCOPE_END_SURA: String = "hifzScopeEndSura"
    const val EXTRA_HIFZ_SCOPE_END_AYAH: String = "hifzScopeEndAyah"
    const val EXTRA_KHATAM_SESSION: String = "khatamSession"
    const val LAST_WAS_DUAL_PAGES: String = "wasDualPages"

    private const val DEFAULT_HIDE_AFTER_TIME: Long = 2000

    const val MSG_HIDE_ACTIONBAR: Int = 1

    // AYAH ACTION PANEL STUFF
    // Max height of sliding panel (% of screen)
    private const val PANEL_MAX_HEIGHT = 0.6f
  }
}
