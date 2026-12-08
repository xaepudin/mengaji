package com.quran.labs.androidquran.ui.hafiz

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.quran.data.core.QuranInfo
import com.quran.data.model.Page
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.HifzProgressDao
import com.quran.mobile.collection.model.HifzPageStatus
import com.quran.mobile.collection.model.MemorizedPage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

/**
 * Calm, page-based Hifz memorization tracker & Muraja'ah review queue.
 */
class HifzTrackerActivity : AppCompatActivity() {

  @Inject lateinit var hifzProgressDao: HifzProgressDao
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranNavigatorFactory: QuranNavigator.Factory
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker

  private val quranNavigator by lazy { quranNavigatorFactory.create(this) }

  private lateinit var summaryPages: TextView
  private lateinit var summarySub: TextView
  private lateinit var overallProgress: LinearProgressIndicator
  private lateinit var tabDue: TextView
  private lateinit var tabJuz: TextView
  private lateinit var tabSura: TextView
  private lateinit var listView: RecyclerView
  private lateinit var emptyView: TextView

  private val adapter = TrackerAdapter()
  private var currentTab = Tab.DUE
  private var pagesByNumber: Map<Int, MemorizedPage> = emptyMap()

  private enum class Tab { DUE, JUZ, SURA }

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    (application as QuranApplication).applicationComponent.inject(this)
    setContentView(R.layout.activity_hifz_tracker)

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    summaryPages = findViewById(R.id.hifz_summary_pages)
    summarySub = findViewById(R.id.hifz_summary_sub)
    overallProgress = findViewById(R.id.hifz_overall_progress)
    tabDue = findViewById(R.id.hifz_tab_due)
    tabJuz = findViewById(R.id.hifz_tab_juz)
    tabSura = findViewById(R.id.hifz_tab_sura)
    listView = findViewById(R.id.hifz_tracker_list)
    emptyView = findViewById(R.id.hifz_tracker_empty)

    val totalPages = quranInfo.numberOfPages
    overallProgress.max = totalPages

    findViewById<View>(R.id.hifz_mark_range_button).setOnClickListener {
      HifzReviewDialogs.showMarkRangeDialog(this, hifzProgressDao, totalPages)
    }

    tabDue.setOnClickListener { selectTab(Tab.DUE) }
    tabJuz.setOnClickListener { selectTab(Tab.JUZ) }
    tabSura.setOnClickListener { selectTab(Tab.SURA) }

    listView.layoutManager = LinearLayoutManager(this)
    listView.adapter = adapter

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
      listView.setPadding(
        listView.paddingLeft,
        listView.paddingTop,
        listView.paddingRight,
        insets.bottom + (24 * resources.displayMetrics.density).toInt()
      )
      windowInsets
    }

    updateTabStyles()
    observeProgress()
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    if (item.itemId == android.R.id.home) {
      finish()
      return true
    }
    return super.onOptionsItemSelected(item)
  }

  private fun selectTab(tab: Tab) {
    if (currentTab == tab) return
    currentTab = tab
    updateTabStyles()
    renderList()
  }

  private fun updateTabStyles() {
    styleTab(tabDue, currentTab == Tab.DUE)
    styleTab(tabJuz, currentTab == Tab.JUZ)
    styleTab(tabSura, currentTab == Tab.SURA)
  }

  private fun styleTab(view: TextView, selected: Boolean) {
    view.setBackgroundResource(
      if (selected) R.drawable.chip_selected_background else R.drawable.chip_unselected_background
    )
    view.setTextColor(
      ContextCompat.getColor(
        this,
        if (selected) R.color.accent_navy_gold else R.color.text_primary
      )
    )
  }

  private fun observeProgress() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        hifzProgressDao.pagesFlow().collect { pages ->
          pagesByNumber = pages.associateBy { it.page }
          renderSummary()
          renderList()
        }
      }
    }
  }

  private fun renderSummary() {
    val totalPages = quranInfo.numberOfPages.coerceAtLeast(1)
    val now = System.currentTimeMillis()
    val memorizedCount = pagesByNumber.values.count { it.status == HifzPageStatus.MEMORIZED }
    val learningCount = pagesByNumber.values.count { it.status == HifzPageStatus.LEARNING }
    val dueCount = pagesByNumber.values.count { it.isDue(now) }
    val percent = ((memorizedCount * 100f) / totalPages).toInt()

    summaryPages.text = getString(
      R.string.hifz_tracker_summary_pages,
      memorizedCount,
      totalPages,
      percent
    )
    summarySub.text = getString(R.string.hifz_tracker_summary_sub, dueCount, learningCount)
    overallProgress.setProgressCompat(memorizedCount, true)
  }

  private fun renderList() {
    val now = System.currentTimeMillis()
    val rows = when (currentTab) {
      Tab.DUE -> buildDueRows(now)
      Tab.JUZ -> buildJuzRows()
      Tab.SURA -> buildSuraRows()
    }
    adapter.submit(rows)
    emptyView.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
  }

  private fun buildDueRows(nowMillis: Long): List<TrackerRow> {
    val due = pagesByNumber.values
      .filter { it.isDue(nowMillis) }
      .sortedWith(compareBy<MemorizedPage> { it.strength }.thenBy { it.nextReviewAt }.thenBy { it.page })
    val learning = pagesByNumber.values
      .filter { it.status == HifzPageStatus.LEARNING }
      .sortedBy { it.page }
    return (due + learning).map { item ->
      val suraName = quranDisplayData.getSuraNameFromPage(this, item.page, true)
      val pageLabel = getString(R.string.hifz_tracker_page_label, item.page)
      TrackerRow(
        title = "$pageLabel · $suraName",
        subtitle = HifzReviewDialogs.formatPageSummary(this, item, nowMillis),
        progress = null,
        maxProgress = 0,
        showLogAction = true,
        onClick = { openPageInHifz(item.page) },
        onLogClick = {
          HifzReviewSheetWrapper.show(
            activity = this,
            quranSettings = quranSettings,
            hifzProgressDao = hifzProgressDao,
            page = item.page,
            suraName = suraName
          )
        }
      )
    }
  }

  private fun buildJuzRows(): List<TrackerRow> {
    val totalPages = quranInfo.numberOfPages
    return (1..30).map { juz ->
      val startPage = quranInfo.getStartingPageForJuz(juz)
      val endPage = if (juz < 30) {
        (quranInfo.getStartingPageForJuz(juz + 1) - 1).coerceAtLeast(startPage)
      } else {
        totalPages
      }
      val pageList = (startPage..endPage).toList()
      val memorized = pageList.count { pagesByNumber[it]?.status == HifzPageStatus.MEMORIZED }
      val title = "${getString(R.string.quran_juz2)} $juz"
      val rangeLabel = "${getString(R.string.hifz_tracker_juz_progress, memorized, pageList.size)} · p. $startPage–$endPage"
      TrackerRow(
        title = title,
        subtitle = rangeLabel,
        progress = memorized,
        maxProgress = pageList.size,
        showLogAction = false,
        onClick = { showGroupActionsDialog(title, pageList) },
        onLogClick = null
      )
    }
  }

  private fun buildSuraRows(): List<TrackerRow> {
    return (1..114).map { sura ->
      val startPage = quranInfo.getPageFromSuraAyah(sura, 1)
      val lastAyah = quranInfo.getNumberOfAyahs(sura)
      val endPage = quranInfo.getPageFromSuraAyah(sura, lastAyah).coerceAtLeast(startPage)
      val pageList = (startPage..endPage).toList()
      val memorized = pageList.count { pagesByNumber[it]?.status == HifzPageStatus.MEMORIZED }
      val suraName = "$sura. ${quranDisplayData.getSuraName(this, sura, false)}"
      val pageRangeText = if (startPage == endPage) "p. $startPage" else "p. $startPage–$endPage"
      val subtitle = "${getString(R.string.hifz_tracker_juz_progress, memorized, pageList.size)} · $pageRangeText"
      TrackerRow(
        title = suraName,
        subtitle = subtitle,
        progress = memorized,
        maxProgress = pageList.size,
        showLogAction = false,
        onClick = { showGroupActionsDialog(suraName, pageList) },
        onLogClick = null
      )
    }
  }

  private fun showGroupActionsDialog(title: String, pages: List<Int>) {
    val firstPage = pages.firstOrNull() ?: return
    val actions = listOf(
      getString(R.string.hifz_tracker_open_in_hifz) to { openPageInHifz(firstPage) },
      getString(R.string.hifz_tracker_mark_all_memorized) to {
        lifecycleScope.launch {
          hifzProgressDao.markPages(pages, HifzPageStatus.MEMORIZED)
        }
        Unit
      },
      getString(R.string.hifz_tracker_mark_all_learning) to {
        lifecycleScope.launch {
          hifzProgressDao.markPages(pages, HifzPageStatus.LEARNING)
        }
        Unit
      },
      getString(R.string.hifz_tracker_clear_all) to {
        lifecycleScope.launch {
          hifzProgressDao.clearPages(pages)
        }
        Unit
      }
    )
    AlertDialog.Builder(this)
      .setTitle(title)
      .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
        actions.getOrNull(which)?.second?.invoke()
      }
      .setNegativeButton(android.R.string.cancel, null)
      .show()
  }

  private fun openPageInHifz(page: Int) {
    quranSettings.setHafizModeEnabled(true)
    if (quranSettings.haveMigratedLegacyBookmarksToMobileSync() &&
      readerReadinessTracker.isReady(quranSettings.pageType)
    ) {
      quranNavigator.jumpTo(Page(page), showTranslation = false)
    } else {
      startActivity(QuranDataActivity.openPageIntent(this, page))
    }
  }

  private data class TrackerRow(
    val title: String,
    val subtitle: String,
    val progress: Int?,
    val maxProgress: Int,
    val showLogAction: Boolean,
    val onClick: () -> Unit,
    val onLogClick: (() -> Unit)?
  )

  private class TrackerAdapter : RecyclerView.Adapter<TrackerAdapter.ViewHolder>() {
    private val rows = ArrayList<TrackerRow>()

    fun submit(newRows: List<TrackerRow>) {
      rows.clear()
      rows.addAll(newRows)
      notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
      val view = LayoutInflater.from(parent.context)
        .inflate(R.layout.item_hifz_tracker_row, parent, false)
      return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
      val row = rows[position]
      holder.title.text = row.title
      holder.subtitle.text = row.subtitle
      if (row.progress != null && row.maxProgress > 0) {
        holder.progress.visibility = View.VISIBLE
        holder.progress.max = row.maxProgress
        holder.progress.setProgressCompat(row.progress, false)
      } else {
        holder.progress.visibility = View.GONE
      }
      if (row.showLogAction && row.onLogClick != null) {
        holder.action.visibility = View.VISIBLE
        holder.action.setOnClickListener { row.onLogClick.invoke() }
      } else {
        holder.action.visibility = View.GONE
        holder.action.setOnClickListener(null)
      }
      holder.itemView.setOnClickListener { row.onClick() }
    }

    override fun getItemCount(): Int = rows.size

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
      val title: TextView = itemView.findViewById(R.id.hifz_row_title)
      val subtitle: TextView = itemView.findViewById(R.id.hifz_row_subtitle)
      val progress: LinearProgressIndicator = itemView.findViewById(R.id.hifz_row_progress)
      val action: ImageButton = itemView.findViewById(R.id.hifz_row_action)
    }
  }

  companion object {
    fun intent(context: Context): Intent = Intent(context, HifzTrackerActivity::class.java)
  }
}
