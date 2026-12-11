package com.quran.labs.androidquran.ui.translation

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.quran.data.core.AR_BASMALLAH
import com.quran.data.core.QuranInfo
import com.quran.data.core.getAyahWithoutBasmallah
import com.quran.common.search.SearchTextUtil
import com.quran.data.model.SuraAyah
import com.quran.data.model.highlight.HighlightType
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.CollectionNames
import com.quran.labs.androidquran.common.ui.core.HighlightColors
import com.quran.labs.androidquran.common.ui.core.QuranAccent
import com.quran.labs.androidquran.common.ui.core.ReadingBookmarkSlots
import com.quran.labs.androidquran.ui.collection.MushafAyahSnippetLoader
import com.quran.labs.androidquran.ui.helpers.ExpandFootnoteSpan
import com.quran.labs.androidquran.ui.helpers.ExpandTafseerSpan
import com.quran.labs.androidquran.ui.helpers.HighlightTypes
import com.quran.labs.androidquran.ui.helpers.UthmaniSpan
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.QuranUtils
import com.quran.labs.androidquran.view.AyahNumberView
import com.quran.labs.androidquran.view.DividerView
import com.quran.mobile.common.ui.core.R as UiCoreR
import com.quran.mobile.feature.pagetheme.PageThemeConstants
import com.quran.mobile.translation.verse.QuranAyahInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class TranslationAdapter(
  private val context: Context,
  private val recyclerView: RecyclerView,
  private val onClickListener: View.OnClickListener,
  private val onVerseSelectedListener: OnVerseSelectedListener,
  private val onJumpToVerseListener: OnJumpToAyahListener,
  private val quranInfo: QuranInfo? = null,
  private val mushafSnippetLoader: MushafAyahSnippetLoader? = null,
  private var coroutineScope: CoroutineScope? = null
) : RecyclerView.Adapter<TranslationAdapter.RowViewHolder>() {

  fun setCoroutineScope(scope: CoroutineScope?) {
    coroutineScope = scope
  }
  private val inflater: LayoutInflater = LayoutInflater.from(context)
  private val data: MutableList<TranslationViewRow> = mutableListOf()

  private var ayahFontSize: Int = 0
  private var translationFontSize: Int = 0
  private var textColor: Int = 0
  private var footnoteColor: Int = 0
  private var inlineAyahColor: Int = 0
  private var dividerColor: Int = 0
  private var arabicTextColor: Int = 0
  private var suraHeaderColor: Int = 0
  private var ayahSelectionColor: Int = 0
  private var cardSurfaceColor: Int = Color.WHITE
  private var cardStrokeColor: Int = 0x1F000000
  private var isNightMode: Boolean = false
  private var useModernMode: Boolean = true
  private val density: Float = context.resources.displayMetrics.density
  private val cardCornerRadiusPx: Float = 14f * density
  private val cardStrokeWidthPx: Int = (1f * density).toInt().coerceAtLeast(1)
  private val cardHorizontalMarginPx: Int = (12f * density).toInt()
  private val classicVerseHeightPx: Int = (64f * density).toInt()
  private val modernVerseHeightPx: Int = (48f * density).toInt()
  private val dp16: Int = (16f * density).toInt()
  private val dp14: Int = (14f * density).toInt()
  private val dp12: Int = (12f * density).toInt()
  private val dp10: Int = (10f * density).toInt()
  private val dp8: Int = (8f * density).toInt()
  private val dp6: Int = (6f * density).toInt()
  private val dp2: Int = (2f * density).toInt()

  private var highlightedAyah: Int = 0
  private var highlightedRowCount: Int = 0
  private var highlightedStartPosition: Int = 0
  private var highlightType: HighlightType? = null

  private var ayahIndicators: Map<SuraAyah, AyahIndicators> = emptyMap()

  private val expandedTafseerAyahs = mutableSetOf<Pair<Int, Int>>()
  private val expandedHyperlinks = mutableSetOf<Pair<Int, Int>>()
  private val expandedFootnotes = mutableMapOf<QuranAyahInfo, List<Int>>()

  private val defaultClickListener = View.OnClickListener { this.handleClick(it) }
  private val defaultLongClickListener = View.OnLongClickListener { this.selectVerseRows(it) }
  private val expandClickListener = View.OnClickListener { v -> toggleExpandTafseer(v) }
  private val expandHyperlinkClickListener = View.OnClickListener { v -> toggleTafseerJump(v) }

  fun getSelectedVersePopupPosition(sura: Int, ayah: Int): IntArray? {
    val (startPosition, _) = adapterInfoForAyah(sura, ayah)
    return if (startPosition > -1) {
      positionForViewHolderIndex(startPosition)
    } else {
      null
    }
  }

  private fun positionForViewHolderIndex(index: Int): IntArray? {
    val viewHolder = recyclerView.findViewHolderForAdapterPosition(index) as RowViewHolder?
    return viewHolder?.ayahNumber?.let { ayahNumberView ->
      val x = (ayahNumberView.left + ayahNumberView.boxCenterX)
      val y = (ayahNumberView.top + ayahNumberView.boxBottomY)
      intArrayOf(x, y)
    }
  }

  fun setData(data: List<TranslationViewRow>) {
    this.data.clear()
    expandedTafseerAyahs.clear()
    this.data.addAll(data)
    if (highlightedAyah > 0) {
      highlightAyah(highlightedAyah, true, highlightType ?: HighlightTypes.SELECTION, true)
    }
  }

  fun setHighlightedAyah(ayahId: Int, highlightType: HighlightType) {
    highlightAyah(ayahId, true, highlightType)
  }

  fun setAyahIndicators(indicators: Map<SuraAyah, AyahIndicators>) {
    if (indicators != ayahIndicators) {
      ayahIndicators = indicators
      notifyItemRangeChanged(0, data.size, INDICATORS_CHANGE)
    }
  }

  fun highlightedAyahInfo(): QuranAyahInfo? {
    return data.firstOrNull { it.ayahInfo.ayahId == highlightedAyah }?.ayahInfo
  }

  private fun adapterInfoForAyah(sura: Int, ayah: Int): Pair<Int, Int> {
    val matches =
      data.withIndex().filter {
        it.value.ayahInfo.sura == sura &&
            it.value.ayahInfo.ayah == ayah &&
            // don't factor in basmalah or sura name
            it.value.type > 1
      }
    return (matches.firstOrNull()?.index ?: -1) to matches.size
  }

  private fun highlightAyah(ayahId: Int, notify: Boolean, highlightedType: HighlightType, force: Boolean = false) {
    if (ayahId != highlightedAyah || force) {
      val matches = data.withIndex().filter { it.value.ayahInfo.ayahId == ayahId }
      val (startPosition, count) = (matches.firstOrNull()?.index ?: -1) to matches.size

      // highlight the newly highlighted ayah
      if (count > 0 && notify) {
        var startChangeCount = count
        var startChangeRange = startPosition
        if (highlightedRowCount > 0) {
          when {
            // merge the requests for notifyItemRangeChanged when we're either the next ayah
            highlightedStartPosition + highlightedRowCount + 1 == startPosition -> {
              startChangeRange = highlightedStartPosition
              startChangeCount += highlightedRowCount
            }
            // ... or when we're the previous ayah
            highlightedStartPosition - 1 == startPosition + count ->
              startChangeCount += highlightedRowCount
            else -> {
              // otherwise, unhighlight
              val start = highlightedStartPosition
              val changeCount = highlightedRowCount
              recyclerView.handler.post {
                notifyItemRangeChanged(start, changeCount, HIGHLIGHT_CHANGE)
              }
            }
          }
        }

        // and update rows to be highlighted
        recyclerView.post {
          notifyItemRangeChanged(startChangeRange, startChangeCount, HIGHLIGHT_CHANGE)
          val layoutManager = recyclerView.layoutManager
          if ((force || highlightedType == HighlightTypes.AUDIO) && layoutManager is LinearLayoutManager) {
            layoutManager.scrollToPositionWithOffset(startPosition, 64)
          } else {
            recyclerView.smoothScrollToPosition(startPosition)
          }
        }
      }

      highlightedAyah = ayahId
      highlightedStartPosition = startPosition
      highlightedRowCount = count
      highlightType = highlightedType
    }
  }

  fun unhighlight() {
    if (highlightedAyah > 0 && highlightedRowCount > 0) {
      val start = highlightedStartPosition
      val count = highlightedRowCount
      recyclerView.handler.post {
        notifyItemRangeChanged(start, count)
      }
    }
    highlightedAyah = 0
    highlightedRowCount = 0
    highlightedStartPosition = -1
  }

  fun refresh(quranSettings: QuranSettings) {
    this.ayahFontSize = quranSettings.ayahTextSize
    this.translationFontSize = quranSettings.translationTextSize
    this.useModernMode = quranSettings.isTranslationModernMode
    isNightMode = quranSettings.isNightMode
    if (isNightMode) {
      val textBrightness = quranSettings.pageTextBrightness
      this.textColor = Color.rgb(textBrightness, textBrightness, textBrightness)
      this.footnoteColor = ContextCompat.getColor(context, R.color.translation_footnote_color)
      this.arabicTextColor = textColor
      this.dividerColor = textColor
      this.suraHeaderColor = ContextCompat.getColor(context, R.color.translation_sura_header_night)
      this.ayahSelectionColor = ContextCompat.getColor(context, R.color.translation_ayah_selected_color_night)
      this.inlineAyahColor = QuranAccent.current.dark.toArgb()
      this.cardSurfaceColor = 0x12FFFFFF
      this.cardStrokeColor = 0x22FFFFFF
    } else {
      this.textColor = ContextCompat.getColor(context, R.color.translation_text_color)
      this.footnoteColor = ContextCompat.getColor(context, R.color.translation_footnote_color)
      this.dividerColor = ContextCompat.getColor(context, R.color.translation_divider_color)
      this.arabicTextColor = Color.BLACK
      val isSepia = quranSettings.pageTheme == PageThemeConstants.PAGE_THEME_SEPIA
      this.suraHeaderColor = ContextCompat.getColor(
        context,
        if (isSepia) {
          R.color.translation_sura_header_sepia
        } else {
          R.color.translation_sura_header
        }
      )
      this.ayahSelectionColor = ContextCompat.getColor(context, R.color.translation_ayah_selected_color)
      this.inlineAyahColor = QuranAccent.current.light.toArgb()
      this.cardSurfaceColor = if (isSepia) 0x0A604010 else 0x08000000
      this.cardStrokeColor = if (isSepia) 0x248A7248 else 0x18000000
    }

    if (this.data.isNotEmpty()) {
      notifyDataSetChanged()
    }
  }

  private fun handleClick(view: View) {
    val position = recyclerView.getChildAdapterPosition(view)
    if (highlightedAyah != 0 && position != RecyclerView.NO_POSITION) {
      val ayahInfo = data[position].ayahInfo
      if (ayahInfo.ayahId != highlightedAyah && highlightType == HighlightTypes.SELECTION) {
        onVerseSelectedListener.onVerseSelected(ayahInfo)
        return
      }
    }
    onClickListener.onClick(view)
  }

  private fun selectVerseRows(view: View): Boolean {
    val position = recyclerView.getChildAdapterPosition(view)
    if (position != RecyclerView.NO_POSITION) {
      val ayahInfo = data[position].ayahInfo
      highlightAyah(ayahInfo.ayahId, true, HighlightTypes.SELECTION)
      onVerseSelectedListener.onVerseSelected(ayahInfo)
      return true
    }
    return false
  }

  private fun toggleExpandTafseer(view: View) {
    val position = recyclerView.getChildAdapterPosition(view)
    if (position != RecyclerView.NO_POSITION) {
      val data = data[position]
      val what = data.ayahInfo.ayahId to data.translationIndex
      if (expandedTafseerAyahs.contains(what)) {
        expandedTafseerAyahs.remove(what)
      } else {
        expandedTafseerAyahs.add(what)
      }
      notifyItemChanged(position)
    }
  }

  private fun toggleTafseerJump(view: View) {
    val position = recyclerView.getChildAdapterPosition(view)
    if (position != RecyclerView.NO_POSITION) {
      val item = data[position]
      val targetAyah = item.link
      val targetPage = item.linkPage
      if (targetAyah != null && targetPage != null) {
        val match = data.indexOfFirst { it.ayahInfo.asSuraAyah() == targetAyah }
        if (match > -1) {
          recyclerView.smoothScrollToPosition(match)
        } else {
          // it's not on this page...
          onJumpToVerseListener.onJumpToAyah(targetAyah, targetPage)
        }
      }
    }
  }

  override fun getItemViewType(position: Int): Int {
    return data[position].type
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowViewHolder {
    @LayoutRes val layout = when (viewType) {
      TranslationViewRow.Type.SURA_HEADER -> R.layout.quran_translation_header_row
      TranslationViewRow.Type.BASMALLAH, TranslationViewRow.Type.QURAN_TEXT ->
        R.layout.quran_translation_arabic_row
      TranslationViewRow.Type.SPACER -> R.layout.quran_translation_spacer_row
      TranslationViewRow.Type.VERSE_NUMBER -> R.layout.quran_translation_verse_number_row
      TranslationViewRow.Type.TRANSLATOR -> R.layout.quran_translation_translator_row
      else -> R.layout.quran_translation_text_row
    }

    val view = inflater.inflate(layout, parent, false)
    return RowViewHolder(view)
  }

  override fun onViewRecycled(holder: RowViewHolder) {
    holder.loadJob?.cancel()
    holder.loadJob = null
    holder.boundSnippetKey = null
    super.onViewRecycled(holder)
  }

  private fun applyRowLayoutStyle(holder: RowViewHolder, row: TranslationViewRow) {
    val lp = holder.wrapperView.layoutParams as? ViewGroup.MarginLayoutParams
    if (lp != null) {
      val targetHMargin = if (useModernMode && row.type != TranslationViewRow.Type.SPACER) {
        cardHorizontalMarginPx
      } else {
        0
      }
      val targetTopMargin = if (useModernMode && row.type == TranslationViewRow.Type.SURA_HEADER) dp10 else 0
      val targetBottomMargin = if (useModernMode && row.type == TranslationViewRow.Type.SURA_HEADER) dp8 else 0
      var changed = false
      if (lp.marginStart != targetHMargin || lp.marginEnd != targetHMargin) {
        lp.marginStart = targetHMargin
        lp.marginEnd = targetHMargin
        changed = true
      }
      if (lp.topMargin != targetTopMargin || lp.bottomMargin != targetBottomMargin) {
        lp.topMargin = targetTopMargin
        lp.bottomMargin = targetBottomMargin
        changed = true
      }
      if (row.type == TranslationViewRow.Type.VERSE_NUMBER) {
        val targetH = if (useModernMode) modernVerseHeightPx else classicVerseHeightPx
        if (lp.height != targetH) {
          lp.height = targetH
          changed = true
        }
      }
      if (changed) {
        holder.wrapperView.layoutParams = lp
      }
    }

    when (row.type) {
      TranslationViewRow.Type.SURA_HEADER -> {
        if (useModernMode) {
          holder.wrapperView.setPadding(dp16, dp12, dp16, dp12)
        } else {
          holder.wrapperView.setPadding(dp16, dp16, dp16, dp16)
        }
      }

      TranslationViewRow.Type.BASMALLAH, TranslationViewRow.Type.QURAN_TEXT -> {
        if (useModernMode) {
          holder.wrapperView.setPadding(dp14, dp6, dp14, dp10)
        } else {
          holder.wrapperView.setPadding(dp16, dp16, dp16, dp16)
        }
      }

      TranslationViewRow.Type.TRANSLATOR -> {
        holder.text?.isAllCaps = !useModernMode
        if (useModernMode) {
          holder.wrapperView.setPadding(dp14, dp8, dp14, dp2)
        } else {
          holder.wrapperView.setPadding(dp16, dp16, dp16, dp16)
        }
      }

      TranslationViewRow.Type.TRANSLATION_TEXT -> {
        holder.text?.setLineSpacing(0f, if (useModernMode) 1.35f else 1.1f)
        if (useModernMode) {
          holder.wrapperView.setPadding(dp14, dp6, dp14, dp12)
        } else {
          holder.wrapperView.setPadding(dp16, dp16, dp16, dp16)
        }
      }

      TranslationViewRow.Type.VERSE_NUMBER -> {
        if (useModernMode) {
          holder.wrapperView.setPadding(dp14, 0, dp14, 0)
        } else {
          holder.wrapperView.setPadding(dp16, 0, dp16, 0)
        }
      }
    }
  }

  override fun onBindViewHolder(holder: RowViewHolder, position: Int) {
    holder.loadJob?.cancel()
    holder.loadJob = null
    val row = data[position]
    applyRowLayoutStyle(holder, row)
    when {
      // a row with text
      holder.text != null -> {
        // reset click listener on the text
        holder.text.setOnClickListener(defaultClickListener)

        val text: CharSequence?
        if (row.type == TranslationViewRow.Type.SURA_HEADER) {
          text = row.data
          if (useModernMode) {
            holder.text.background = GradientDrawable().apply {
              shape = GradientDrawable.RECTANGLE
              cornerRadius = cardCornerRadiusPx
              setColor(suraHeaderColor)
            }
          } else {
            holder.text.setBackgroundColor(suraHeaderColor)
          }
        } else if (row.type == TranslationViewRow.Type.BASMALLAH || row.type == TranslationViewRow.Type.QURAN_TEXT) {
          val str = SpannableString(
            if (row.type == TranslationViewRow.Type.BASMALLAH) {
              AR_BASMALLAH
            } else {
              getAyahWithoutBasmallah(
                row.ayahInfo.sura, row.ayahInfo.ayah, row.ayahInfo.arabicText!!
              )
            }
          )
          str.setSpan(UthmaniSpan(context), 0, str.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

          text = str
          holder.text.setTextColor(arabicTextColor)
          holder.text.textSize = ARABIC_MULTIPLIER * ayahFontSize
          holder.text.gravity = if (useModernMode && row.type == TranslationViewRow.Type.BASMALLAH) {
            Gravity.CENTER_HORIZONTAL
          } else {
            Gravity.START
          }

          val snippetImage = holder.mushafSnippetImage
          if (useModernMode &&
            row.type == TranslationViewRow.Type.QURAN_TEXT &&
            snippetImage != null &&
            mushafSnippetLoader != null &&
            quranInfo != null
          ) {
            val suraAyah = SuraAyah(row.ayahInfo.sura, row.ayahInfo.ayah)
            val page = quranInfo.getPageFromSuraAyah(suraAyah.sura, suraAyah.ayah)
            val ayahs = listOf(suraAyah)
            val night = isNightMode
            val bindKey = "$page:${suraAyah.sura}:${suraAyah.ayah}:$night:$arabicTextColor"
            holder.boundSnippetKey = bindKey

            val cached = mushafSnippetLoader.getCached(page, ayahs, night)
            if (cached != null) {
              snippetImage.setImageBitmap(cached)
              snippetImage.visibility = View.VISIBLE
              holder.text.visibility = View.GONE
            } else {
              snippetImage.visibility = View.GONE
              snippetImage.setImageDrawable(null)
              holder.text.visibility = View.VISIBLE
              coroutineScope?.let { scope ->
                holder.loadJob = scope.launch {
                  val bitmap = mushafSnippetLoader.loadSnippet(page, ayahs, night, arabicTextColor)
                  if (bitmap != null && !bitmap.isRecycled && holder.boundSnippetKey == bindKey) {
                    snippetImage.setImageBitmap(bitmap)
                    snippetImage.visibility = View.VISIBLE
                    holder.text.visibility = View.GONE
                  }
                }
              }
            }
          } else {
            holder.boundSnippetKey = null
            snippetImage?.visibility = View.GONE
            snippetImage?.setImageDrawable(null)
            holder.text.visibility = View.VISIBLE
          }
        } else {
          if (row.type == TranslationViewRow.Type.TRANSLATOR) {
            text = row.data
            holder.text.setTextColor(inlineAyahColor)
          } else {
            // translation
            text = row.data?.let { rowText ->
              val length = rowText.length
              val expandHyperlink =
                expandedHyperlinks.contains(row.ayahInfo.ayahId to row.translationIndex)

              if (row.link != null && !expandHyperlink) {
                holder.text.setOnClickListener(expandHyperlinkClickListener)
              }

              val spannableBuilder = SpannableStringBuilder(row.data)

              row.ayat.forEach { range ->
                val span = ForegroundColorSpan(inlineAyahColor)
                spannableBuilder.setSpan(span, range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
              }

              val expandedFootnotes = expandedFootnotes[row.ayahInfo] ?: emptyList()
              val spannable = SpannableString(
                row.footnoteCognizantText(
                  spannableBuilder,
                  expandedFootnotes,
                  ::collapsedFootnoteSpan,
                  ::expandedFootnote
                )
              )

              when {
                row.link != null && !expandHyperlink -> getAyahLink(row.link)
                length > MAX_TAFSEER_LENGTH ->
                  truncateTextIfNeeded(spannable, row.ayahInfo.ayahId, row.translationIndex)
                else -> spannable
              }
            }

            // determine text directionality
            val isRtl = when {
              row.isArabic -> true
              text != null -> SearchTextUtil.isRtl(text.toString())
              else -> false
            }

            // reset the typeface
            holder.text.typeface = null

            if (isRtl) {
              // rtl tafseer, style it
              holder.text.layoutDirection = View.LAYOUT_DIRECTION_RTL

              // only allow this for Arabic though since the Arabic font isn't compatible
              // with other RTL languages that share some Arabic characters.
              if (row.isArabic) {
                holder.text.typeface = TypefaceManager.getTafseerTypeface(context)
              }
            } else {
              holder.text.layoutDirection = View.LAYOUT_DIRECTION_INHERIT
              val settings = QuranSettings.getInstance(context)
              if (settings.wantDyslexicFontInTranslationView()){
                holder.text.typeface = TypefaceManager.getDyslexicTypeface(context)
              }
            }

            holder.text.movementMethod = LinkMovementMethod.getInstance()
            holder.text.setTextColor(textColor)
            holder.text.textSize = translationFontSize.toFloat()
          }
        }
        holder.text.text = text
      }
      // a spacer / divider row
      holder.divider != null -> {
        if (useModernMode) {
          holder.divider.toggleLine(false)
          holder.divider.unhighlight()
        } else {
          var showLine = true
          if (position + 1 < data.size) {
            val nextRow = data[position + 1]
            if (nextRow.ayahInfo.sura != row.ayahInfo.sura) {
              showLine = false
            }
          } else {
            showLine = false
          }
          holder.divider.toggleLine(showLine)
          holder.divider.setDividerColor(dividerColor)
        }
      }
      // ayah number row
      holder.ayahNumber != null -> bindAyahNumber(row, holder.ayahNumber)
    }
    updateHighlight(row, holder, position)
  }

  private fun bindAyahNumber(row: TranslationViewRow, ayahNumber: AyahNumberView) {
    val text = context.getString(R.string.sura_ayah, row.ayahInfo.sura, row.ayahInfo.ayah)
    ayahNumber.setTextColor(textColor)
    ayahNumber.setNightMode(isNightMode)
    ayahNumber.setAyah(text, indicators(row.ayahInfo))
  }

  private fun indicators(ayahInfo: QuranAyahInfo): List<AyahNumberView.Indicator> {
    val indicators = ayahIndicators[ayahInfo.asSuraAyah()] ?: AyahIndicators()
    val readingBookmarks = indicators.readingBookmarks.map { bookmark ->
      val type = HighlightTypes[bookmark.slot]
      AyahNumberView.Indicator(
        R.drawable.ic_bookmark_filled_24,
        ContextCompat.getColor(context, if (isNightMode) type.nightColorResId else type.colorResId),
        ReadingBookmarkSlots.displayName(context, bookmark),
        isReadingBookmark = true
      )
    }

    val collections = indicators.collections
    val collectionLabel = when (collections.size) {
      0 -> null
      1 -> CollectionNames.displayName(context, collections.first())
      else -> context.resources.getQuantityString(
        UiCoreR.plurals.ayah_collections, collections.size, collections.size
      )
    }
    val collection = collectionLabel?.let {
      AyahNumberView.Indicator(
        R.drawable.ic_star_24,
        ColorUtils.setAlphaComponent(textColor, 0xB3),
        it,
        isReadingBookmark = false
      )
    }
    return readingBookmarks + listOfNotNull(collection)
  }

  private fun collapsedFootnoteSpan(number: Int): SpannableString {
    val text = QuranUtils.getLocalizedNumber(number)
    val spannable = SpannableString(text)
    spannable.setSpan(SuperscriptSpan(), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    spannable.setSpan(RelativeSizeSpan(0.7f), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    spannable.setSpan(ExpandFootnoteSpan(number, ::expandFootnote), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    spannable.setSpan(ForegroundColorSpan(inlineAyahColor), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return spannable
  }

  private fun expandedFootnote(
    spannableStringBuilder: SpannableStringBuilder,
    start: Int,
    end: Int
  ): SpannableStringBuilder {
    val span = RelativeSizeSpan(0.7f)
    val colorSpan = ForegroundColorSpan(footnoteColor)
    spannableStringBuilder.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    spannableStringBuilder.setSpan(colorSpan, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return spannableStringBuilder
  }

  private fun expandFootnote(view: View, number: Int) {
    val position = recyclerView.getChildAdapterPosition(view)
    if (position != RecyclerView.NO_POSITION) {
      val data = data[position]
      val expanded = expandedFootnotes[data.ayahInfo] ?: listOf()
      expandedFootnotes[data.ayahInfo] = expanded + number
      notifyItemChanged(position)
    }
  }

  private fun getAyahLink(link: SuraAyah): CharSequence {
    return context.getString(R.string.see_tafseer_of_verse, link.ayah)
  }

  private fun truncateTextIfNeeded(
    text: CharSequence,
    ayahId: Int,
    translationIndex: Int
  ): CharSequence {
    if (text.length > MAX_TAFSEER_LENGTH &&
      !expandedTafseerAyahs.contains(ayahId to translationIndex)
    ) {
      // let's truncate
      val lastSpace = text.indexOf(' ', MAX_TAFSEER_LENGTH)
      if (lastSpace != -1) {
        return SpannableStringBuilder(text.subSequence(0, lastSpace + 1)).apply {
          append(context.getString(R.string.more_arabic))
          setSpan(
            ExpandTafseerSpan(expandClickListener),
            lastSpace + 1,
            this.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
          )
          setSpan(
            ForegroundColorSpan(inlineAyahColor),
            lastSpace + 1,
            this.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
          )
        }
      }
    }
    return text
  }

  override fun onBindViewHolder(holder: RowViewHolder, position: Int, payloads: List<Any>) {
    if (payloads.contains(HIGHLIGHT_CHANGE) || payloads.contains(INDICATORS_CHANGE)) {
      val row = data[position]
      if (payloads.contains(INDICATORS_CHANGE) && holder.ayahNumber != null) {
        bindAyahNumber(row, holder.ayahNumber)
      }
      updateHighlight(row, holder, position)
    } else {
      super.onBindViewHolder(holder, position, payloads)
    }
  }

  private fun isCardRow(type: Int): Boolean {
    return type != TranslationViewRow.Type.SURA_HEADER &&
      type != TranslationViewRow.Type.BASMALLAH &&
      type != TranslationViewRow.Type.SPACER
  }

  private fun updateHighlight(row: TranslationViewRow, holder: RowViewHolder, position: Int) {
    val isHighlighted = row.ayahInfo.ayahId == highlightedAyah
    val highlightColor = if (isHighlighted) ayahSelectionColor else savedHighlightColor(row.ayahInfo)

    if (!useModernMode) {
      if (isCardRow(row.type)) {
        holder.wrapperView.setBackgroundColor(highlightColor)
      } else if (holder.divider != null) {
        if (highlightColor != 0) {
          holder.divider.highlight(highlightColor)
        } else {
          holder.divider.unhighlight()
        }
      } else if (row.type == TranslationViewRow.Type.BASMALLAH) {
        holder.wrapperView.background = null
      }
      return
    }

    if (!isCardRow(row.type)) {
      if (row.type == TranslationViewRow.Type.BASMALLAH) {
        holder.wrapperView.background = null
      } else if (holder.divider != null) {
        holder.divider.unhighlight()
      }
      return
    }

    val fillColor = if (highlightColor != 0) {
      ColorUtils.compositeColors(highlightColor, cardSurfaceColor)
    } else {
      cardSurfaceColor
    }

    val isTop = position == 0 || !isCardRow(data[position - 1].type) ||
      data[position - 1].ayahInfo.ayahId != row.ayahInfo.ayahId
    val isBottom = position + 1 >= data.size || !isCardRow(data[position + 1].type) ||
      data[position + 1].ayahInfo.ayahId != row.ayahInfo.ayahId

    val topR = if (isTop) cardCornerRadiusPx else 0f
    val botR = if (isBottom) cardCornerRadiusPx else 0f
    holder.wrapperView.background = GradientDrawable().apply {
      shape = GradientDrawable.RECTANGLE
      cornerRadii = floatArrayOf(topR, topR, topR, topR, botR, botR, botR, botR)
      setColor(fillColor)
      if (isTop && isBottom) {
        setStroke(cardStrokeWidthPx, cardStrokeColor)
      }
    }
  }

  private fun savedHighlightColor(ayahInfo: QuranAyahInfo): Int {
    val highlight = ayahIndicators[ayahInfo.asSuraAyah()]?.highlight ?: return 0
    val color = ContextCompat.getColor(context, HighlightColors[highlight].colorResourceId)
    return ColorUtils.setAlphaComponent(color, SAVED_HIGHLIGHT_ALPHA)
  }

  override fun getItemCount(): Int = data.size

  internal inner class RowViewHolder(val wrapperView: View) : RecyclerView.ViewHolder(wrapperView) {
    val text: TextView? = wrapperView.findViewById(R.id.text)
    val mushafSnippetImage: ImageView? = wrapperView.findViewById(R.id.mushaf_snippet_image)
    val divider: DividerView? = wrapperView.findViewById(R.id.divider)
    val ayahNumber: AyahNumberView? = wrapperView.findViewById(R.id.ayah_number)
    var loadJob: Job? = null
    var boundSnippetKey: String? = null

    init {
      wrapperView.setOnClickListener(defaultClickListener)
      wrapperView.setOnLongClickListener(defaultLongClickListener)
    }
  }

  internal interface OnVerseSelectedListener {
    fun onVerseSelected(ayahInfo: QuranAyahInfo)
  }

  internal interface OnJumpToAyahListener {
    fun onJumpToAyah(target: SuraAyah, page: Int)
  }

  companion object {
    const val ARABIC_MULTIPLIER = 1.4f
    private const val MAX_TAFSEER_LENGTH = 750
    private const val HIGHLIGHT_CHANGE = 1
    private const val INDICATORS_CHANGE = 2
    private const val SAVED_HIGHLIGHT_ALPHA = 0x4D
  }
}
