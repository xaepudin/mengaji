package com.quran.labs.androidquran.ui.fragment

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.snackbar.Snackbar
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.data.core.QuranInfo
import com.quran.data.dao.BookmarkSortOrder
import com.quran.labs.androidquran.common.ui.core.HighlightColors
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.dao.bookmark.BookmarkRawResult
import com.quran.labs.androidquran.model.collection.StarterPacks
import com.quran.labs.androidquran.model.collection.UnifiedCollectionMigrator
import com.quran.labs.androidquran.presenter.bookmark.BookmarkPresenter
import com.quran.labs.androidquran.presenter.bookmark.BookmarksContextualModePresenter
import com.quran.labs.androidquran.ui.BookmarkListActivity
import com.quran.labs.androidquran.ui.QuranActivity
import com.quran.labs.androidquran.ui.collection.CollectionDetailActivity
import com.quran.labs.androidquran.ui.collection.CollectionDialogs
import com.quran.labs.androidquran.ui.collection.CollectionReadingActivity
import com.quran.labs.androidquran.ui.collection.CollectionToHifz
import com.quran.labs.androidquran.ui.helpers.BookmarkUIConverter
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter.QuranTouchListener
import com.quran.labs.androidquran.ui.helpers.QuranRow
import com.quran.labs.androidquran.ui.notes.AyahNotesActivity
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.feature.sync.BookmarksSignInCard
import com.quran.mobile.feature.sync.QuranSyncActivity
import com.quran.mobile.feature.sync.QuranSyncManager
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.AyahNoteDao
import com.quran.mobile.collection.HifzEntryDao
import com.quran.mobile.collection.model.AyahCollection
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class BookmarksFragment : Fragment(), QuranTouchListener {
  private var bookmarksSwipeRefresh: SwipeRefreshLayout? = null
  private var recyclerView: RecyclerView? = null
  private var bookmarksAdapter: QuranListAdapter? = null
  private var baseRows: Array<QuranRow> = emptyArray()
  private var tagMap: Map<String, com.quran.data.model.bookmark.Tag> = emptyMap()
  private var collections: List<AyahCollection> = emptyList()
  private var tadabburNoteCount: Int = 0
  private var emptyStateView: ComposeView? = null

  @Inject
  lateinit var bookmarkPresenter: BookmarkPresenter

  @Inject
  lateinit var bookmarksContextualModePresenter: BookmarksContextualModePresenter

  @Inject
  lateinit var bookmarkUIConverter: BookmarkUIConverter

  @Inject
  lateinit var syncManager: QuranSyncManager

  @Inject
  lateinit var collectionDao: AyahCollectionDao

  @Inject
  lateinit var hifzEntryDao: HifzEntryDao

  @Inject
  lateinit var ayahNoteDao: AyahNoteDao

  @Inject
  lateinit var quranInfo: QuranInfo

  @Inject
  lateinit var unifiedCollectionMigrator: UnifiedCollectionMigrator

  @Inject
  lateinit var quranSettings: QuranSettings

  override fun onAttach(context: Context) {
    super.onAttach(context)
    (context.applicationContext as QuranApplication).applicationComponent.inject(this)
    setHasOptionsMenu(true)
  }

  override fun onCreateView(
    inflater: LayoutInflater, container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View? {
    val view = inflater.inflate(R.layout.quran_bookmarks_list, container, false)

    val context = requireContext()
    view.findViewById<ComposeView>(R.id.sync_sign_in_card).setContent {
      QuranTheme {
        BookmarksSignInCard(
          syncManager = syncManager,
          onSignIn = { startActivity(Intent(context, QuranSyncActivity::class.java)) }
        )
      }
    }

    val bookmarksSwipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.bookmarks_swipe_refresh)
    this.bookmarksSwipeRefresh = bookmarksSwipeRefresh
    bookmarksSwipeRefresh.setOnRefreshListener { onRefreshBookmarks() }
    updatePullToRefresh(syncManager.canTriggerSync, syncManager.syncNowInProgress.value)

    val recyclerView = view.findViewById<RecyclerView>(R.id.recycler_view)
    recyclerView.setLayoutManager(LinearLayoutManager(context))
    recyclerView.setItemAnimator(DefaultItemAnimator())
    this.recyclerView = recyclerView

    val bookmarksAdapter =
      QuranListAdapter(context, recyclerView, emptyArray(), true)
    bookmarksAdapter.setQuranTouchListener(this)
    this.bookmarksAdapter = bookmarksAdapter

    recyclerView.setAdapter(bookmarksAdapter)

    val emptyStateView = view.findViewById<ComposeView>(R.id.bookmarks_empty_state)
    emptyStateView.setContent {
      QuranTheme {
        BookmarksEmptyState()
      }
    }
    this.emptyStateView = emptyStateView

    ViewCompat.setOnApplyWindowInsetsListener(
      recyclerView
    ) { v: View, insets: WindowInsetsCompat ->
      val innerPadding = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout()
      )
      // top, left, right are handled by QuranActivity
      v.setPadding(
        0,
        0,
        0,
        innerPadding.bottom
      )
      insets
    }
    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        combine(
          syncManager.canTriggerSyncFlow,
          syncManager.syncNowInProgress,
          ::Pair
        ).collect { (canTriggerSync, isSyncing) ->
          updatePullToRefresh(canTriggerSync, isSyncing)
        }
      }
    }
    return view
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)

    viewLifecycleOwner.lifecycleScope.launch {
      unifiedCollectionMigrator.migrateIfNeeded()
    }

    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        collectionDao.collectionsFlow().collect { collections ->
          this@BookmarksFragment.collections = collections
          rebuildRows()
        }
      }
    }

    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        ayahNoteDao.noteCountFlow().collect { count ->
          tadabburNoteCount = count
          rebuildRows()
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    bookmarkPresenter.setTagsSectionVisible(true)
    bookmarkPresenter.ensureReadingBookmarksExpanded()
    bookmarkPresenter.bind(this)
    // The tag-based collection grouping is replaced by the new ayah collections.
    if (bookmarkPresenter.isGroupedByTags) {
      bookmarkPresenter.toggleGroupByTags()
    }
    bookmarksContextualModePresenter.bind(this)
  }

  override fun onStop() {
    bookmarkPresenter.unbind(this)
    bookmarksContextualModePresenter.unbind(this)
    super.onStop()
  }

  override fun onDestroyView() {
    bookmarksSwipeRefresh?.isRefreshing = false
    bookmarksSwipeRefresh = null
    recyclerView = null
    bookmarksAdapter = null
    emptyStateView = null
    super.onDestroyView()
  }

  private fun onRefreshBookmarks() {
    if (syncManager.canTriggerSync) {
      syncManager.syncNow()
    } else {
      bookmarksSwipeRefresh?.isRefreshing = false
    }
  }

  // also overrides the restored spinner state
  private fun updatePullToRefresh(canTriggerSync: Boolean, isSyncing: Boolean) {
    bookmarksSwipeRefresh?.isEnabled = canTriggerSync
    bookmarksSwipeRefresh?.isRefreshing = canTriggerSync && isSyncing
  }

  override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
    super.onCreateOptionsMenu(menu, inflater)
    val sortItem = menu.findItem(R.id.sort)
    if (sortItem != null) {
      // Saved tab now contains Reading Bookmarks and unified Collections only;
      // Recent Pages live in their own History modal.
      sortItem.isVisible = false
      sortItem.isEnabled = false
    }
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    val itemId = item.itemId
    val bookmarkPresenter = bookmarkPresenter

    when (itemId) {
      R.id.sort_date -> {
        bookmarkPresenter.setSortOrder(BookmarkSortOrder.SORT_DATE_ADDED)
        item.isChecked = true
        return true
      }

      R.id.sort_location -> {
        bookmarkPresenter.setSortOrder(BookmarkSortOrder.SORT_LOCATION)
        item.isChecked = true
        return true
      }

      R.id.group_by_tags -> {
        bookmarkPresenter.toggleGroupByTags()
        item.isChecked = bookmarkPresenter.isGroupedByTags
        return true
      }

      R.id.show_recents -> {
        bookmarkPresenter.toggleShowRecents()
        item.isChecked = bookmarkPresenter.isShowingRecents
        return true
      }

      R.id.show_date -> {
        bookmarkPresenter.toggleShowDate()
        bookmarksAdapter?.setShowDate(bookmarkPresenter.isDateShowing)
        item.isChecked = bookmarkPresenter.isDateShowing
        return true
      }
    }

    return super.onOptionsItemSelected(item)
  }

  fun onNewRawData(rawItems: BookmarkRawResult) {
    val items = bookmarkUIConverter?.convertToUIResult(requireContext(), rawItems)

    val bookmarksAdapter = bookmarksAdapter
    val bookmarkPresenter = bookmarkPresenter
    if (bookmarksAdapter != null && items != null) {
      if (bookmarksContextualModePresenter.isInActionMode()) {
        bookmarksContextualModePresenter.finishActionMode()
      }
      bookmarksAdapter.setShowTags(false)
      bookmarksAdapter.setShowDate(bookmarkPresenter.isDateShowing)
      // Keep only Reading Bookmarks here (non-collapsible); Recent Pages moved to History and
      // Highlights/Tags are unified into Collections.
      val rows = items.rows
        .filter { row -> row.isReadingBookmarksHeader || row.isReadingBookmark }
        .map { row ->
          if (row.isReadingBookmarksHeader) {
            QuranRow.Builder()
              .withType(QuranRow.READING_BOOKMARKS_HEADER)
              .withText(row.text)
              .build()
          } else {
            row
          }
        }
      baseRows = rows.toTypedArray()
      tagMap = items.tagMap
      rebuildRows()

      // The collections section is always present, so the old full-screen empty state would
      // cover it. Its composable is kept, but the list itself handles the empty case.
      emptyStateView?.visibility = View.GONE
    }
  }

  override fun onCreateCollection() {
    CollectionDialogs.showCreateCollection(requireActivity(), collectionDao)
  }

  override fun onReadCollection(collectionId: Long) {
    startActivity(CollectionReadingActivity.intent(requireContext(), collectionId))
  }

  override fun onImportStarterDuas() {
    val ctx = context ?: return
    viewLifecycleOwner.lifecycleScope.launch {
      val added = StarterPacks.importStarterDuasCollection(ctx, collectionDao)
      val count = if (added > 0) added else StarterPacks.QURANIC_DUAS.size
      Toast.makeText(
        ctx,
        ctx.getString(R.string.starter_duas_imported, count),
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  override fun onImportStarterHifz() {
    val ctx = context ?: return
    viewLifecycleOwner.lifecycleScope.launch {
      val count = StarterPacks.importStarterHifzTargets(ctx, quranInfo, hifzEntryDao)
      Toast.makeText(
        ctx,
        ctx.getString(R.string.starter_hifz_imported, count),
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  override fun onClick(row: QuranRow, position: Int) {
    val bookmarksAdapter = bookmarksAdapter
    val bookmarksContextualModePresenter = bookmarksContextualModePresenter
    if (bookmarksAdapter != null) {
      if (bookmarksContextualModePresenter.isInActionMode()) {
        val checked = isValidSelection(row) && !bookmarksAdapter.isItemChecked(position)
        bookmarksAdapter.setItemChecked(position, checked)
        bookmarksContextualModePresenter.invalidateActionMode(false)
      } else {
        bookmarksAdapter.setItemChecked(position, false)
        when {
          row.isTadabburNotes -> {
            startActivity(AyahNotesActivity.intent(requireContext()))
            return
          }

          row.isCollectionsHeader -> {
            // Collections header is intentionally uncollapsible
            return
          }

          row.isCollection -> {
            startActivity(CollectionDetailActivity.intent(requireContext(), row.collectionId))
            return
          }

          else -> handleRowClicked(activity, row)
        }
      }
    }
  }

  /**
   * The trailing chevron on a collection header, and a tap anywhere on a highlight color row,
   * open that collection or color as its own screen.
   */
  override fun onOpenClicked(row: QuranRow, position: Int) {
    if (bookmarksContextualModePresenter.isInActionMode()) {
      // while selecting, the chevron is part of the row rather than a way out of the screen
      onClick(row, position)
      return
    }

    val tagId = row.tagId ?: return
    startActivity(BookmarkListActivity.collectionIntent(requireContext(), tagId, row.text))
  }

  override fun onLongClick(row: QuranRow, position: Int): Boolean {
    if (row.isCollection) {
      val resolved = collections.firstOrNull { it.id == row.collectionId }
        ?: AyahCollection(row.collectionId, row.text, row.itemCount ?: 0, row.metadata.orEmpty())
      showCollectionOptions(resolved)
      return true
    }
    if (isValidSelection(row)) {
      val bookmarksAdapter = bookmarksAdapter
      val bookmarksContextualModePresenter = bookmarksContextualModePresenter
      if (bookmarksAdapter != null) {
        bookmarksAdapter.setItemChecked(position, !bookmarksAdapter.isItemChecked(position))
        if (bookmarksContextualModePresenter.isInActionMode() && bookmarksAdapter.getCheckedItems()
            .isEmpty()
        ) {
          bookmarksContextualModePresenter.finishActionMode()
        } else {
          bookmarksContextualModePresenter.invalidateActionMode(true)
        }
        return true
      }
    }
    return false
  }

  private fun rebuildRows() {
    val adapter = bookmarksAdapter ?: return
    val merged = baseRows.toMutableList()
    val highlightIndex = merged.indexOfFirst { it.rowType == QuranRow.HIGHLIGHTS_HEADER }
    val insertAt = if (highlightIndex >= 0) highlightIndex else merged.size
    val extraRows = mutableListOf<QuranRow>()
    // Place Tadabbur Notes below Reading Bookmarks and above Collections
    extraRows += QuranRow.Builder()
      .withType(QuranRow.TADABBUR_NOTES)
      .withText(getString(R.string.ayah_notes_title))
      .withItemCount(tadabburNoteCount)
      .build()
    extraRows += QuranRow.Builder()
      .withType(QuranRow.COLLECTIONS_HEADER)
      .withText(getString(R.string.quran_collections))
      .build()
    if (collections.isEmpty()) {
      extraRows += QuranRow.Builder()
        .withType(QuranRow.STARTER_PACK_CARD)
        .build()
    } else {
      collections.mapTo(extraRows) { collection ->
        val builder = QuranRow.Builder()
          .withType(QuranRow.COLLECTION)
          .withText(collection.name)
          .withMetadata(collection.note.takeIf { it.isNotBlank() })
          .withItemCount(collection.entryCount)
          .withCollectionId(collection.id)
        collection.color?.let { color ->
          builder.withImageOverlayColorResource(HighlightColors[color].colorResourceId)
        }
        builder.build()
      }
    }
    merged.addAll(insertAt, extraRows)
    adapter.setElements(merged.toTypedArray(), tagMap)
    adapter.notifyDataSetChanged()
  }

  private fun showCollectionOptions(collection: AyahCollection) {
    val actions = mutableListOf<Pair<String, () -> Unit>>()
    if (collection.entryCount > 0) {
      actions += getString(R.string.collection_read) to {
        startActivity(CollectionReadingActivity.intent(requireContext(), collection.id))
      }
      actions += getString(R.string.collection_add_all_to_hifz) to {
        CollectionToHifz.addCollection(
          requireActivity(),
          quranInfo,
          collectionDao,
          hifzEntryDao,
          collection
        )
      }
      actions += getString(R.string.collection_pin_shortcut) to {
        com.quran.labs.androidquran.ui.collection.CollectionShortcuts.pinToHomeScreen(
          requireContext(),
          collection
        )
      }
    }
    actions += getString(R.string.collection_edit) to {
      CollectionDialogs.showRenameCollection(requireActivity(), collectionDao, collection)
    }
    actions += getString(R.string.collection_delete) to {
      CollectionDialogs.showDeleteCollection(requireActivity(), collectionDao, collection)
    }
    AlertDialog.Builder(requireContext())
      .setTitle(collection.name)
      .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
        actions.getOrNull(which)?.second?.invoke()
      }
      .show()
  }

  private fun isValidSelection(selected: QuranRow): Boolean {
    return selected.isBookmark || selected.isEditableCollectionHeader ||
        selected.isPlacedReadingBookmark || selected.isHighlightedAyah
  }

  private val mOnUndoClickListener: View.OnClickListener = View.OnClickListener {
    bookmarkPresenter.cancelDeletion()
    bookmarkPresenter.requestData(true)
  }

  fun prepareContextualMenu(menu: Menu) {
    val bookmarksAdapter = bookmarksAdapter
    val bookmarkPresenter = bookmarkPresenter
    if (bookmarksAdapter != null) {
      val menuVisibility =
        bookmarkPresenter.getContextualOperationsForItems(bookmarksAdapter.getCheckedItems())
      menu.findItem(R.id.cab_edit_tag).isVisible = false
      menu.findItem(R.id.cab_delete).isVisible = menuVisibility[1]
      menu.findItem(R.id.cab_tag_bookmark).isVisible = false
      menu.findItem(R.id.cab_new_tag)?.isVisible = false
    }
  }

  fun onContextualActionClicked(itemId: Int): Boolean {
    val currentActivity: Activity? = activity
    val bookmarksAdapter = bookmarksAdapter
    if (currentActivity is QuranActivity && bookmarksAdapter != null) {
      when (itemId) {
        R.id.cab_delete -> {
          val selected: List<QuranRow> = bookmarksAdapter.getCheckedItems()
          val size = selected.size
          val res = resources
          bookmarkPresenter.deleteAfterSomeTime(selected)
          val recyclerView = recyclerView
          if (recyclerView != null) {
            val snackbar = Snackbar.make(
              recyclerView,
              res.getQuantityString(R.plurals.bookmark_tag_deleted, size, size),
              BookmarkPresenter.DELAY_DELETION_DURATION_IN_MS
            )
            snackbar.setAction(R.string.undo, mOnUndoClickListener)
            snackbar.setTextColor(res.getColor(R.color.default_text))
            snackbar.getView()
              .setBackgroundColor(res.getColor(R.color.snackbar_background_color))
            snackbar.show()
          }
          return true
        }

        R.id.cab_new_tag -> {
          currentActivity.addTag()
          return true
        }

        R.id.cab_edit_tag -> {
          handleTagEdit(currentActivity, bookmarksAdapter.getCheckedItems())
          return true
        }

        R.id.cab_tag_bookmark -> {
          handleTagBookmarks(currentActivity, bookmarksAdapter.getCheckedItems())
          return true
        }
      }
    }
    return false
  }

  fun onCloseContextualActionMenu() {
    bookmarksAdapter?.uncheckAll()
  }

  private fun handleRowClicked(activity: Activity?, row: QuranRow) {
    when {
      // tapping a collection header collapses or expands its group in place; the header's
      // trailing chevron is what opens the collection as a screen
      row.isBookmarkHeader && row.isCollapsible -> {
        bookmarkPresenter.toggleCollectionCollapsed(row.tagId ?: return)
      }

      row.isHighlightsHeader -> {
        bookmarkPresenter.toggleHighlightsCollapsed()
      }

      row.isReadingBookmarksHeader -> {
        // Reading bookmarks header is intentionally uncollapsible
      }

      row.isTagsHeader && row.isCollapsible -> {
        bookmarkPresenter.toggleTagsCollapsed()
      }

      row.isBookmarkHeader && !row.isCollapsible -> {
        val tagId = row.tagId ?: return
        startActivity(BookmarkListActivity.collectionIntent(requireContext(), tagId, row.text))
      }

      row.isRecentHeader && row.isCollapsible -> {
        bookmarkPresenter.toggleShowRecents()
      }

      row.isHighlightColor -> {
        val color = row.highlightColor
        if (color != null) {
          startActivity(BookmarkListActivity.highlightsIntent(requireContext(), color))
        }
      }

      !row.isHeader && activity is QuranActivity -> {
        activity.jumpTo(row)
      }
    }
  }

  private fun handleTagEdit(activity: QuranActivity, selected: List<QuranRow>) {
    val tagId = selected.singleOrNull()?.tagId ?: return
    // Rename the stored tag; the row's text may be localized.
    val tag = bookmarksAdapter?.getTag(tagId) ?: return
    activity.editTag(tag.id, tag.name)
  }

  private fun handleTagBookmarks(activity: QuranActivity, selected: List<QuranRow>) {
    val ids = selected.mapNotNull { row -> row.bookmarkId }.toTypedArray()
    activity.tagBookmarks(ids)
  }

  companion object {
    fun newInstance(): BookmarksFragment {
      return BookmarksFragment()
    }
  }
}
