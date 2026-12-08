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
import com.quran.data.dao.BookmarkSortOrder
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.dao.bookmark.BookmarkRawResult
import com.quran.labs.androidquran.presenter.bookmark.BookmarkPresenter
import com.quran.labs.androidquran.presenter.bookmark.BookmarksContextualModePresenter
import com.quran.labs.androidquran.ui.BookmarkListActivity
import com.quran.labs.androidquran.ui.QuranActivity
import com.quran.labs.androidquran.ui.collection.CollectionDetailActivity
import com.quran.labs.androidquran.ui.collection.CollectionDialogs
import com.quran.labs.androidquran.ui.collection.CollectionReadingActivity
import com.quran.labs.androidquran.ui.helpers.BookmarkUIConverter
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter
import com.quran.labs.androidquran.ui.helpers.QuranListAdapter.QuranTouchListener
import com.quran.labs.androidquran.ui.helpers.QuranRow
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.feature.sync.BookmarksSignInCard
import com.quran.mobile.feature.sync.QuranSyncActivity
import com.quran.mobile.feature.sync.QuranSyncManager
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.model.AyahCollection
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

class BookmarksFragment : Fragment(), QuranTouchListener {
  private var bookmarksSwipeRefresh: SwipeRefreshLayout? = null
  private var recyclerView: RecyclerView? = null
  private var bookmarksAdapter: QuranListAdapter? = null
  private var baseRows: Array<QuranRow> = emptyArray()
  private var tagMap: Map<String, com.quran.data.model.bookmark.Tag> = emptyMap()
  private var collections: List<AyahCollection> = emptyList()
  private var collectionsCollapsed = false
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
    updatePullToRefreshEnabled(syncManager.canTriggerSync)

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
        syncManager.canTriggerSyncFlow.collect { canTriggerSync ->
          updatePullToRefreshEnabled(canTriggerSync)
        }
      }
    }
    return view
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    collectionsCollapsed = quranSettings.areCollectionsCollapsed()

    viewLifecycleOwner.lifecycleScope.launch {
      viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        collectionDao.collectionsFlow().collect { collections ->
          this@BookmarksFragment.collections = collections
          rebuildRows()
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    bookmarkPresenter.setTagsSectionVisible(true)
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
      syncManager.triggerSync()
    }
    bookmarksSwipeRefresh?.isRefreshing = false
  }

  private fun updatePullToRefreshEnabled(isEnabled: Boolean) {
    bookmarksSwipeRefresh?.isEnabled = isEnabled
    if (!isEnabled) {
      bookmarksSwipeRefresh?.isRefreshing = false
    }
  }

  override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
    super.onCreateOptionsMenu(menu, inflater)
    val sortItem = menu.findItem(R.id.sort)
    if (sortItem != null) {
      sortItem.isVisible = true
      sortItem.isEnabled = true

      val bookmarkPresenter = bookmarkPresenter
      if (BookmarkSortOrder.SORT_DATE_ADDED == bookmarkPresenter.getSortOrder()) {
        val sortByDate = menu.findItem(R.id.sort_date)
        sortByDate.isChecked = true
      } else {
        val sortByLocation = menu.findItem(R.id.sort_location)
        sortByLocation.isChecked = true
      }

      val groupByTags = menu.findItem(R.id.group_by_tags)
      groupByTags.isVisible = false
      groupByTags.isEnabled = true
      groupByTags.isChecked = bookmarkPresenter.isGroupedByTags

      val showRecents = menu.findItem(R.id.show_recents)
      showRecents.isChecked = bookmarkPresenter.isShowingRecents

      val showDates = menu.findItem(R.id.show_date)
      showDates.isChecked = bookmarkPresenter.isDateShowing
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
      val ayahsHeader = requireContext().getString(R.string.ayahs)
      val tagsIndex = items.rows.indexOfFirst { row -> row.rowType == QuranRow.TAGS_HEADER }
      val rows = items.rows.filterIndexed { index, row ->
        if (tagsIndex >= 0 && index >= tagsIndex) {
          true
        } else {
          row.rowType != QuranRow.AYAH_BOOKMARK &&
            row.rowType != QuranRow.HIGHLIGHTED_AYAH &&
            !(row.rowType == QuranRow.HEADER && row.text == ayahsHeader)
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
          row.isCollectionsHeader -> {
            collectionsCollapsed = !collectionsCollapsed
            quranSettings.setCollectionsCollapsed(collectionsCollapsed)
            rebuildRows()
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
      showCollectionOptions(
        AyahCollection(row.collectionId, row.text, row.itemCount ?: 0)
      )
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
    merged.add(
      insertAt,
      QuranRow.Builder()
        .withType(QuranRow.COLLECTIONS_HEADER)
        .withText(getString(R.string.quran_collections))
        .withCollapsedState(collectionsCollapsed)
        .build()
    )
    if (!collectionsCollapsed) {
      val collectionRows = collections.map { collection ->
        QuranRow.Builder()
          .withType(QuranRow.COLLECTION)
          .withText(collection.name)
          .withItemCount(collection.entryCount)
          .withCollectionId(collection.id)
          .build()
      }
      merged.addAll(insertAt + 1, collectionRows)
    }
    adapter.setElements(merged.toTypedArray(), tagMap)
    adapter.notifyDataSetChanged()
  }

  private fun showCollectionOptions(collection: AyahCollection) {
    val items = if (collection.entryCount > 0) {
      arrayOf(
        getString(R.string.collection_read),
        getString(R.string.collection_rename),
        getString(R.string.collection_delete)
      )
    } else {
      arrayOf(
        getString(R.string.collection_rename),
        getString(R.string.collection_delete)
      )
    }
    AlertDialog.Builder(requireContext())
      .setTitle(collection.name)
      .setItems(items) { _, which ->
        if (collection.entryCount > 0) {
          when (which) {
            0 -> startActivity(CollectionReadingActivity.intent(requireContext(), collection.id))
            1 -> CollectionDialogs.showRenameCollection(requireActivity(), collectionDao, collection)
            else -> CollectionDialogs.showDeleteCollection(requireActivity(), collectionDao, collection)
          }
        } else {
          when (which) {
            0 -> CollectionDialogs.showRenameCollection(requireActivity(), collectionDao, collection)
            else -> CollectionDialogs.showDeleteCollection(requireActivity(), collectionDao, collection)
          }
        }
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

      row.isReadingBookmarksHeader && row.isCollapsible -> {
        bookmarkPresenter.toggleReadingBookmarksCollapsed()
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
