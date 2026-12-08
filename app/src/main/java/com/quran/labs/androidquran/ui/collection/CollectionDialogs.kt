package com.quran.labs.androidquran.ui.collection

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.quran.data.core.QuranInfo
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightColor
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.HighlightColors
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
    showCollectionEditDialog(
      activity = activity,
      titleRes = R.string.collection_new,
      initialName = "",
      initialNote = "",
      initialColor = null,
      initialShowOnPage = false,
      positiveRes = R.string.collection_create
    ) { name, note, color, showOnPage ->
      activity.lifecycleScope.launch {
        val id = dao.createCollection(name, note, color, showOnPage)
        onCreated(
          AyahCollection(
            id = id,
            name = name,
            entryCount = 0,
            note = note,
            color = color,
            showOnPage = color != null && showOnPage
          )
        )
      }
    }
  }

  fun showRenameCollection(
    activity: FragmentActivity,
    dao: AyahCollectionDao,
    collection: AyahCollection,
    onRenamed: () -> Unit = {}
  ) {
    showCollectionEditDialog(
      activity = activity,
      titleRes = R.string.collection_edit,
      initialName = collection.name,
      initialNote = collection.note,
      initialColor = collection.color,
      initialShowOnPage = collection.showOnPage,
      positiveRes = R.string.collection_save
    ) { name, note, color, showOnPage ->
      activity.lifecycleScope.launch {
        dao.updateCollection(collection.id, name, note, color, showOnPage)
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
    showNameAndNoteDialog(
      activity = activity,
      titleRes = R.string.collection_entry_edit,
      nameHintRes = R.string.collection_entry_name,
      noteHintRes = R.string.collection_entry_note_hint,
      initialName = entry.name,
      initialNote = entry.note,
      positiveRes = R.string.collection_save,
      requiredRes = R.string.collection_entry_name_required
    ) { name, note ->
      activity.lifecycleScope.launch {
        dao.updateEntryDetails(entry.id, name, note)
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
    val noteInput = view.findViewById<TextInputEditText>(R.id.entry_note_input)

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
      noteInput.setText(existingEntry.note)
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
        val finalNote = noteInput.text?.toString()?.trim().orEmpty()
        dialog.dismiss()
        val start = SuraAyah(startSura, startAyah)
        val end = SuraAyah(endSura, endAyah)
        activity.lifecycleScope.launch {
          if (existingEntry == null) {
            dao.addEntry(collectionId, finalName, start, end, finalNote)
          } else {
            dao.updateEntryRange(existingEntry.id, finalName, start, end, finalNote)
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
    val noteInput = view.findViewById<TextInputEditText>(R.id.note_input)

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
        val note = noteInput.text?.toString()?.trim().orEmpty()
        dialog.dismiss()
        activity.lifecycleScope.launch {
          dao.addEntry(collection.id, name, start, end, note)
          onAdded(collection)
        }
      }
    }
    dialog.show()
  }

  private fun showCollectionEditDialog(
    activity: FragmentActivity,
    @StringRes titleRes: Int,
    initialName: String,
    initialNote: String,
    initialColor: HighlightColor?,
    initialShowOnPage: Boolean,
    @StringRes positiveRes: Int,
    onPositive: (name: String, note: String, color: HighlightColor?, showOnPage: Boolean) -> Unit
  ) {
    val view = LayoutInflater.from(activity).inflate(R.layout.dialog_collection_edit, null)
    val inputLayout = view.findViewById<TextInputLayout>(R.id.text_input_layout)
    val input = view.findViewById<TextInputEditText>(R.id.text_input)
    val noteLayout = view.findViewById<TextInputLayout>(R.id.note_input_layout)
    val noteInput = view.findViewById<TextInputEditText>(R.id.note_input)
    val colorSection = view.findViewById<View>(R.id.color_picker_section)
    val swatchesRow = view.findViewById<LinearLayout>(R.id.color_swatches_row)
    val showOnPageCheck = view.findViewById<CheckBox>(R.id.show_on_page_checkbox)

    inputLayout.hint = activity.getString(R.string.collection_name_hint)
    input.setText(initialName)
    input.setSelection(initialName.length)
    noteLayout.hint = activity.getString(R.string.collection_note_hint)
    noteInput.setText(initialNote)
    noteInput.setSelection(initialNote.length)

    colorSection.visibility = View.VISIBLE
    var selectedColor: HighlightColor? = initialColor
    showOnPageCheck.isChecked = if (initialColor != null) initialShowOnPage else true

    val density = activity.resources.displayMetrics.density
    val swatchSize = (32 * density).toInt()
    val swatchMargin = (8 * density).toInt()
    val selectedStroke = (2.5f * density).toInt()
    val normalStroke = (1 * density).toInt()
    val accentStrokeColor = ContextCompat.getColor(activity, R.color.accent_navy_gold)
    val mutedStrokeColor = ContextCompat.getColor(activity, R.color.card_stroke_color)

    val options: List<HighlightColor?> = listOf(null) + HighlightColors.sorted.map { it.highlightColor }
    val swatchViews = mutableListOf<Pair<HighlightColor?, TextView>>()

    fun refreshSwatches() {
      showOnPageCheck.visibility = if (selectedColor != null) View.VISIBLE else View.GONE
      for ((color, swatch) in swatchViews) {
        val isSelected = color == selectedColor
        val bg = GradientDrawable().apply {
          shape = GradientDrawable.OVAL
          if (color == null) {
            setColor(Color.TRANSPARENT)
          } else {
            val spec = HighlightColors[color]
            setColor(
              Color.argb(
                255,
                (spec.color.red * 255).toInt(),
                (spec.color.green * 255).toInt(),
                (spec.color.blue * 255).toInt()
              )
            )
          }
          setStroke(
            if (isSelected) selectedStroke else normalStroke,
            if (isSelected) accentStrokeColor else mutedStrokeColor
          )
        }
        swatch.background = bg
        swatch.text = when {
          color == null -> "×"
          isSelected -> "✓"
          else -> ""
        }
      }
    }

    for (color in options) {
      val swatch = TextView(activity).apply {
        layoutParams = LinearLayout.LayoutParams(swatchSize, swatchSize).apply {
          marginEnd = swatchMargin
        }
        gravity = Gravity.CENTER
        textSize = 14f
        setTextColor(
          if (color == null) {
            ContextCompat.getColor(activity, R.color.sura_details_color)
          } else {
            Color.argb(190, 0, 0, 0)
          }
        )
        contentDescription = if (color == null) {
          activity.getString(R.string.collection_color_none)
        } else {
          activity.getString(HighlightColors[color].nameResourceId)
        }
        setOnClickListener {
          val wasNull = selectedColor == null
          selectedColor = color
          if (wasNull && color != null) {
            showOnPageCheck.isChecked = true
          }
          refreshSwatches()
        }
      }
      swatchesRow.addView(swatch)
      swatchViews.add(color to swatch)
    }
    refreshSwatches()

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
          inputLayout.error = activity.getString(R.string.collection_name_required)
          return@setOnClickListener
        }
        val note = noteInput.text?.toString()?.trim().orEmpty()
        val finalColor = selectedColor
        val finalShowOnPage = finalColor != null && showOnPageCheck.isChecked
        dialog.dismiss()
        onPositive(text, note, finalColor, finalShowOnPage)
      }
    }
    dialog.show()
  }

  private fun showNameAndNoteDialog(
    activity: FragmentActivity,
    @StringRes titleRes: Int,
    @StringRes nameHintRes: Int,
    @StringRes noteHintRes: Int,
    initialName: String,
    initialNote: String,
    @StringRes positiveRes: Int,
    @StringRes requiredRes: Int,
    onPositive: (name: String, note: String) -> Unit
  ) {
    val view = LayoutInflater.from(activity).inflate(R.layout.dialog_collection_edit, null)
    val inputLayout = view.findViewById<TextInputLayout>(R.id.text_input_layout)
    val input = view.findViewById<TextInputEditText>(R.id.text_input)
    val noteLayout = view.findViewById<TextInputLayout>(R.id.note_input_layout)
    val noteInput = view.findViewById<TextInputEditText>(R.id.note_input)

    inputLayout.hint = activity.getString(nameHintRes)
    input.setText(initialName)
    input.setSelection(initialName.length)
    noteLayout.hint = activity.getString(noteHintRes)
    noteInput.setText(initialNote)
    noteInput.setSelection(initialNote.length)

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
        val note = noteInput.text?.toString()?.trim().orEmpty()
        dialog.dismiss()
        onPositive(text, note)
      }
    }
    dialog.show()
  }
}
