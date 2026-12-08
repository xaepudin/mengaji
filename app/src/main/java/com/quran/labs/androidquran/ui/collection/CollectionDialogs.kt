package com.quran.labs.androidquran.ui.collection

import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.mobile.collection.AyahCollectionDao
import com.quran.mobile.collection.model.AyahCollection
import com.quran.mobile.collection.model.AyahCollectionEntry
import kotlinx.coroutines.launch

/**
 * Dialogs for creating, renaming, deleting, editing ranges, and adding to collections.
 *
 * These are shared by the Collections tab, the collection detail screen, ayah search, and the
 * ayah selection toolbar in the reader.
 */
object CollectionDialogs {

  fun showCreateCollection(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    onCreated: (AyahCollection) -> Unit = {}
  ) {
    showTextInputDialog(
      activity = activity,
      titleRes = R.string.collection_new,
      hintRes = R.string.collection_name_hint,
      initialText = "",
      positiveRes = R.string.collection_create,
      requiredRes = R.string.collection_name_required
    ) { name ->
      activity.lifecycleScope.launch {
        val id = dao.createCollection(name)
        onCreated(AyahCollection(id = id, name = name, entryCount = 0))
      }
    }
  }

  fun showRenameCollection(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    collection: AyahCollection,
    onRenamed: () -> Unit = {}
  ) {
    showTextInputDialog(
      activity = activity,
      titleRes = R.string.collection_rename,
      hintRes = R.string.collection_name_hint,
      initialText = collection.name,
      positiveRes = R.string.collection_save,
      requiredRes = R.string.collection_name_required
    ) { name ->
      activity.lifecycleScope.launch {
        dao.renameCollection(collection.id, name)
        onRenamed()
      }
    }
  }

  fun showDeleteCollection(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    collection: AyahCollection,
    onDeleted: () -> Unit = {}
  ) {
    AlertDialog.Builder(activity)
      .setTitle(R.string.collection_delete)
      .setMessage(activity.getString(R.string.collection_delete_message, collection.name))
      .setPositiveButton(R.string.delete) { _, _ ->
        activity.lifecycleScope.launch {
          dao.deleteCollection(collection.id)
          onDeleted()
        }
      }
      .setNegativeButton(android.R.string.cancel, null)
      .show()
  }

  fun showRenameEntry(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    entry: AyahCollectionEntry,
    onRenamed: () -> Unit = {}
  ) {
    showTextInputDialog(
      activity = activity,
      titleRes = R.string.collection_entry_rename,
      hintRes = R.string.collection_entry_name,
      initialText = entry.name,
      positiveRes = R.string.collection_save,
      requiredRes = R.string.collection_entry_name_required
    ) { name ->
      activity.lifecycleScope.launch {
        dao.renameEntry(entry.id, name)
        onRenamed()
      }
    }
  }

  fun showDeleteEntry(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    entry: AyahCollectionEntry,
    onDeleted: () -> Unit = {}
  ) {
    AlertDialog.Builder(activity)
      .setTitle(R.string.collection_entry_delete)
      .setMessage(activity.getString(R.string.collection_entry_delete_message, entry.name))
      .setPositiveButton(R.string.delete) { _, _ ->
        activity.lifecycleScope.launch {
          dao.deleteEntry(entry.id)
          onDeleted()
        }
      }
      .setNegativeButton(android.R.string.cancel, null)
      .show()
  }

  /**
   * Opens a Surah & Ayah range picker to either add a new entry to [collectionId] or edit the
   * range/name of [existingEntry].
   */
  fun showRangeEntryDialog(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    quranInfo: QuranInfo,
    quranDisplayData: QuranDisplayData,
    collectionId: Long,
    existingEntry: AyahCollectionEntry? = null,
    onSaved: () -> Unit = {}
  ) {
    val view = LayoutInflater.from(activity)
      .inflate(R.layout.dialog_collection_range_picker, null)
    val startSuraSpinner = view.findViewById<Spinner>(R.id.start_sura_spinner)
    val startAyahSpinner = view.findViewById<Spinner>(R.id.start_ayah_spinner)
    val endSuraSpinner = view.findViewById<Spinner>(R.id.end_sura_spinner)
    val endAyahSpinner = view.findViewById<Spinner>(R.id.end_ayah_spinner)
    val summaryView = view.findViewById<TextView>(R.id.range_summary)
    val nameLayout = view.findViewById<TextInputLayout>(R.id.entry_name_layout)
    val nameInput = view.findViewById<TextInputEditText>(R.id.entry_name_input)

    val suraNames = (1..114).map { sura ->
      "$sura. ${quranDisplayData.getSuraName(activity, sura, false)}"
    }
    val suraAdapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, suraNames)
    startSuraSpinner.adapter = suraAdapter
    endSuraSpinner.adapter = suraAdapter

    var startSura = existingEntry?.startSura ?: 1
    var startAyah = existingEntry?.startAyah ?: 1
    var endSura = existingEntry?.endSura ?: 1
    var endAyah = existingEntry?.endAyah ?: quranInfo.getNumberOfAyahs(1)

    var customNameEdited = existingEntry != null && existingEntry.name != collectionRangeLabel(
      activity, quranDisplayData, existingEntry.start, existingEntry.end
    )
    var suppressNameWatcher = false
    var isUpdatingSpinners = false

    fun populateAyahSpinner(spinner: Spinner, sura: Int, selectedAyah: Int) {
      val maxAyah = quranInfo.getNumberOfAyahs(sura).coerceAtLeast(1)
      val clamped = selectedAyah.coerceIn(1, maxAyah)
      val numbers = (1..maxAyah).map { it.toString() }
      spinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, numbers)
      spinner.setSelection(clamped - 1, false)
    }

    fun updateSummaryAndDefaultName() {
      val count = countAyahsInRange(quranInfo, startSura, startAyah, endSura, endAyah)
      val rangeText = collectionRangeLabel(
        activity, quranDisplayData, startSura, startAyah, endSura, endAyah
      )
      summaryView.text = activity.resources.getQuantityString(
        R.plurals.collection_ayah_count,
        count,
        count
      ) + " · " + rangeText
      if (!customNameEdited) {
        suppressNameWatcher = true
        try {
          nameInput.setText(rangeText)
          nameInput.setSelection(rangeText.length)
        } finally {
          suppressNameWatcher = false
        }
      }
    }

    fun clampEndToStart() {
      if (endSura < startSura) {
        endSura = startSura
        endAyah = startAyah
        endSuraSpinner.setSelection(endSura - 1, false)
        populateAyahSpinner(endAyahSpinner, endSura, endAyah)
      } else if (endSura == startSura && endAyah < startAyah) {
        endAyah = startAyah
        endAyahSpinner.setSelection(endAyah - 1, false)
      }
    }

    isUpdatingSpinners = true
    startSuraSpinner.setSelection(startSura - 1, false)
    populateAyahSpinner(startAyahSpinner, startSura, startAyah)
    endSuraSpinner.setSelection(endSura - 1, false)
    populateAyahSpinner(endAyahSpinner, endSura, endAyah)
    if (existingEntry != null) {
      suppressNameWatcher = true
      nameInput.setText(existingEntry.name)
      nameInput.setSelection(existingEntry.name.length)
      suppressNameWatcher = false
    }
    updateSummaryAndDefaultName()
    isUpdatingSpinners = false

    nameInput.doAfterTextChanged {
      if (!suppressNameWatcher) {
        customNameEdited = true
        nameLayout.error = null
      }
    }

    startSuraSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
      override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
        if (isUpdatingSpinners) return
        val newSura = position + 1
        if (newSura == startSura) return
        isUpdatingSpinners = true
        startSura = newSura
        startAyah = 1
        populateAyahSpinner(startAyahSpinner, startSura, startAyah)
        clampEndToStart()
        updateSummaryAndDefaultName()
        isUpdatingSpinners = false
      }

      override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    startAyahSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
      override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
        if (isUpdatingSpinners) return
        isUpdatingSpinners = true
        startAyah = position + 1
        clampEndToStart()
        updateSummaryAndDefaultName()
        isUpdatingSpinners = false
      }

      override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    endSuraSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
      override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
        if (isUpdatingSpinners) return
        val newSura = position + 1
        if (newSura == endSura) return
        isUpdatingSpinners = true
        endSura = newSura
        val maxAyah = quranInfo.getNumberOfAyahs(endSura).coerceAtLeast(1)
        endAyah = if (endSura == startSura) maxOf(startAyah, maxAyah) else maxAyah
        if (endSura < startSura) {
          startSura = endSura
          startAyah = 1
          startSuraSpinner.setSelection(startSura - 1, false)
          populateAyahSpinner(startAyahSpinner, startSura, startAyah)
        }
        populateAyahSpinner(endAyahSpinner, endSura, endAyah)
        updateSummaryAndDefaultName()
        isUpdatingSpinners = false
      }

      override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    endAyahSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
      override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
        if (isUpdatingSpinners) return
        isUpdatingSpinners = true
        endAyah = position + 1
        if (endSura == startSura && endAyah < startAyah) {
          startAyah = endAyah
          startAyahSpinner.setSelection(startAyah - 1, false)
        }
        updateSummaryAndDefaultName()
        isUpdatingSpinners = false
      }

      override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    val titleRes = if (existingEntry == null) {
      R.string.collection_add_ayah_range
    } else {
      R.string.collection_entry_edit_range
    }
    val positiveRes = if (existingEntry == null) {
      R.string.collection_entry_add
    } else {
      R.string.collection_save
    }

    val dialog = AlertDialog.Builder(activity)
      .setTitle(titleRes)
      .setView(view)
      .setPositiveButton(positiveRes, null)
      .setNegativeButton(android.R.string.cancel, null)
      .create()

    dialog.setOnShowListener {
      dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val rawName = nameInput.text?.toString()?.trim().orEmpty()
        val finalName = rawName.ifEmpty {
          collectionRangeLabel(activity, quranDisplayData, startSura, startAyah, endSura, endAyah)
        }
        dialog.dismiss()
        val start = SuraAyah(startSura, startAyah)
        val end = SuraAyah(endSura, endAyah)
        activity.lifecycleScope.launch {
          if (existingEntry == null) {
            dao.addEntry(collectionId, finalName, start, end)
          } else {
            dao.updateEntryRange(existingEntry.id, finalName, start, end)
          }
          onSaved()
        }
      }
    }
    dialog.show()
  }

  fun showAddToCollection(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    quranDisplayData: QuranDisplayData,
    start: SuraAyah,
    end: SuraAyah,
    onAdded: (AyahCollection) -> Unit
  ) {
    activity.lifecycleScope.launch {
      val collections = dao.collections()
      val labels = collections.map { it.name } + activity.getString(R.string.collection_new)
      val builder = AlertDialog.Builder(activity)
        .setTitle(R.string.add_to_collection)
        .setItems(labels.toTypedArray()) { _, which ->
          if (which < collections.size) {
            showEntryName(
              activity,
              dao,
              quranDisplayData,
              collections[which],
              start,
              end,
              onAdded
            )
          } else {
            showCreateCollection(activity, dao) { created ->
              showEntryName(
                activity,
                dao,
                quranDisplayData,
                created,
                start,
                end,
                onAdded
              )
            }
          }
        }
        .setNegativeButton(android.R.string.cancel, null)
      if (collections.isEmpty()) {
        builder.setMessage(R.string.collection_list_empty)
      }
      builder.show()
    }
  }

  fun countAyahsInRange(
    quranInfo: QuranInfo,
    startSura: Int,
    startAyah: Int,
    endSura: Int,
    endAyah: Int
  ): Int {
    if (startSura == endSura) {
      return (endAyah - startAyah + 1).coerceAtLeast(0)
    }
    if (startSura > endSura) return 0
    var total = (quranInfo.getNumberOfAyahs(startSura) - startAyah + 1).coerceAtLeast(0)
    for (sura in startSura + 1 until endSura) {
      total += quranInfo.getNumberOfAyahs(sura)
    }
    total += endAyah.coerceAtLeast(0)
    return total
  }

  private fun showEntryName(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    quranDisplayData: QuranDisplayData,
    collection: AyahCollection,
    start: SuraAyah,
    end: SuraAyah,
    onAdded: (AyahCollection) -> Unit
  ) {
    val view = LayoutInflater.from(activity)
      .inflate(R.layout.dialog_add_to_collection_entry, null)
    val rangeInfo = view.findViewById<TextView>(R.id.range_info)
    val inputLayout = view.findViewById<TextInputLayout>(R.id.text_input_layout)
    val input = view.findViewById<TextInputEditText>(R.id.text_input)

    val rangeLabel = collectionRangeLabel(activity, quranDisplayData, start, end)
    rangeInfo.text = rangeLabel
    inputLayout.hint = activity.getString(R.string.collection_entry_name)
    input.setText(rangeLabel)
    input.setSelection(rangeLabel.length)

    val dialog = AlertDialog.Builder(activity)
      .setTitle(R.string.add_to_collection)
      .setView(view)
      .setPositiveButton(R.string.collection_entry_add, null)
      .setNegativeButton(android.R.string.cancel, null)
      .create()
    dialog.setOnShowListener {
      dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val name = input.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
          inputLayout.error = activity.getString(R.string.collection_entry_name_required)
          return@setOnClickListener
        }
        dialog.dismiss()
        activity.lifecycleScope.launch {
          dao.addEntry(collection.id, name, start, end)
          onAdded(collection)
        }
      }
    }
    dialog.show()
  }

  private fun showTextInputDialog(
    activity: FragmentActivity,
    @StringRes titleRes: Int,
    @StringRes hintRes: Int,
    initialText: String,
    @StringRes positiveRes: Int,
    @StringRes requiredRes: Int,
    onPositive: (String) -> Unit
  ) {
    val view = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_text, null)
    val inputLayout = view.findViewById<TextInputLayout>(R.id.text_input_layout)
    val input = view.findViewById<TextInputEditText>(R.id.text_input)

    inputLayout.hint = activity.getString(hintRes)
    input.setText(initialText)
    input.setSelection(initialText.length)

    val dialog = AlertDialog.Builder(activity)
      .setTitle(titleRes)
      .setView(view)
      .setPositiveButton(positiveRes, null)
      .setNegativeButton(android.R.string.cancel, null)
      .create()
    dialog.setOnShowListener {
      dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val text = input.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
          inputLayout.error = activity.getString(requiredRes)
          return@setOnClickListener
        }
        dialog.dismiss()
        onPositive(text)
      }
    }
    dialog.show()
  }
}
