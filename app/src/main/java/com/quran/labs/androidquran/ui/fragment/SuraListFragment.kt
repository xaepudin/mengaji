package com.quran.labs.androidquran.ui.fragment

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.quran.data.core.QuranInfo
import com.quran.data.dao.ReadingBookmarksDao
import com.quran.data.model.bookmark.EmptyReadingBookmark
import com.quran.data.model.bookmark.ReadingBookmark
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.data.Constants.JUZ2_COUNT
import com.quran.labs.androidquran.data.Constants.SURAS_COUNT
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.khatam.KhatamPlanRepository
import com.quran.labs.androidquran.ui.QuranActivity
import com.quran.labs.androidquran.ui.khatam.KhatamPlanSection
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter.QuranTouchListener
import com.quran.labs.androidquran.ui.helpers.QuranRow
import com.quran.labs.androidquran.ui.helpers.QuranRowFactory
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.QuranUtils
import com.quran.labs.androidquran.view.FastScrollerView
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.Normalizer

class SuraListFragment : Fragment(), QuranTouchListener {

  @Inject
  lateinit var quranInfo: QuranInfo

  @Inject
  lateinit var quranDisplayData: QuranDisplayData

  @Inject
  lateinit var quranSettings: QuranSettings

  @Inject
  lateinit var readingBookmarksDao: ReadingBookmarksDao

  @Inject
  lateinit var quranRowFactory: QuranRowFactory

  @Inject
  lateinit var khatamPlanRepository: KhatamPlanRepository

  private lateinit var recyclerView: RecyclerView
  private lateinit var fastScroller: FastScrollerView
  private lateinit var filterInput: EditText
  private lateinit var filterClear: ImageButton
  private lateinit var emptyListView: TextView
  private lateinit var khatamPlanCard: ComposeView
  private var numberOfPages = 0
  private var latestReadingPageCache = 1
  private var showSuraTranslatedName = false
  private var readingBookmarks: List<ReadingBookmark> = emptyList()
  private var filterQuery: String = ""
  private var displayedRows: Array<QuranRow> = emptyArray()

  override fun onAttach(context: Context) {
    super.onAttach(context)
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
    numberOfPages = quranInfo.numberOfPages
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View {
    val view: View = inflater.inflate(R.layout.quran_sura_list, container, false)
    recyclerView = view.findViewById(R.id.recycler_view)
    fastScroller = view.findViewById(R.id.fast_scroller)
    filterInput = view.findViewById(R.id.sura_filter_input)
    filterClear = view.findViewById(R.id.sura_filter_clear)
    emptyListView = view.findViewById(R.id.empty_list)
    khatamPlanCard = view.findViewById(R.id.khatam_plan_card)
    showSuraTranslatedName = quranSettings.isShowSuraTranslatedName

    khatamPlanCard.setContent {
      QuranTheme {
        KhatamPlanSection(
          repository = khatamPlanRepository,
          totalPages = numberOfPages.coerceAtLeast(1),
          latestReadingPage = { latestReadingPageCache },
          onContinueReading = { page ->
            (activity as? QuranActivity)?.jumpToKhatam(page)
          }
        )
      }
    }
    updateKhatamPlanVisibility()

    displayedRows = getSuraList()
    val quranListAdapter = QuranListAdapter(requireActivity(), recyclerView, displayedRows, false)
    quranListAdapter.setQuranTouchListener(this)
    recyclerView.apply {
      layoutManager = LinearLayoutManager(context)
      itemAnimator = DefaultItemAnimator()
      adapter = quranListAdapter
      addOnScrollListener(object : RecyclerView.OnScrollListener() {
        override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
          if (newState == RecyclerView.SCROLL_STATE_DRAGGING && filterInput.hasFocus()) {
            hideKeyboard()
          }
        }
      })
    }

    fastScroller.attachToRecyclerView(recyclerView) { position ->
      val row = displayedRows.getOrNull(position) ?: return@attachToRecyclerView null
      when {
        row.sura > 0 -> {
          val cleanName = row.text
            .removePrefix("Surah ")
            .removePrefix("Surat ")
            .trim()
          "${QuranUtils.getLocalizedNumber(row.sura)} · $cleanName"
        }
        row.isHeader -> row.text
        else -> null
      }
    }

    filterInput.addTextChangedListener(object : TextWatcher {
      override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
      override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
      override fun afterTextChanged(s: Editable?) {
        val next = s?.toString().orEmpty()
        filterClear.visibility = if (next.isNotEmpty()) View.VISIBLE else View.GONE
        if (next != filterQuery) {
          filterQuery = next
          updateSuraList()
          if (next.isNotBlank()) {
            recyclerView.scrollToPosition(0)
          }
        }
        updateKhatamPlanVisibility()
      }
    })
    filterInput.setOnEditorActionListener { _, actionId, _ ->
      if (actionId == EditorInfo.IME_ACTION_SEARCH) {
        hideKeyboard()
        true
      } else {
        false
      }
    }
    filterClear.setOnClickListener {
      filterInput.setText("")
      hideKeyboard()
    }

    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        readingBookmarksDao.readingBookmarksFlow()
          .distinctUntilChanged()
          .collect { updateReadingBookmarks(it) }
      }
    }

    ViewCompat.setOnApplyWindowInsetsListener(recyclerView) { view, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      recyclerView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        // top, left, right are handled by QuranActivity
        view.setPadding(0, view.paddingTop, 0, insets.bottom)
      }
      fastScroller.setBottomInsetPx(insets.bottom)

      // if we return WindowInsetsCompat.CONSUMED, the SnackBar won't
      // be properly positioned on Android 29 and below (will be under
      // the navigation bar).
      windowInsets
    }
    return view
  }

  override fun onResume() {
    super.onResume()
    updateKhatamPlanVisibility()
    if (quranSettings.isShowKhatamPlan) {
      khatamPlanRepository.currentState()
    }
    val activity = requireActivity()
    if (activity is QuranActivity) {
      val newValueOfShowSuraTranslatedName = quranSettings.isShowSuraTranslatedName
      if (showSuraTranslatedName != newValueOfShowSuraTranslatedName) {
        showHideSuraTranslatedName()
        showSuraTranslatedName = newValueOfShowSuraTranslatedName
      }
      viewLifecycleOwner.lifecycleScope.launch {
        readingBookmarks = placedReadingBookmarks(readingBookmarksDao.readingBookmarks())
        updateSuraList()
        val recentPage = activity.latestPage()
        if (recentPage != Constants.NO_PAGE) {
          latestReadingPageCache = recentPage
        }
        if (filterQuery.isBlank()) {
          if (recentPage != Constants.NO_PAGE) {
            val sura = quranDisplayData.safelyGetSuraOnPage(recentPage)
            val juz = quranInfo.getJuzFromPage(recentPage)
            val position = sura + juz - 1 + readingBookmarkOffset()
            recyclerView.scrollToPosition(position)
          }
        }
      }

      if (QuranUtils.isRtl()) {
        updateScrollBarPositionHoneycomb()
      }
    }
  }

  private fun updateScrollBarPositionHoneycomb() {
    recyclerView.verticalScrollbarPosition = View.SCROLLBAR_POSITION_LEFT
  }

  private fun getSuraList(): Array<QuranRow> {
    val activity: Activity = requireActivity()
    val wantPrefix = activity.resources.getBoolean(R.bool.show_surat_prefix)
    val wantTranslation = quranSettings.isShowSuraTranslatedName
    val normalizedQuery = normalizeQuery(filterQuery)

    if (normalizedQuery.isNotEmpty()) {
      val juzMatch = Regex("^juz\\s*(\\d{1,2})$").matchEntire(normalizedQuery)
        ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..JUZ2_COUNT }
      val matches = ArrayList<QuranRow>()
      for (sura in 1..SURAS_COUNT) {
        val page = quranInfo.getPageNumberForSura(sura)
        val displayName = quranDisplayData.getSuraName(activity, sura, wantPrefix, wantTranslation)
        val plainName = quranDisplayData.getSuraName(activity, sura, false, true)
        val isMatch = if (juzMatch != null) {
          val startPage = quranInfo.getStartingPageForJuz(juzMatch)
          val endPage = if (juzMatch < JUZ2_COUNT) {
            quranInfo.getStartingPageForJuz(juzMatch + 1) - 1
          } else {
            numberOfPages
          }
          page in startPage..endPage
        } else {
          sura.toString().contains(normalizedQuery) ||
            normalizeQuery(displayName).contains(normalizedQuery) ||
            normalizeQuery(plainName).contains(normalizedQuery)
        }
        if (isMatch) {
          matches += QuranRow.Builder()
            .withText(displayName)
            .withMetadata(quranDisplayData.getSuraListMetaString(activity, sura))
            .withSura(sura)
            .withPage(page)
            .build()
        }
      }
      return matches.toTypedArray()
    }

    var next: Int
    var pos = 0
    var sura = 1
    val readingBookmarks = readingBookmarks
    val elements = arrayOfNulls<QuranRow>(SURAS_COUNT + JUZ2_COUNT + readingBookmarkOffset())

    if (readingBookmarks.isNotEmpty()) {
      elements[pos++] = quranRowFactory.fromReadingBookmarkHeader(activity, readingBookmarks.size)
      for (readingBookmark in readingBookmarks) {
        elements[pos++] = quranRowFactory.fromReadingBookmark(activity, readingBookmark)
      }
    }

    for (juz in 1..JUZ2_COUNT) {
      val headerTitle = activity.getString(
        R.string.juz2_description,
        QuranUtils.getLocalizedNumber(juz)
      )
      val headerBuilder = QuranRow.Builder()
        .withType(QuranRow.HEADER)
        .withText(headerTitle)
        .withPage(quranInfo.getStartingPageForJuz(juz))
      elements[pos++] = headerBuilder.build()
      next = if (juz == JUZ2_COUNT) {
        numberOfPages + 1
      } else quranInfo.getStartingPageForJuz(juz + 1)

      while (sura <= SURAS_COUNT && quranInfo.getPageNumberForSura(sura) < next) {
        val builder = QuranRow.Builder()
          .withText(quranDisplayData.getSuraName(activity, sura, wantPrefix, wantTranslation))
          .withMetadata(quranDisplayData.getSuraListMetaString(activity, sura))
          .withSura(sura)
          .withPage(quranInfo.getPageNumberForSura(sura))
        elements[pos++] = builder.build()
        sura++
      }
    }
    return elements.filterNotNull().toTypedArray()
  }

  private fun normalizeQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
    return DIACRITICS_REGEX.replace(decomposed, "")
      .replace("-", " ")
      .replace("'", "")
      .replace("’", "")
      .replace("‘", "")
      .replace(WHITESPACE_REGEX, " ")
      .trim()
  }

  private fun hideKeyboard() {
    filterInput.clearFocus()
    val imm = context?.getSystemService(InputMethodManager::class.java)
    imm?.hideSoftInputFromWindow(filterInput.windowToken, 0)
  }

  private fun updateKhatamPlanVisibility() {
    if (!::khatamPlanCard.isInitialized) return
    val visible = quranSettings.isShowKhatamPlan && filterQuery.isBlank()
    khatamPlanCard.visibility = if (visible) View.VISIBLE else View.GONE
  }

  private fun showHideSuraTranslatedName() {
    updateSuraList()
  }

  private fun updateReadingBookmarks(readingBookmarks: List<ReadingBookmark>) {
    val placed = placedReadingBookmarks(readingBookmarks)
    if (this.readingBookmarks != placed) {
      this.readingBookmarks = placed
      updateSuraList()
    }
  }

  private fun placedReadingBookmarks(
    readingBookmarks: List<ReadingBookmark>
  ): List<ReadingBookmark> {
    return readingBookmarks
      .filterNot { readingBookmark -> readingBookmark is EmptyReadingBookmark }
      .sortedBy { readingBookmark -> readingBookmark.slot }
  }

  private fun updateSuraList() {
    displayedRows = getSuraList()
    (recyclerView.adapter as QuranListAdapter).setElements(displayedRows)
    emptyListView.visibility = if (displayedRows.isEmpty()) View.VISIBLE else View.GONE
    fastScroller.refresh()
  }

  private fun readingBookmarkOffset(): Int {
    return if (readingBookmarks.isEmpty()) 0 else readingBookmarks.size + 1
  }

  override fun onClick(row: QuranRow, position: Int) {
    val activity = activity as? QuranActivity
    if (activity != null && row.page != 0) {
      activity.jumpTo(row)
    }
  }

  override fun onLongClick(row: QuranRow, position: Int): Boolean {
    return false
  }

  companion object {
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun newInstance(): SuraListFragment = SuraListFragment()
  }
}
