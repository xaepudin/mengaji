package com.quran.labs.androidquran

import android.os.Bundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.quran.data.model.bookmark.BookmarkData
import com.quran.labs.androidquran.presenter.QuranImportPresenter
import com.quran.labs.androidquran.ui.util.ToastCompat
import dev.zacsweers.metro.Inject

class QuranImportActivity : AppCompatActivity(), ActivityCompat.OnRequestPermissionsResultCallback {

  private var alertDialog: AlertDialog? = null

  @Inject
  lateinit var presenter: QuranImportPresenter

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val quranApp = application as QuranApplication
    quranApp.applicationComponent.inject(this)
  }

  override fun onResume() {
    super.onResume()
    presenter.bind(this)
  }

  override fun onPause() {
    presenter.unbind(this)
    super.onPause()
  }

  override fun onDestroy() {
    presenter.unbind(this)
    alertDialog?.dismiss()
    super.onDestroy()
  }

  override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray
  ) {
    presenter.onPermissionsResult(requestCode, grantResults)
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
  }

  fun isShowingDialog(): Boolean = alertDialog != null

  fun showImportConfirmationDialog(bookmarkData: BookmarkData) {
    val baseMessage = if (bookmarkData.hifzEntries.isNotEmpty()) {
      getString(
        R.string.import_data_and_merge_with_hifz,
        bookmarkData.bookmarks.size,
        bookmarkData.collections.size,
        bookmarkData.hifzEntries.size
      )
    } else {
      getString(
        R.string.import_data_and_merge,
        bookmarkData.bookmarks.size,
        bookmarkData.collections.size
      )
    }
    val dialogMessage = if (bookmarkData.ayahNotes.isNotEmpty()) {
      "$baseMessage\n${resources.getQuantityString(R.plurals.notes_import_summary, bookmarkData.ayahNotes.size, bookmarkData.ayahNotes.size)}"
    } else {
      baseMessage
    }
    val builder = AlertDialog.Builder(this).apply {
      setMessage(dialogMessage)
      setPositiveButton(R.string.import_data) { _, _ ->
        presenter.importData(bookmarkData)
      }
      setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
      setOnCancelListener { finish() }
    }
    alertDialog = builder.show()
  }

  fun showImportComplete() {
    ToastCompat.makeText(this, R.string.import_successful, Toast.LENGTH_LONG).show()
    finish()
  }

  fun showError() {
    showErrorInternal(R.string.import_data_error)
  }

  fun showPermissionsError() {
    showErrorInternal(R.string.import_data_permissions_error)
  }

  private fun showErrorInternal(@StringRes messageId: Int) {
    val builder = AlertDialog.Builder(this).apply {
      setMessage(messageId)
      setPositiveButton(android.R.string.ok) { _, _ -> finish() }
    }
    alertDialog = builder.show()
  }
}
