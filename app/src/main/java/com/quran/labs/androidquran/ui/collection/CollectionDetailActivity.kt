package com.quran.labs.androidquran.ui.collection

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.quran.data.core.QuranInfo
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.presenter.data.ReaderReadinessTracker
import com.quran.labs.androidquran.ui.helpers.QuranNavigator
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

/**
 * Shows the named entries of one [AyahCollection]. Entries can be reordered by dragging the drag
 * handle or long-pressing, swiped to delete with Undo, added/edited via the Surah & Ayah range
 * picker, and opened in the reader with the saved ayah range highlighted.
 */
class CollectionDetailActivity : AppCompatActivity() {

  @Inject lateinit var collectionDao: AyahCollectionDao
  @Inject lateinit var hifzEntryDao: HifzEntryDao
  @Inject lateinit var quranInfo: QuranInfo
  @Inject lateinit var quranDisplayData: QuranDisplayData
  @Inject lateinit var quranNavigatorFactory: QuranNavigator.Factory
  @Inject lateinit var quranSettings: QuranSettings
  @Inject lateinit var readerReadinessTracker: ReaderReadinessTracker

  private val quranNavigator by lazy { quranNavigatorFactory.create(this) }

  private lateinit var rootView: View
  private lateinit var adapter: CollectionEntriesAdapter
  private lateinit var entriesList: RecyclerView
  private lateinit var noteBanner: TextView
  private lateinit var summaryCard: View
  private lateinit var summaryStats: TextView
  private lateinit var summarySubtitle: TextView
  private lateinit var sortAction: View
  private lateinit var sortIcon: ImageView
  private lateinit var sortLabel: TextView
  private lateinit var readButton: View
  private lateinit var emptyView: View
  private lateinit var addFab: FloatingActionButton
  private lateinit var itemTouchHelper: ItemTouchHelper
  private var collectionId: Long = -1
  private var collection: AyahCollection? = null
  private var rawEntries: List<AyahCollectionEntry> = emptyList()
  private var currentSort: CollectionEntrySort = CollectionEntrySort.MANUAL
  private var isReorderMode = false
  private var isDragging = false
  private var didMoveDuringDrag = false
  private lateinit var reorderBackCallback: OnBackPressedCallback

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    (application as QuranApplication).applicationComponent.inject(this)
    setContentView(R.layout.activity_collection_detail)

    collectionId = intent.getLongExtra(EXTRA_COLLECTION_ID, -1L)
    if (collectionId <= 0L) {
      finish()
      return
    }

    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)

    rootView = findViewById(R.id.root)
    entriesList = findViewById(R.id.entries_list)
    noteBanner = findViewById(R.id.collection_note_banner)
    summaryCard = findViewById(R.id.collection_summary_card)
    summaryStats = findViewById(R.id.collection_summary_stats)
    summarySubtitle = findViewById(R.id.collection_summary_subtitle)
    sortAction = findViewById(R.id.collection_sort_action)
    sortIcon = findViewById(R.id.collection_sort_icon)
    sortLabel = findViewById(R.id.collection_sort_label)
    readButton = findViewById(R.id.collection_summary_read)
    emptyView = findViewById(R.id.empty_entries)
    addFab = findViewById(R.id.add_entry_fab)

    currentSort = CollectionEntrySort.fromKey(quranSettings.getCollectionSortOrder(collectionId))

    reorderBackCallback = object : OnBackPressedCallback(false) {
      override fun handleOnBackPressed() {
        setReorderMode(false)
      }
    }
    onBackPressedDispatcher.addCallback(this, reorderBackCallback)

    noteBanner.setOnClickListener {
      collection?.let {
        CollectionDialogs.showRenameCollection(this, collectionDao, it)
      }
    }

    sortAction.setOnClickListener { showSortMenu(it) }
    readButton.setOnClickListener {
      startActivity(CollectionReadingActivity.intent(this, collectionId))
    }
    findViewById<View>(R.id.empty_add_entry_button).setOnClickListener {
      showAddRangeDialog()
    }
    addFab.setOnClickListener {
      showAddRangeDialog()
    }

    adapter = CollectionEntriesAdapter(
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      onClick = ::openEntry,
      onAddToHifz = { entry ->
        CollectionToHifz.addEntry(this, quranInfo, hifzEntryDao, entry)
      },
      onRename = { entry ->
        CollectionDialogs.showRenameEntry(this, collectionDao, entry)
      },
      onEditRange = { entry ->
        CollectionDialogs.showRangeEntryDialog(
          activity = this,
          dao = collectionDao,
          quranInfo = quranInfo,
          quranDisplayData = quranDisplayData,
          collectionId = collectionId,
          existingEntry = entry
        )
      },
      onDelete = { entry ->
        CollectionDialogs.showDeleteEntry(this, collectionDao, entry)
      },
      onStartDrag = { holder ->
        itemTouchHelper.startDrag(holder)
      }
    )
    entriesList.layoutManager = LinearLayoutManager(this)
    entriesList.adapter = adapter
    setupReorderAndSwipe()

    ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      rootView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        topMargin = insets.top
        leftMargin = insets.left
        rightMargin = insets.right
      }
      entriesList.setPadding(
        entriesList.paddingLeft,
        entriesList.paddingTop,
        entriesList.paddingRight,
        insets.bottom + dp(88)
      )
      (addFab.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin = insets.bottom + dp(16)
      windowInsets
    }

    observeCollection()
    updateSortUi()
  }

  override fun onResume() {
    super.onResume()
    val persistedSort = CollectionEntrySort.fromKey(quranSettings.getCollectionSortOrder(collectionId))
    if (persistedSort != currentSort && !isReorderMode) {
      currentSort = persistedSort
      applySortAndRender()
    }
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    super.onCreateOptionsMenu(menu)
    menuInflater.inflate(R.menu.collection_detail_menu, menu)
    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    menu.findItem(R.id.action_done_reorder)?.isVisible = isReorderMode
    menu.findItem(R.id.action_read_collection)?.isVisible = !isReorderMode && rawEntries.isNotEmpty()
    menu.findItem(R.id.action_reorder_entries)?.isVisible = !isReorderMode && rawEntries.size >= 2
    menu.findItem(R.id.action_add_all_to_hifz)?.isVisible = !isReorderMode && rawEntries.isNotEmpty()
    menu.findItem(R.id.action_rename_collection)?.isVisible = !isReorderMode
    menu.findItem(R.id.action_pin_collection)?.isVisible = !isReorderMode
    menu.findItem(R.id.action_delete_collection)?.isVisible = !isReorderMode
    return super.onPrepareOptionsMenu(menu)
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    return when (item.itemId) {
      android.R.id.home -> {
        if (isReorderMode) {
          setReorderMode(false)
        } else {
          finish()
        }
        true
      }

      R.id.action_done_reorder -> {
        setReorderMode(false)
        true
      }

      R.id.action_reorder_entries -> {
        enterReorderMode()
        true
      }

      R.id.action_add_all_to_hifz -> {
        collection?.let {
          CollectionToHifz.addCollection(this, quranInfo, collectionDao, hifzEntryDao, it)
        }
        true
      }

      R.id.action_read_collection -> {
        startActivity(CollectionReadingActivity.intent(this, collectionId))
        true
      }

      R.id.action_rename_collection -> {
        collection?.let {
          CollectionDialogs.showRenameCollection(this, collectionDao, it)
        }
        true
      }

      R.id.action_pin_collection -> {
        collection?.let {
          CollectionShortcuts.pinToHomeScreen(this, it)
        }
        true
      }

      R.id.action_delete_collection -> {
        collection?.let {
          CollectionDialogs.showDeleteCollection(this, collectionDao, it) { finish() }
        }
        true
      }

      else -> super.onOptionsItemSelected(item)
    }
  }

  private fun showAddRangeDialog() {
    CollectionDialogs.showRangeEntryDialog(
      activity = this,
      dao = collectionDao,
      quranInfo = quranInfo,
      quranDisplayData = quranDisplayData,
      collectionId = collectionId
    )
  }

  private fun observeCollection() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        launch {
          collectionDao.collectionFlow(collectionId).collect { current ->
            collection = current
            if (current == null) {
              finish()
            } else {
              supportActionBar?.title = current.name
              if (current.note.isNotBlank()) {
                noteBanner.visibility = View.VISIBLE
                noteBanner.text = current.note
              } else {
                noteBanner.visibility = View.GONE
                noteBanner.text = null
              }
            }
          }
        }
        launch {
          collectionDao.entriesFlow(collectionId).collect { entries ->
            rawEntries = entries
            if (isReorderMode && entries.size < 2) {
              setReorderMode(false)
            }
            if (!isDragging) {
              applySortAndRender()
            }
            updateSummary(entries)
            invalidateOptionsMenu()
          }
        }
      }
    }
  }

  private fun applySortAndRender() {
    val displayed = sortCollectionEntries(rawEntries, currentSort)
    adapter.submitList(displayed)
    updateSortUi()
  }

  private fun updateSortUi() {
    val showSort = !isReorderMode && rawEntries.size >= 2
    sortAction.visibility = if (showSort) View.VISIBLE else View.GONE
    readButton.visibility = if (!isReorderMode) View.VISIBLE else View.GONE
    summarySubtitle.visibility = if (isReorderMode) View.VISIBLE else View.GONE
    addFab.visibility = if (isReorderMode) View.GONE else View.VISIBLE

    val labelRes = when (currentSort) {
      CollectionEntrySort.MANUAL -> R.string.collection_sort_manual_short
      CollectionEntrySort.LOCATION_ASC -> R.string.collection_sort_location_asc_short
      CollectionEntrySort.LOCATION_DESC -> R.string.collection_sort_location_desc_short
    }
    sortLabel.setText(labelRes)
    val tintColor = ContextCompat.getColor(
      this,
      if (currentSort == CollectionEntrySort.MANUAL) {
        R.color.sura_details_color
      } else {
        R.color.accent_navy_gold
      }
    )
    sortLabel.setTextColor(tintColor)
    sortIcon.setColorFilter(tintColor)
  }

  private fun showSortMenu(anchor: View) {
    val popup = PopupMenu(this, anchor)
    val menu = popup.menu
    menu.add(0, MENU_SORT_MANUAL, 0, R.string.collection_sort_manual).apply {
      isCheckable = true
      isChecked = currentSort == CollectionEntrySort.MANUAL
    }
    menu.add(0, MENU_SORT_LOCATION_ASC, 1, R.string.collection_sort_location_asc).apply {
      isCheckable = true
      isChecked = currentSort == CollectionEntrySort.LOCATION_ASC
    }
    menu.add(0, MENU_SORT_LOCATION_DESC, 2, R.string.collection_sort_location_desc).apply {
      isCheckable = true
      isChecked = currentSort == CollectionEntrySort.LOCATION_DESC
    }
    menu.setGroupCheckable(0, true, true)
    if (rawEntries.size >= 2) {
      menu.add(1, MENU_REORDER_MANUALLY, 3, R.string.collection_reorder_action)
    }
    popup.setOnMenuItemClickListener { item ->
      when (item.itemId) {
        MENU_SORT_MANUAL -> {
          selectSort(CollectionEntrySort.MANUAL)
          true
        }

        MENU_SORT_LOCATION_ASC -> {
          selectSort(CollectionEntrySort.LOCATION_ASC)
          true
        }

        MENU_SORT_LOCATION_DESC -> {
          selectSort(CollectionEntrySort.LOCATION_DESC)
          true
        }

        MENU_REORDER_MANUALLY -> {
          enterReorderMode()
          true
        }

        else -> false
      }
    }
    popup.show()
  }

  private fun selectSort(sort: CollectionEntrySort) {
    if (sort == currentSort) return
    currentSort = sort
    quranSettings.setCollectionSortOrder(collectionId, sort.name)
    applySortAndRender()
  }

  private fun enterReorderMode() {
    if (rawEntries.size < 2) return
    if (currentSort != CollectionEntrySort.MANUAL) {
      // Seed manual order from the currently sorted list so reordering feels seamless
      val currentVisibleIds = adapter.currentIds()
      currentSort = CollectionEntrySort.MANUAL
      quranSettings.setCollectionSortOrder(collectionId, CollectionEntrySort.MANUAL.name)
      lifecycleScope.launch {
        collectionDao.reorderEntries(currentVisibleIds)
      }
    }
    setReorderMode(true)
  }

  private fun setReorderMode(enabled: Boolean) {
    if (isReorderMode == enabled) return
    isReorderMode = enabled
    reorderBackCallback.isEnabled = enabled
    adapter.reorderMode = enabled
    updateSortUi()
    invalidateOptionsMenu()
  }

  private fun updateSummary(entries: List<AyahCollectionEntry>) {
    if (entries.isEmpty()) {
      summaryCard.visibility = View.GONE
      emptyView.visibility = View.VISIBLE
      return
    }
    summaryCard.visibility = View.VISIBLE
    emptyView.visibility = View.GONE
    val totalAyahs = entries.sumOf { entry ->
      CollectionDialogs.countAyahsInRange(
        quranInfo,
        entry.startSura,
        entry.startAyah,
        entry.endSura,
        entry.endAyah
      )
    }
    val entriesText = resources.getQuantityString(
      R.plurals.collection_entry_count,
      entries.size,
      entries.size
    )
    val ayahsText = resources.getQuantityString(
      R.plurals.collection_ayah_count,
      totalAyahs,
      totalAyahs
    )
    summaryStats.text = "$entriesText · $ayahsText"
  }

  private fun setupReorderAndSwipe() {
    val deleteBackground = ColorDrawable(
      ContextCompat.getColor(this, R.color.swipe_delete_background)
    )
    val deleteIcon = ContextCompat.getDrawable(this, R.drawable.ic_delete_24)?.mutate()?.apply {
      setTint(ContextCompat.getColor(this@CollectionDetailActivity, android.R.color.white))
    }

    val callback = object : ItemTouchHelper.SimpleCallback(
      ItemTouchHelper.UP or ItemTouchHelper.DOWN,
      ItemTouchHelper.START or ItemTouchHelper.END
    ) {
      override fun isLongPressDragEnabled(): Boolean = isReorderMode

      override fun getDragDirs(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder
      ): Int = if (isReorderMode) ItemTouchHelper.UP or ItemTouchHelper.DOWN else 0

      override fun getSwipeDirs(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder
      ): Int = if (isReorderMode) 0 else ItemTouchHelper.START or ItemTouchHelper.END

      override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
          isDragging = true
          didMoveDuringDrag = false
          viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
          viewHolder.itemView.animate()
            .scaleX(1.02f)
            .scaleY(1.02f)
            .translationZ(dp(8).toFloat())
            .setDuration(140)
            .start()
        }
      }

      override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
      ): Boolean {
        val from = viewHolder.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
          return false
        }
        adapter.moveItem(from, to)
        didMoveDuringDrag = true
        return true
      }

      override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
        val position = viewHolder.bindingAdapterPosition
        val entry = adapter.getEntryAt(position) ?: return
        deleteEntryWithUndo(entry)
      }

      override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
      ) {
        if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0f) {
          val itemView = viewHolder.itemView
          val margin = dp(12)
          if (dX > 0) {
            deleteBackground.setBounds(
              itemView.left + margin,
              itemView.top + dp(4),
              (itemView.left + dX.toInt()).coerceAtMost(itemView.right - margin),
              itemView.bottom - dp(4)
            )
          } else {
            deleteBackground.setBounds(
              (itemView.right + dX.toInt()).coerceAtLeast(itemView.left + margin),
              itemView.top + dp(4),
              itemView.right - margin,
              itemView.bottom - dp(4)
            )
          }
          deleteBackground.draw(c)

          deleteIcon?.let { icon ->
            val iconSize = icon.intrinsicHeight
            val iconTop = itemView.top + (itemView.height - iconSize) / 2
            val iconMargin = dp(24)
            val iconLeft: Int
            val iconRight: Int
            if (dX > 0) {
              iconLeft = itemView.left + iconMargin
              iconRight = iconLeft + iconSize
            } else {
              iconRight = itemView.right - iconMargin
              iconLeft = iconRight - iconSize
            }
            icon.setBounds(iconLeft, iconTop, iconRight, iconTop + iconSize)
            icon.draw(c)
          }
        }
        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
      }

      override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        viewHolder.itemView.animate()
          .scaleX(1f)
          .scaleY(1f)
          .translationZ(0f)
          .setDuration(140)
          .start()
        val shouldPersist = didMoveDuringDrag
        isDragging = false
        didMoveDuringDrag = false
        if (shouldPersist) {
          adapter.refreshPositionNumbers()
          persistOrder()
        }
      }
    }
    itemTouchHelper = ItemTouchHelper(callback)
    itemTouchHelper.attachToRecyclerView(entriesList)
  }

  private fun deleteEntryWithUndo(entry: AyahCollectionEntry) {
    lifecycleScope.launch {
      collectionDao.deleteEntry(entry.id)
      Snackbar.make(
        rootView,
        getString(R.string.collection_entry_removed, entry.name),
        Snackbar.LENGTH_LONG
      )
        .setAnchorView(addFab)
        .setAction(R.string.undo) {
          lifecycleScope.launch {
            collectionDao.restoreEntry(
              collectionId = entry.collectionId,
              name = entry.name,
              start = entry.start,
              end = entry.end,
              position = entry.position,
              note = entry.note
            )
          }
        }
        .show()
    }
  }

  private fun persistOrder() {
    lifecycleScope.launch {
      collectionDao.reorderEntries(adapter.currentIds())
    }
  }

  private fun openEntry(entry: AyahCollectionEntry) {
    if (canOpenReaderDirectly()) {
      quranNavigator.jumpTo(entry.start, entry.end, showTranslation = false)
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
    private const val MENU_SORT_MANUAL = 1
    private const val MENU_SORT_LOCATION_ASC = 2
    private const val MENU_SORT_LOCATION_DESC = 3
    private const val MENU_REORDER_MANUALLY = 4

    fun intent(context: Context, collectionId: Long): Intent {
      return Intent(context, CollectionDetailActivity::class.java)
        .putExtra(EXTRA_COLLECTION_ID, collectionId)
    }
  }
}
