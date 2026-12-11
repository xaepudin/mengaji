package com.quran.labs.androidquran.ayahsearch

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.data.source.PageProvider
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.QuranDataProvider
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.ui.TranslationManagerActivity
import com.quran.labs.androidquran.ui.collection.CollectionArabicStyle
import com.quran.labs.androidquran.ui.collection.CollectionDialogs
import com.quran.labs.androidquran.ui.collection.MushafAyahSnippetLoader
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranScreenInfo
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.QuranUtils
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.feature.share.R as ShareR
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Lafzi style ayah search: type how an ayah sounds (for example `bismillah`) and pick the ayah
 * from the result list to open it in the reader.
 *
 * Latin queries use Lafzi's phonetic trigram index. Arabic queries use the bundled FTS index.
 */
class AyahSearchActivity : AppCompatActivity() {

  @Inject lateinit var lafziSearchRepository: LafziSearchRepository
  @Inject lateinit var ayahSearchTranslationRepository: AyahSearchTranslationRepository
  @Inject lateinit var collectionDao: AyahCollectionDao
  @Inject lateinit var quranNavigatorFactory: QuranNavigator.Factory
  @Inject lateinit var pageProvider: PageProvider
  @Inject lateinit var quranFileUtils: QuranFileUtils
  @Inject lateinit var quranScreenInfo: QuranScreenInfo
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker

  private val quranNavigator by lazy { quranNavigatorFactory.create(this) }
  private lateinit var mushafSnippetLoader: MushafAyahSnippetLoader

  private enum class SearchMode {
    PHONETIC,
    TRANSLATION
  }

  private lateinit var modePhonetic: TextView
  private lateinit var modeTranslation: TextView
  private lateinit var filterChipsScroll: View
  private lateinit var searchInputLayout: TextInputLayout
  private lateinit var searchInput: TextInputEditText
  private lateinit var statusView: TextView
  private lateinit var initialState: View
  private lateinit var recentSection: View
  private lateinit var recentContainer: LinearLayout
  private lateinit var examplesSection: View
  private lateinit var examplesContainer: LinearLayout
  private lateinit var initialDownloadSection: View
  private lateinit var emptyState: View
  private lateinit var emptyText: TextView
  private lateinit var emptyTryNonVocal: TextView
  private lateinit var emptySecondaryCta: TextView
  private lateinit var progress: ProgressBar
  private lateinit var resultsList: RecyclerView
  private lateinit var adapter: AyahSearchAdapter

  private lateinit var chipVocal: TextView
  private lateinit var chipTranslation: TextView
  private lateinit var chipMushaf: TextView
  private lateinit var chipSimilarity: TextView
  private lateinit var chipSurahFilter: TextView

  private var searchMode = SearchMode.PHONETIC
  private var searchJob: Job? = null
  private var debounceJob: Job? = null
  private var translationJob: Job? = null
  private var lastQuery: String? = null
  private var isVocal = true
  private var showTranslation = true
  private var useMushaf = false
  private var showSimilarity = false
  private var selectedSurahFilter: Int? = null
  private var allResults: List<AyahSearchResult> = emptyList()
  private var translationsLoadedForQuery: String? = null
  private var suppressTextWatcher = false

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    (application as QuranApplication).applicationComponent.inject(this)
    setContentView(R.layout.activity_ayah_search)

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    modePhonetic = findViewById(R.id.mode_phonetic)
    modeTranslation = findViewById(R.id.mode_translation)
    filterChipsScroll = findViewById(R.id.filter_chips_scroll)
    searchInputLayout = findViewById(R.id.search_input_layout)
    searchInput = findViewById(R.id.search_input)
    statusView = findViewById(R.id.status_area)
    initialState = findViewById(R.id.initial_state)
    recentSection = findViewById(R.id.recent_section)
    recentContainer = findViewById(R.id.recent_queries_container)
    examplesSection = findViewById(R.id.examples_section)
    examplesContainer = findViewById(R.id.example_queries_container)
    initialDownloadSection = findViewById(R.id.initial_download_translations_section)
    emptyState = findViewById(R.id.empty_state)
    emptyText = findViewById(R.id.empty_text)
    emptyTryNonVocal = findViewById(R.id.empty_try_non_vocal)
    emptySecondaryCta = findViewById(R.id.empty_secondary_cta)
    progress = findViewById(R.id.search_progress)
    resultsList = findViewById(R.id.results_list)

    chipVocal = findViewById(R.id.chip_vocal_search)
    chipTranslation = findViewById(R.id.chip_show_translation)
    chipMushaf = findViewById(R.id.chip_mushaf_view)
    chipSimilarity = findViewById(R.id.chip_show_similarity)
    chipSurahFilter = findViewById(R.id.chip_surah_filter)

    searchMode = savedInstanceState?.getString(STATE_MODE)?.let {
      runCatching { SearchMode.valueOf(it) }.getOrNull()
    } ?: SearchMode.PHONETIC
    isVocal = savedInstanceState?.getBoolean(STATE_VOCAL)
      ?: quranSettings.isAyahSearchVocal()
    showTranslation = quranSettings.isAyahSearchShowTranslation()
    useMushaf = quranSettings.isAyahSearchUseMushaf()
    showSimilarity = quranSettings.isAyahSearchShowSimilarity()

    mushafSnippetLoader = MushafAyahSnippetLoader(
      pageProvider = pageProvider,
      quranFileUtils = quranFileUtils,
      quranScreenInfo = quranScreenInfo
    )

    adapter = AyahSearchAdapter(
      context = this,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      mushafSnippetLoader = mushafSnippetLoader,
      coroutineScope = lifecycleScope,
      onResultClick = ::openResult,
      onCopyClick = ::copyResult,
      onAddToCollectionClick = ::addResultToCollection
    )
    adapter.showTranslation = showTranslation
    adapter.showSimilarity = showSimilarity
    adapter.arabicStyle = if (useMushaf) CollectionArabicStyle.MUSHAF else CollectionArabicStyle.ME_QURAN
    resultsList.layoutManager = LinearLayoutManager(this)
    resultsList.adapter = adapter

    val root = findViewById<View>(R.id.root)
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        topMargin = insets.top
        leftMargin = insets.left
        rightMargin = insets.right
      }
      resultsList.setPadding(
        resultsList.paddingLeft,
        resultsList.paddingTop,
        resultsList.paddingRight,
        insets.bottom + dp(16)
      )
      windowInsets
    }

    setupModeToggle()
    setupFilterChips()
    setupInitialStateViews()
    setupSearchInput()
    prepareSearchDatabase()
    applyModeUi(rerunIfQueryPresent = false)

    val restoredQuery = savedInstanceState?.getString(STATE_QUERY)
      ?: extractSearchIntentQuery(intent)
    if (!restoredQuery.isNullOrBlank()) {
      setQueryTextWithoutDebounce(restoredQuery)
      submitSearch(restoredQuery, hideIme = false, saveToRecent = false)
    } else {
      resetToInitialState()
      focusSearchInput()
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    val query = extractSearchIntentQuery(intent)
    if (!query.isNullOrBlank()) {
      setQueryTextWithoutDebounce(query)
      submitSearch(query, hideIme = false, saveToRecent = true)
    }
  }

  private fun extractSearchIntentQuery(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEARCH) return null
    return intent.getStringExtra(SearchManager.QUERY)?.trim()?.takeIf { it.isNotEmpty() }
  }

  override fun onResume() {
    super.onResume()
    if (searchMode == SearchMode.TRANSLATION) {
      lifecycleScope.launch {
        val hasTranslations = ayahSearchTranslationRepository.hasDownloadedTranslation()
        if (searchMode == SearchMode.TRANSLATION) {
          initialDownloadSection.visibility = if (hasTranslations) View.GONE else View.VISIBLE
          if (hasTranslations && allResults.isEmpty() && !lastQuery.isNullOrBlank()) {
            rerunCurrentSearch()
          }
        }
      }
    }
  }

  override fun onDestroy() {
    if (::mushafSnippetLoader.isInitialized) {
      mushafSnippetLoader.clear()
    }
    super.onDestroy()
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    super.onCreateOptionsMenu(menu)
    menuInflater.inflate(R.menu.ayah_search_menu, menu)
    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    val isPhonetic = searchMode == SearchMode.PHONETIC
    menu.findItem(R.id.action_vocal_search)?.apply {
      isVisible = isPhonetic
      isChecked = isVocal
    }
    menu.findItem(R.id.action_show_translation)?.apply {
      isVisible = isPhonetic
      isChecked = showTranslation
    }
    menu.findItem(R.id.action_show_similarity)?.apply {
      isVisible = isPhonetic
      isChecked = showSimilarity
    }
    return super.onPrepareOptionsMenu(menu)
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    return when (item.itemId) {
      android.R.id.home -> {
        finish()
        true
      }

      R.id.action_vocal_search -> {
        toggleVocalSearch()
        true
      }

      R.id.action_show_translation -> {
        toggleShowTranslation()
        true
      }

      R.id.action_show_similarity -> {
        toggleShowSimilarity()
        true
      }

      else -> super.onOptionsItemSelected(item)
    }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putString(STATE_QUERY, lastQuery ?: searchInput.text?.toString())
    outState.putBoolean(STATE_VOCAL, isVocal)
    outState.putString(STATE_MODE, searchMode.name)
  }

  private fun setupModeToggle() {
    modePhonetic.setOnClickListener { switchSearchMode(SearchMode.PHONETIC) }
    modeTranslation.setOnClickListener { switchSearchMode(SearchMode.TRANSLATION) }
    findViewById<View>(R.id.initial_download_translations_button).setOnClickListener {
      startActivity(Intent(this, TranslationManagerActivity::class.java))
    }
  }

  private fun switchSearchMode(mode: SearchMode) {
    if (searchMode == mode) return
    searchMode = mode
    applyModeUi(rerunIfQueryPresent = true)
  }

  private fun applyModeUi(rerunIfQueryPresent: Boolean) {
    val isPhonetic = searchMode == SearchMode.PHONETIC
    styleModePill(modePhonetic, isPhonetic)
    styleModePill(modeTranslation, !isPhonetic)

    searchInputLayout.hint = getString(
      if (isPhonetic) R.string.ayah_search_hint else R.string.search_translation_hint
    )
    chipVocal.visibility = if (isPhonetic) View.VISIBLE else View.GONE
    chipTranslation.visibility = if (isPhonetic) View.VISIBLE else View.GONE
    chipMushaf.visibility = View.VISIBLE
    chipSimilarity.visibility = if (isPhonetic) View.VISIBLE else View.GONE
    filterChipsScroll.visibility = View.VISIBLE
    examplesSection.visibility = if (isPhonetic) View.VISIBLE else View.GONE

    adapter.showTranslation = if (isPhonetic) showTranslation else true
    adapter.showSimilarity = if (isPhonetic) showSimilarity else false
    invalidateOptionsMenu()

    if (!isPhonetic) {
      lifecycleScope.launch {
        val hasTranslations = ayahSearchTranslationRepository.hasDownloadedTranslation()
        if (searchMode == SearchMode.TRANSLATION) {
          initialDownloadSection.visibility = if (hasTranslations) View.GONE else View.VISIBLE
        }
      }
    } else {
      initialDownloadSection.visibility = View.GONE
    }

    if (rerunIfQueryPresent) {
      val currentText = searchInput.text?.toString()?.trim().orEmpty()
      if (currentText.length >= MIN_QUERY_LENGTH) {
        submitSearch(currentText, hideIme = false, saveToRecent = false)
      } else {
        resetToInitialState()
      }
    }
  }

  private fun styleModePill(pill: TextView, selected: Boolean) {
    if (selected) {
      pill.setBackgroundResource(R.drawable.chip_selected_background)
      pill.setTextColor(ContextCompat.getColor(this, R.color.accent_navy_gold))
    } else {
      pill.background = null
      pill.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
    }
  }

  private fun setupFilterChips() {
    chipVocal.setOnClickListener { toggleVocalSearch() }
    chipTranslation.setOnClickListener { toggleShowTranslation() }
    chipMushaf.setOnClickListener { toggleMushafView() }
    chipSimilarity.setOnClickListener { toggleShowSimilarity() }
    chipSurahFilter.setOnClickListener { showSurahFilterDialog() }
    emptyTryNonVocal.setOnClickListener {
      if (searchMode == SearchMode.PHONETIC && isVocal) {
        toggleVocalSearch()
      } else if (searchMode == SearchMode.TRANSLATION) {
        startActivity(Intent(this, TranslationManagerActivity::class.java))
      }
    }
    emptySecondaryCta.setOnClickListener {
      if (searchMode == SearchMode.PHONETIC) {
        switchSearchMode(SearchMode.TRANSLATION)
      } else {
        switchSearchMode(SearchMode.PHONETIC)
      }
    }
    updateFilterChipStyles()
  }

  private fun updateFilterChipStyles() {
    styleChip(chipVocal, isVocal)
    styleChip(chipTranslation, showTranslation)
    styleChip(chipMushaf, useMushaf)
    styleChip(chipSimilarity, showSimilarity)
    styleChip(chipSurahFilter, selectedSurahFilter != null)
  }

  private fun toggleMushafView() {
    useMushaf = !useMushaf
    quranSettings.setAyahSearchUseMushaf(useMushaf)
    adapter.arabicStyle = if (useMushaf) CollectionArabicStyle.MUSHAF else CollectionArabicStyle.ME_QURAN
    updateFilterChipStyles()
  }

  private fun styleChip(chip: TextView, selected: Boolean) {
    chip.setBackgroundResource(
      if (selected) R.drawable.chip_selected_background else R.drawable.chip_unselected_background
    )
    chip.setTextColor(
      ContextCompat.getColor(
        this,
        if (selected) R.color.accent_navy_gold else R.color.text_primary
      )
    )
  }

  private fun toggleVocalSearch() {
    isVocal = !isVocal
    quranSettings.setAyahSearchVocal(isVocal)
    updateFilterChipStyles()
    invalidateOptionsMenu()
    rerunCurrentSearch()
  }

  private fun toggleShowTranslation() {
    lifecycleScope.launch {
      val hasTranslation = ayahSearchTranslationRepository.hasDownloadedTranslation()
      if (!hasTranslation) {
        if (showTranslation) {
          showTranslation = false
          quranSettings.setAyahSearchShowTranslation(false)
          adapter.showTranslation = false
          updateFilterChipStyles()
          invalidateOptionsMenu()
        }
        Toast.makeText(
          this@AyahSearchActivity,
          R.string.no_translation_installed,
          Toast.LENGTH_SHORT
        ).show()
        return@launch
      }

      showTranslation = !showTranslation
      quranSettings.setAyahSearchShowTranslation(showTranslation)
      adapter.showTranslation = showTranslation
      updateFilterChipStyles()
      invalidateOptionsMenu()
      if (showTranslation) {
        val query = lastQuery
        if (query != null && allResults.isNotEmpty() && translationsLoadedForQuery != query) {
          loadTranslationsForCurrentResults(query, allResults)
        }
      }
    }
  }

  private fun showNoTranslationsSnackbar() {
    Snackbar.make(
      findViewById(R.id.root),
      R.string.ayah_search_no_translations,
      Snackbar.LENGTH_LONG
    )
      .setAction(R.string.ayah_search_download_translation) {
        startActivity(Intent(this, TranslationManagerActivity::class.java))
      }
      .show()
  }

  private fun toggleShowSimilarity() {
    showSimilarity = !showSimilarity
    quranSettings.setAyahSearchShowSimilarity(showSimilarity)
    adapter.showSimilarity = showSimilarity
    updateFilterChipStyles()
    invalidateOptionsMenu()
  }

  private fun setupInitialStateViews() {
    findViewById<View>(R.id.clear_recent_button).setOnClickListener {
      quranSettings.setAyahSearchRecentQueries("")
      renderRecentQueries()
    }
    renderRecentQueries()
    renderExampleQueries()
  }

  private fun renderRecentQueries() {
    val recents = loadRecentQueries()
    recentContainer.removeAllViews()
    if (recents.isEmpty()) {
      recentSection.visibility = View.GONE
      return
    }
    recentSection.visibility = View.VISIBLE
    buildChipRows(recentContainer, recents) { query ->
      setQueryTextWithoutDebounce(query)
      submitSearch(query, hideIme = true, saveToRecent = true)
    }
  }

  private fun renderExampleQueries() {
    examplesContainer.removeAllViews()
    val examples = listOf(
      "bismillah",
      "alhamdulillah",
      "allahu la ilaha",
      "rabbanaghfirlana",
      "الرحمن الرحيم"
    )
    buildChipRows(examplesContainer, examples) { example ->
      setQueryTextWithoutDebounce(example)
      submitSearch(example, hideIme = true, saveToRecent = true)
    }
  }

  private fun buildChipRows(
    parent: LinearLayout,
    items: List<String>,
    onClick: (String) -> Unit
  ) {
    // Simple 2-per-row or wrap-friendly horizontal rows without needing extra layout dependencies
    var currentRow: LinearLayout? = null
    var charsInRow = 0
    for (item in items) {
      if (currentRow == null || charsInRow + item.length > 26) {
        currentRow = LinearLayout(this).apply {
          orientation = LinearLayout.HORIZONTAL
          layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
          ).apply {
            bottomMargin = dp(8)
          }
        }
        parent.addView(currentRow)
        charsInRow = 0
      }
      val chip = TextView(this).apply {
        text = item
        textSize = 13.5f
        setTextColor(ContextCompat.getColor(this@AyahSearchActivity, R.color.text_primary))
        setBackgroundResource(R.drawable.chip_unselected_background)
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(7), dp(14), dp(7))
        isClickable = true
        isFocusable = true
        layoutParams = LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
          marginEnd = dp(8)
        }
        setOnClickListener { onClick(item) }
      }
      currentRow.addView(chip)
      charsInRow += item.length + 4
    }
  }

  /**
   * The database is copied out of the APK asset on first use. Start that while the user is still
   * typing so the first search does not have to wait for it.
   */
  private fun prepareSearchDatabase() {
    lifecycleScope.launch {
      try {
        lafziSearchRepository.warmUp()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Timber.w(exception, "Unable to prepare the ayah search database")
      }
    }
  }

  private fun setupSearchInput() {
    searchInput.setOnEditorActionListener { _, actionId, event ->
      if (actionId == EditorInfo.IME_ACTION_SEARCH ||
        (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER &&
          event.action == KeyEvent.ACTION_DOWN)
      ) {
        debounceJob?.cancel()
        submitSearch(hideIme = true, saveToRecent = true)
        true
      } else {
        false
      }
    }

    searchInput.doAfterTextChanged { editable ->
      if (suppressTextWatcher) return@doAfterTextChanged
      searchInputLayout.error = null
      val trimmed = editable?.toString()?.trim().orEmpty()
      debounceJob?.cancel()
      if (trimmed.isEmpty()) {
        searchJob?.cancel()
        translationJob?.cancel()
        resetToInitialState()
      } else if (trimmed.length >= MIN_QUERY_LENGTH) {
        debounceJob = lifecycleScope.launch {
          delay(LIVE_SEARCH_DEBOUNCE_MS)
          submitSearch(trimmed, hideIme = false, saveToRecent = false)
        }
      }
    }
  }

  private fun setQueryTextWithoutDebounce(text: String) {
    suppressTextWatcher = true
    try {
      searchInput.setText(text)
      searchInput.setSelection(text.length)
    } finally {
      suppressTextWatcher = false
    }
  }

  private fun rerunCurrentSearch() {
    val query = lastQuery ?: searchInput.text?.toString()?.trim()
    if (!query.isNullOrEmpty() && query.length >= MIN_QUERY_LENGTH) {
      submitSearch(query, hideIme = false, saveToRecent = false)
    }
  }

  private fun submitSearch(
    rawQuery: String? = searchInput.text?.toString(),
    hideIme: Boolean = true,
    saveToRecent: Boolean = true
  ) {
    val query = rawQuery?.trim().orEmpty()
    if (query.length < MIN_QUERY_LENGTH) {
      searchInputLayout.error = getString(R.string.ayah_search_query_too_short)
      return
    }

    searchInputLayout.error = null
    lastQuery = query
    selectedSurahFilter = null
    translationsLoadedForQuery = null
    if (hideIme) {
      hideKeyboard()
    }
    if (saveToRecent) {
      saveRecentQuery(query)
    }

    progress.visibility = View.VISIBLE
    initialState.visibility = View.GONE
    emptyState.visibility = View.GONE
    statusView.visibility = View.VISIBLE
    statusView.text = getString(R.string.ayah_search_searching)
    updateSurahFilterChip(emptyList())

    searchJob?.cancel()
    translationJob?.cancel()
    val activeMode = searchMode
    searchJob = lifecycleScope.launch {
      try {
        if (activeMode == SearchMode.PHONETIC) {
          val results = lafziSearchRepository.search(query, isVocal)
          allResults = results
          renderResults(query, results, activeMode)
          if (results.isNotEmpty() && showTranslation) {
            loadTranslationsForCurrentResults(query, results)
          }
        } else {
          val results = searchTranslations(query)
          allResults = results
          translationsLoadedForQuery = query
          renderResults(query, results, activeMode)
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Timber.e(exception, "Ayah search failed")
        renderError()
      }
    }
  }

  private suspend fun searchTranslations(query: String): List<AyahSearchResult> {
    val rawMatches = withContext(Dispatchers.IO) {
      val seen = HashSet<Long>()
      val list = ArrayList<Triple<Int, Int, String>>()
      contentResolver.query(
        QuranDataProvider.SEARCH_URI,
        null,
        null,
        arrayOf(query),
        null
      )?.use { cursor ->
        while (cursor.moveToNext() && list.size < MAX_TRANSLATION_RESULTS) {
          val sura = cursor.getInt(1)
          val ayah = cursor.getInt(2)
          val snippet = cursor.getString(3).orEmpty()
          val key = (sura.toLong() shl 16) or ayah.toLong()
          if (seen.add(key)) {
            list.add(Triple(sura, ayah, snippet))
          }
        }
      }
      list
    }
    if (rawMatches.isEmpty()) return emptyList()

    val ayahIds = rawMatches.map { (sura, ayah, _) -> quranInfo.getAyahId(sura, ayah) }
    val arabicById = lafziSearchRepository.ayahs(ayahIds).associateBy { it.ayahId }

    return withContext(Dispatchers.Default) {
      rawMatches.mapIndexed { index, (sura, ayah, snippet) ->
        val ayahId = ayahIds[index]
        val arabic = arabicById[ayahId]?.text.orEmpty()
        AyahSearchResult(
          ayahId = ayahId,
          sura = sura,
          ayah = ayah,
          arabicText = arabic,
          highlightRanges = emptyList(),
          relevance = 0,
          translation = snippet,
          translationSpanned = AyahSearchAdapter.parseTranslationHtml(snippet)
        )
      }
    }
  }

  private fun loadTranslationsForCurrentResults(
    query: String,
    results: List<AyahSearchResult>
  ) {
    translationJob?.cancel()
    translationJob = lifecycleScope.launch {
      try {
        val ids = results.map { it.ayahId }
        val translations = ayahSearchTranslationRepository.translationsFor(ids)
        if (translations.isEmpty() || lastQuery != query) return@launch
        val preParsed = withContext(Dispatchers.Default) {
          val map = HashMap<Int, CharSequence>(translations.size)
          for ((id, raw) in translations) {
            map[id] = AyahSearchAdapter.parseTranslationHtml(raw)
          }
          map
        }
        if (lastQuery != query) return@launch
        translationsLoadedForQuery = query
        allResults = allResults.map { item ->
          val raw = translations[item.ayahId]
          if (raw != null) {
            item.copy(translation = raw, translationSpanned = preParsed[item.ayahId])
          } else {
            item
          }
        }
        adapter.updateTranslations(translations, preParsed)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Timber.w(exception, "Unable to attach search translations")
      }
    }
  }

  private fun renderResults(
    query: String,
    results: List<AyahSearchResult>,
    mode: SearchMode
  ) {
    progress.visibility = View.GONE
    initialState.visibility = View.GONE
    if (results.isEmpty()) {
      adapter.clear()
      statusView.visibility = View.GONE
      emptyState.visibility = View.VISIBLE
      updateSurahFilterChip(emptyList())
      if (mode == SearchMode.PHONETIC) {
        emptyText.text = getString(R.string.ayah_search_no_results, query)
        val showFlexibleFallback = isVocal && query.all { it.code < 0x80 }
        emptyTryNonVocal.setText(R.string.ayah_search_try_flexible_vowels)
        emptyTryNonVocal.visibility = if (showFlexibleFallback) View.VISIBLE else View.GONE
        emptySecondaryCta.setText(R.string.search_try_translation_mode)
        emptySecondaryCta.visibility = View.VISIBLE
      } else {
        emptySecondaryCta.visibility = View.GONE
        emptyText.text = getString(R.string.ayah_search_no_results, query)
        emptyTryNonVocal.visibility = View.GONE
        lifecycleScope.launch {
          val hasTranslations = ayahSearchTranslationRepository.hasDownloadedTranslation()
          if (searchMode == SearchMode.TRANSLATION && allResults.isEmpty()) {
            if (!hasTranslations && !QuranUtils.doesStringContainArabic(query)) {
              emptyText.setText(R.string.ayah_search_no_translations)
              emptyTryNonVocal.setText(R.string.search_translation_empty_cta)
              emptyTryNonVocal.visibility = View.VISIBLE
            }
          }
        }
      }
      return
    }

    updateSurahFilterChip(results)
    applySurahFilterAndDisplay(scrollToTop = true)
  }

  private fun updateSurahFilterChip(results: List<AyahSearchResult>) {
    val distinctSurahs = results.map { it.sura }.distinct()
    if (distinctSurahs.size <= 1) {
      selectedSurahFilter = null
      chipSurahFilter.visibility = View.GONE
      filterChipsScroll.visibility = if (searchMode == SearchMode.PHONETIC) View.VISIBLE else View.GONE
      updateFilterChipStyles()
      return
    }
    chipSurahFilter.visibility = View.VISIBLE
    filterChipsScroll.visibility = View.VISIBLE
    val activeSurah = selectedSurahFilter
    chipSurahFilter.text = if (activeSurah == null) {
      getString(R.string.ayah_search_all_surahs_count, distinctSurahs.size)
    } else {
      quranDisplayData.getSuraName(this, activeSurah, false)
    }
    updateFilterChipStyles()
  }

  private fun showSurahFilterDialog() {
    if (allResults.isEmpty()) return
    val countsBySurah = LinkedHashMap<Int, Int>()
    for (r in allResults) {
      countsBySurah[r.sura] = (countsBySurah[r.sura] ?: 0) + 1
    }
    val surahIds = countsBySurah.keys.toList()
    val labels = buildList {
      add("${getString(R.string.ayah_search_all_surahs)} (${allResults.size})")
      for (sura in surahIds) {
        val name = quranDisplayData.getSuraName(this@AyahSearchActivity, sura, false)
        add("$sura. $name (${countsBySurah[sura]})")
      }
    }
    AlertDialog.Builder(this)
      .setTitle(R.string.ayah_search_filter_surah)
      .setItems(labels.toTypedArray()) { _, which ->
        selectedSurahFilter = if (which == 0) null else surahIds[which - 1]
        updateSurahFilterChip(allResults)
        applySurahFilterAndDisplay(scrollToTop = true)
      }
      .show()
  }

  private fun applySurahFilterAndDisplay(scrollToTop: Boolean) {
    val activeSurah = selectedSurahFilter
    val visibleResults = if (activeSurah == null) {
      allResults
    } else {
      allResults.filter { it.sura == activeSurah }
    }
    adapter.submitItems(visibleResults)
    statusView.visibility = View.VISIBLE
    statusView.text = resources.getQuantityString(
      R.plurals.ayah_search_result_count,
      visibleResults.size,
      visibleResults.size
    )
    emptyState.visibility = View.GONE
    if (scrollToTop) {
      resultsList.scrollToPosition(0)
    }
  }

  private fun renderError() {
    progress.visibility = View.GONE
    initialState.visibility = View.GONE
    statusView.visibility = View.VISIBLE
    statusView.text = getString(R.string.ayah_search_error)
    emptyState.visibility = View.GONE
  }

  private fun resetToInitialState() {
    lastQuery = null
    selectedSurahFilter = null
    translationsLoadedForQuery = null
    allResults = emptyList()
    progress.visibility = View.GONE
    adapter.clear()
    statusView.visibility = View.VISIBLE
    statusView.text = getString(
      if (searchMode == SearchMode.PHONETIC) {
        R.string.ayah_search_initial
      } else {
        R.string.search_translation_initial
      }
    )
    emptyState.visibility = View.GONE
    initialState.visibility = View.VISIBLE
    updateSurahFilterChip(emptyList())
    renderRecentQueries()
  }

  private fun copyResult(result: AyahSearchResult) {
    val suraName = quranDisplayData.getSuraName(this, result.sura, false)
    val reference = "$suraName ${result.sura}:${result.ayah}"
    val body = buildString {
      append(result.arabicText)
      val includeTranslation = searchMode == SearchMode.TRANSLATION || showTranslation
      if (includeTranslation && !result.translation.isNullOrBlank()) {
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

  private fun addResultToCollection(result: AyahSearchResult) {
    val ayah = SuraAyah(result.sura, result.ayah)
    CollectionDialogs.showAddToCollection(
      activity = this,
      dao = collectionDao,
      quranDisplayData = quranDisplayData,
      start = ayah,
      end = ayah
    ) { collection ->
      Toast.makeText(
        this,
        getString(R.string.collection_added, collection.name),
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  private fun loadRecentQueries(): List<String> {
    val raw = quranSettings.ayahSearchRecentQueries
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(RECENT_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
  }

  private fun saveRecentQuery(query: String) {
    val updated = ArrayList<String>(MAX_RECENT_QUERIES)
    updated.add(query)
    for (existing in loadRecentQueries()) {
      if (!existing.equals(query, ignoreCase = true) && updated.size < MAX_RECENT_QUERIES) {
        updated.add(existing)
      }
    }
    quranSettings.setAyahSearchRecentQueries(updated.joinToString(RECENT_SEPARATOR))
  }

  private fun focusSearchInput() {
    searchInput.requestFocus()
    searchInput.post {
      val inputMethodManager = getSystemService(InputMethodManager::class.java)
      inputMethodManager?.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
    }
  }

  private fun hideKeyboard() {
    val inputMethodManager = getSystemService(InputMethodManager::class.java)
    inputMethodManager?.hideSoftInputFromWindow(searchInput.windowToken, 0)
    searchInput.clearFocus()
  }

  private fun openResult(result: AyahSearchResult) {
    val query = lastQuery
    if (!query.isNullOrBlank()) {
      saveRecentQuery(query)
    }
    hideKeyboard()
    val openInTranslation = searchMode == SearchMode.TRANSLATION &&
      !QuranUtils.doesStringContainArabic(query)
    if (canOpenReaderDirectly()) {
      quranNavigator.jumpTo(
        SuraAyah(result.sura, result.ayah),
        showTranslation = openInTranslation
      )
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

  private companion object {
    const val MIN_QUERY_LENGTH = 3
    const val LIVE_SEARCH_DEBOUNCE_MS = 280L
    const val MAX_RECENT_QUERIES = 8
    const val MAX_TRANSLATION_RESULTS = 250
    const val RECENT_SEPARATOR = "\n"
    const val STATE_QUERY = "STATE_QUERY"
    const val STATE_VOCAL = "STATE_VOCAL"
    const val STATE_MODE = "STATE_MODE"
  }
}
