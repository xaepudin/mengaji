package com.quran.labs.androidquran.ui.collection

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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
import androidx.lifecycle.lifecycleScope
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
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.feature.share.R as ShareR
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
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
 * with live controls for mode, translation, text size, and quick entry navigation.
 */
class CollectionReadingActivity : AppCompatActivity() {

  @Inject lateinit var collectionDao: AyahCollectionDao
  @Inject lateinit var lafziSearchRepository: LafziSearchRepository
  @Inject lateinit var translationRepository: AyahSearchTranslationRepository
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranNavigatorFactory: QuranNavigator.Factory
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker

  private val quranNavigator by lazy { quranNavigatorFactory.create(this) }

  private lateinit var readingList: RecyclerView
  private lateinit var layoutManager: LinearLayoutManager
  private lateinit var adapter: AyahSearchAdapter
  private lateinit var progress: ProgressBar
  private lateinit var emptyView: View
  private lateinit var chipMode: TextView
  private lateinit var chipTranslation: TextView
  private lateinit var chipTextSmaller: TextView
  private lateinit var chipTextLarger: TextView
  private lateinit var chipJumpEntry: TextView

  private var collectionId: Long = -1
  private var showTranslation = true
  private var continuousAyahs = false
  private var textSizeSp = 24
  private var translationsLoaded = false
  private var loadedIds: List<Int> = emptyList()
  private var orderedGroups: List<AyahGroupHeader> = emptyList()
  private var entryByFirstAyahId: Map<Int, AyahCollectionEntry> = emptyMap()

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

    showTranslation = quranSettings.isCollectionReadingShowTranslation()
    continuousAyahs = quranSettings.isCollectionReadingContinuous()
    textSizeSp = quranSettings.collectionReadingTextSize.coerceIn(MIN_TEXT_SIZE_SP, MAX_TEXT_SIZE_SP)

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    readingList = findViewById(R.id.reading_list)
    progress = findViewById(R.id.reading_progress)
    emptyView = findViewById(R.id.reading_empty)
    chipMode = findViewById(R.id.chip_reading_mode)
    chipTranslation = findViewById(R.id.chip_reading_translation)
    chipTextSmaller = findViewById(R.id.chip_text_smaller)
    chipTextLarger = findViewById(R.id.chip_text_larger)
    chipJumpEntry = findViewById(R.id.chip_jump_entry)

    adapter = AyahSearchAdapter(
      context = this,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      showPageNumber = false,
      onResultClick = ::openResultOrEntry,
      onCopyClick = ::copyAyah,
      onGroupOpenClick = ::openEntryRange
    )
    adapter.showTranslation = showTranslation
    adapter.showContinuous = continuousAyahs
    adapter.arabicTextSizeSp = textSizeSp.toFloat()

    layoutManager = LinearLayoutManager(this)
    readingList.layoutManager = layoutManager
    readingList.adapter = adapter

    setupControlsBar()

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
      readingList.setPadding(
        readingList.paddingLeft,
        readingList.paddingTop,
        readingList.paddingRight,
        insets.bottom + dp(24)
      )
      windowInsets
    }

    loadCollection()
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    menuInflater.inflate(R.menu.collection_reading_menu, menu)
    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    menu.findItem(R.id.action_toggle_translation)?.title = getString(
      if (showTranslation) {
        R.string.collection_reading_hide_translation
      } else {
        R.string.collection_reading_show_translation
      }
    )
    menu.findItem(R.id.action_toggle_continuous)?.title = getString(
      if (continuousAyahs) {
        R.string.collection_reading_show_cards
      } else {
        R.string.collection_reading_show_continuous
      }
    )
    return super.onPrepareOptionsMenu(menu)
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    when (item.itemId) {
      android.R.id.home -> {
        finish()
        return true
      }

      R.id.action_toggle_translation -> {
        toggleTranslation()
        return true
      }

      R.id.action_toggle_continuous -> {
        toggleContinuousMode()
        return true
      }
    }
    return super.onOptionsItemSelected(item)
  }

  private fun setupControlsBar() {
    chipMode.setOnClickListener { toggleContinuousMode() }
    chipTranslation.setOnClickListener { toggleTranslation() }
    chipTextSmaller.setOnClickListener { adjustTextSize(-2) }
    chipTextLarger.setOnClickListener { adjustTextSize(2) }
    chipJumpEntry.setOnClickListener { showJumpToEntryDialog() }
    updateControlsBarState()
  }

  private fun updateControlsBarState() {
    chipMode.text = getString(
      if (continuousAyahs) {
        R.string.collection_reading_mode_continuous
      } else {
        R.string.collection_reading_mode_cards
      }
    )
    styleChip(chipMode, continuousAyahs)
    styleChip(chipTranslation, showTranslation)
    chipTextSmaller.alpha = if (textSizeSp <= MIN_TEXT_SIZE_SP) 0.4f else 1f
    chipTextLarger.alpha = if (textSizeSp >= MAX_TEXT_SIZE_SP) 0.4f else 1f
    chipJumpEntry.visibility = if (orderedGroups.size >= 2) View.VISIBLE else View.GONE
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

  private fun toggleContinuousMode() {
    continuousAyahs = !continuousAyahs
    quranSettings.setCollectionReadingContinuous(continuousAyahs)
    adapter.showContinuous = continuousAyahs
    updateControlsBarState()
    invalidateOptionsMenu()
  }

  private fun toggleTranslation() {
    showTranslation = !showTranslation
    quranSettings.setCollectionReadingShowTranslation(showTranslation)
    adapter.showTranslation = showTranslation
    updateControlsBarState()
    invalidateOptionsMenu()
    if (showTranslation && !translationsLoaded && loadedIds.isNotEmpty()) {
      lazyLoadTranslations()
    }
  }

  private fun adjustTextSize(deltaSp: Int) {
    val next = (textSizeSp + deltaSp).coerceIn(MIN_TEXT_SIZE_SP, MAX_TEXT_SIZE_SP)
    if (next == textSizeSp) return
    textSizeSp = next
    quranSettings.setCollectionReadingTextSize(textSizeSp)
    adapter.arabicTextSizeSp = textSizeSp.toFloat()
    updateControlsBarState()
  }

  private fun showJumpToEntryDialog() {
    if (orderedGroups.size < 2) return
    val labels = orderedGroups.mapIndexed { index, group ->
      val prefix = "${index + 1}. ${group.name}"
      if (group.name == group.range) prefix else "$prefix\n${group.range}"
    }
    AlertDialog.Builder(this)
      .setTitle(R.string.collection_reading_jump_entry)
      .setItems(labels.toTypedArray()) { _, which ->
        val position = adapter.positionForGroup(which)
        layoutManager.scrollToPositionWithOffset(position, 0)
      }
      .show()
  }

  private fun loadCollection() {
    lifecycleScope.launch {
      val initialShowTranslation = showTranslation
      val loaded = try {
        withContext(Dispatchers.IO) {
          val collection = collectionDao.collection(collectionId)
            ?: return@withContext null
          val entries = collectionDao.entries(collectionId)
          val ayahEntries = collectAyahIds(entries)
          val ids = ayahEntries.keys.toList()
          if (ids.isEmpty()) {
            return@withContext CollectionReadingData(
              collection = collection,
              ids = emptyList(),
              results = emptyList(),
              groupHeaders = emptyMap(),
              orderedGroups = emptyList(),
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
                  )
                )
                groupHeaders[results.size] = header
                orderedGroups += header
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
      entryByFirstAyahId = loaded.entryByFirstAyahId
      translationsLoaded = loaded.translationsLoaded
      showCollectionTitle(loaded.collection, loaded.orderedGroups.size, loaded.results.size)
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
