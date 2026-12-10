package com.quran.labs.androidquran.view;

import static com.quran.data.model.highlight.HighlightType.Mode.BACKGROUND;
import static com.quran.data.model.highlight.HighlightType.Mode.COLOR;
import static com.quran.data.model.highlight.HighlightType.Mode.HIDE;
import static com.quran.data.model.highlight.HighlightType.Mode.HIGHLIGHT;
import static com.quran.data.model.highlight.HighlightType.Mode.UNDERLAY;
import static com.quran.data.model.highlight.HighlightType.Mode.UNDERLINE;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Paint.FontMetrics;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.content.ContextCompat;
import androidx.core.view.DisplayCutoutCompat;

import android.view.HapticFeedbackConstants;
import com.quran.data.model.SuraAyah;
import com.quran.data.model.highlight.HighlightType;
import com.quran.labs.androidquran.R;
import com.quran.labs.androidquran.data.HafizCoverStyle;
import com.quran.labs.androidquran.data.HafizRevealStyle;
import com.quran.labs.androidquran.data.Constants;
import com.quran.labs.androidquran.ui.helpers.AyahHighlight;
import com.quran.labs.androidquran.ui.helpers.AyahHighlight.SingleAyahHighlight;
import com.quran.labs.androidquran.ui.helpers.AyahHighlight.TransitionAyahHighlight;
import com.quran.labs.androidquran.ui.helpers.HighlightAnimationConfig;
import com.quran.labs.androidquran.ui.helpers.HighlightTypes;
import com.quran.page.common.data.AyahBounds;
import com.quran.page.common.data.AyahCoordinates;
import com.quran.page.common.data.PageCoordinates;
import com.quran.page.common.draw.ImageDrawHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import dev.chrisbanes.insetter.Insetter;
import kotlin.Unit;

public class HighlightingImageView extends AppCompatImageView {
  // for debugging / visualizing glyph bounds:
  // when enabled, will draw bounds around each glyph to visualize the glyph bounds
  private static final boolean DEBUG_BOUNDS = false;

  // delay between words while revealing word by word continuously
  private static final long HAFIZ_CONTINUOUS_DELAY_MS = 300L;

  private static int overlayTextColor = -1;
  private static int headerFooterSize;
  private static int headerFooterFontSize;
  private static int scrollableHeaderFooterSize;
  private static int scrollableHeaderFooterFontSize;
  private static int dualPageHeaderFooterSize;
  private static int dualPageHeaderFooterFontSize;

  // Sorted map so we use highest priority highlighting when iterating
  private final SortedMap<HighlightType, Set<AyahHighlight>> currentHighlights = new TreeMap<>();

  public interface OnHafizProgressChangedListener {
    void onHafizProgressChanged(@NonNull HafizPageProgress progress);
  }

  // Hafiz mode covers every ayah on the page until it is revealed
  private boolean hafizModeEnabled = false;
  private boolean hafizPerPage = false;
  private boolean hafizShowAyahNumbers = true;
  private boolean hafizModeApplied = false;
  private int hafizFirstWordsCount = 0;
  private HafizCoverStyle hafizCoverStyle = HafizCoverStyle.BLANK;
  private final Set<String> hafizHiddenAyahs = new HashSet<>();
  // per ayah reveal progress: key -> number of revealed words
  private final Map<String, Integer> hafizRevealedWords = new HashMap<>();
  // per page reveal progress, in words from the start of the page
  private int hafizPageRevealedWords = 0;
  private SuraAyah hafizScopeStart = null;
  private SuraAyah hafizScopeEnd = null;
  private HafizPageIndex hafizPageIndex = null;
  private final List<RectF> cachedHafizCoveredRects = new ArrayList<>();
  private boolean hafizCoversDirty = true;
  private final RectF hafizCoverRect = new RectF();
  private final Paint hafizTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint hafizBlurPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final Paint hafizBlurVeilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path hafizBlurClipPath = new Path();
  private final Matrix hafizBlurMatrix = new Matrix();
  private Bitmap cachedHafizBlurredBitmap = null;
  private Drawable cachedHafizBlurredSourceDrawable = null;
  private float hafizTintCornerRadiusPx = 0f;
  private float hafizTintVerticalInsetPx = 0f;
  private final Handler hafizHandler = new Handler(Looper.getMainLooper());
  private Runnable hafizContinuousRunnable = null;
  private String hafizPeekingAyahKey = null;
  private OnHafizProgressChangedListener hafizProgressListener = null;

  private boolean isNightMode;
  private boolean isColorFilterOn;
  private int nightModeTextBrightness = Constants.DEFAULT_NIGHT_MODE_TEXT_BRIGHTNESS;
  private int nightModeBackgroundBrightness = Constants.DEFAULT_NIGHT_MODE_BACKGROUND_BRIGHTNESS;

  // Params for drawing text
  private int fontSize;
  private OverlayParams overlayParams = null;
  private RectF pageBounds = null;
  private boolean didDraw = false;
  private PageCoordinates pageCoordinates;
  private AyahCoordinates ayahCoordinates;
  private Map<AyahHighlight, List<AyahBounds>> highlightCoordinates;
  private Set<ImageDrawHelper> imageDrawHelpers;
  private ValueAnimator animator;

  private int topSafeOffset = 0;
  private int bottomSafeOffset = 0;
  private int horizontalSafeOffset = 0;
  private int verticalOffsetForScrolling = 0;

  private final ImageDrawHelper underlayHighlightsDrawer = new HighlightsDrawer(
      () -> ayahCoordinates,
      () -> highlightCoordinates,
      () -> currentHighlights,
      c -> { super.onDraw(c); return Unit.INSTANCE; },
      () -> isNightMode,
      UNDERLAY, UNDERLINE
  );

  // Draws highlights that need to run before the page image is drawn (to apply clippings)
  private final ImageDrawHelper clippingHighlightsDrawer = new HighlightsDrawer(
      () -> ayahCoordinates,
      () -> highlightCoordinates,
      () -> currentHighlights,
      c -> { super.onDraw(c); return Unit.INSTANCE; },
      () -> isNightMode,
      COLOR, HIDE
  );

  // Draws remaining highlights that need to run after the page image is drawn
  private final ImageDrawHelper highlightsDrawer = new HighlightsDrawer(
      () -> ayahCoordinates,
      () -> highlightCoordinates,
      () -> currentHighlights,
      c -> { super.onDraw(c); return null; },
      () -> isNightMode,
      HIGHLIGHT, BACKGROUND
  );

  private final ImageDrawHelper glyphBoundsDebuggingDrawer = DEBUG_BOUNDS ?
      new GlyphBoundsDebuggingDrawer(() -> ayahCoordinates) : null;

  public HighlightingImageView(Context context) {
    this(context, null);
  }

  public HighlightingImageView(Context context, AttributeSet attrs) {
    super(context, attrs);
    if (overlayTextColor == -1) {
      final Resources res = context.getResources();
      overlayTextColor = ContextCompat.getColor(context, R.color.overlay_text_color);
      headerFooterSize = res.getDimensionPixelSize(R.dimen.page_overlay_size);
      scrollableHeaderFooterSize = res.getDimensionPixelSize(R.dimen.page_overlay_size_scrollable);
      dualPageHeaderFooterSize = res.getDimensionPixelSize(R.dimen.page_overlay_size_dualPage);
      headerFooterFontSize = res.getDimensionPixelSize(R.dimen.page_overlay_font_size);
      scrollableHeaderFooterFontSize =
          res.getDimensionPixelSize(R.dimen.page_overlay_font_size_scrollable);
      dualPageHeaderFooterFontSize =
          res.getDimensionPixelSize(R.dimen.page_overlay_font_size_dualPage);
    }

    final float density = context.getResources().getDisplayMetrics().density;
    hafizTintCornerRadiusPx = 6f * density;
    hafizTintVerticalInsetPx = 2f * density;
    updateHafizTintPaintColor();

    Insetter.builder()
        .setOnApplyInsetsListener((view, insets, initialState) -> {
          final DisplayCutoutCompat cutout = insets.getDisplayCutout();
          if (cutout != null) {
            topSafeOffset = cutout.getSafeInsetTop();
            bottomSafeOffset = cutout.getSafeInsetBottom();
            horizontalSafeOffset = Math.max(cutout.getSafeInsetLeft(), cutout.getSafeInsetRight());
            setPadding(horizontalSafeOffset,
                topSafeOffset + verticalOffsetForScrolling,
                horizontalSafeOffset,
                bottomSafeOffset + verticalOffsetForScrolling);
          }
        })
        .applyToView(this);
  }

  public void setIsScrollable(boolean scrollable, boolean landscape) {
    int topBottom = scrollable ? scrollableHeaderFooterSize :
        landscape ? dualPageHeaderFooterSize : headerFooterSize;
    verticalOffsetForScrolling = topBottom;
    setPadding(horizontalSafeOffset,
        topBottom + topSafeOffset,
        horizontalSafeOffset,
        topBottom + bottomSafeOffset);
    fontSize = scrollable ? scrollableHeaderFooterFontSize :
        landscape ? dualPageHeaderFooterFontSize : headerFooterFontSize;
  }

  public void unHighlight(int surah, int ayah, HighlightType type) {
    unHighlight(surah, ayah, -1, type);
  }

  public void unHighlight(int surah, int ayah, int word, HighlightType type) {
    Set<AyahHighlight> highlights = currentHighlights.get(type);
    if (highlights != null && highlights.remove(new SingleAyahHighlight(surah, ayah, word))) {
      invalidate();
    }
  }

  public void highlightAyat(Set<String> ayahKeys, HighlightType type) {
    if (shouldRevealForHighlight(type)) {
      for (String ayahKey : ayahKeys) {
        revealAyah(ayahKey);
      }
    }
    Set<AyahHighlight> highlights = currentHighlights.get(type);
    if (highlights == null) {
      highlights = new HashSet<>();
      currentHighlights.put(type, highlights);
    }
    highlights.addAll(SingleAyahHighlight.createSet(ayahKeys));
  }

  public void unHighlight(HighlightType type) {
    if (!currentHighlights.isEmpty()) {
      currentHighlights.remove(type);
      if (type.isTransitionAnimated()) {
        //stop animation here
        if (animator != null) {
          // this check is essential because
          // if playing first time and stopping
          // before animation is setup
          animator.cancel();
        }
      }
      invalidate();
    }
  }

  public void setPageData(PageCoordinates pageCoordinates, Set<ImageDrawHelper> imageDrawHelpers) {
    this.imageDrawHelpers = imageDrawHelpers;
    this.pageCoordinates = pageCoordinates;
  }

  public void setAyahData(AyahCoordinates ayahCoordinates) {
    this.ayahCoordinates = ayahCoordinates;
    this.hafizPageIndex = ayahCoordinates != null
        ? HafizPageIndex.build(ayahCoordinates, hafizScopeStart, hafizScopeEnd)
        : null;
    highlightCoordinates = new HashMap<>();
    if (ayahCoordinates != null) {
      for (Map.Entry<String, List<AyahBounds>> entry: ayahCoordinates.getAyahCoordinates().entrySet()) {
        highlightCoordinates.put(new SingleAyahHighlight(entry.getKey()), entry.getValue());
      }
    }
    if (hafizModeEnabled && !hafizModeApplied) {
      // the coordinates arrived after hafiz mode was turned on, so apply it now
      if (hafizFirstWordsCount > 0) {
        applyHafizFirstWords();
      } else {
        hideAllAyahs();
      }
    } else {
      invalidateHafizCovers();
    }
  }

  public void setOnHafizProgressChangedListener(OnHafizProgressChangedListener listener) {
    this.hafizProgressListener = listener;
    notifyHafizProgressChanged();
  }

  public boolean isHafizModeEnabled() {
    return hafizModeEnabled;
  }

  public HafizCoverStyle getHafizCoverStyle() {
    return hafizCoverStyle;
  }

  public void setHafizScope(SuraAyah scopeStart, SuraAyah scopeEnd) {
    boolean startSame = (hafizScopeStart == null)
        ? scopeStart == null
        : hafizScopeStart.equals(scopeStart);
    boolean endSame = (hafizScopeEnd == null)
        ? scopeEnd == null
        : hafizScopeEnd.equals(scopeEnd);
    if (startSame && endSame) {
      return;
    }
    hafizScopeStart = scopeStart;
    hafizScopeEnd = scopeEnd;
    if (ayahCoordinates != null) {
      hafizPageIndex = HafizPageIndex.build(ayahCoordinates, hafizScopeStart, hafizScopeEnd);
    }
    hafizModeApplied = false;
    hafizHiddenAyahs.clear();
    hafizRevealedWords.clear();
    hafizPageRevealedWords = 0;
    hafizPeekingAyahKey = null;
    if (hafizModeEnabled) {
      if (hafizFirstWordsCount > 0) {
        applyHafizFirstWords();
      } else {
        hideAllAyahs();
      }
    } else {
      invalidateHafizCovers();
    }
    invalidate();
  }

  public void setHafizModeEnabled(
      boolean enabled, boolean perPage, boolean showAyahNumbers, int firstWordsCount) {
    setHafizModeEnabled(enabled, perPage, showAyahNumbers, firstWordsCount, hafizCoverStyle);
  }

  public void setHafizModeEnabled(
      boolean enabled,
      boolean perPage,
      boolean showAyahNumbers,
      int firstWordsCount,
      @NonNull HafizCoverStyle coverStyle) {
    final boolean onlyCoverStyleChanged = hafizModeEnabled == enabled
        && hafizPerPage == perPage
        && hafizShowAyahNumbers == showAyahNumbers
        && hafizFirstWordsCount == firstWordsCount
        && hafizCoverStyle != coverStyle;
    if (onlyCoverStyleChanged) {
      hafizCoverStyle = coverStyle;
      updateHafizTintPaintColor();
      invalidate();
      return;
    }

    final boolean optionsChanged = hafizPerPage != perPage
        || hafizShowAyahNumbers != showAyahNumbers
        || hafizFirstWordsCount != firstWordsCount
        || hafizCoverStyle != coverStyle;
    if (hafizModeEnabled == enabled && !optionsChanged) {
      return;
    }

    hafizModeEnabled = enabled;
    hafizPerPage = perPage;
    hafizShowAyahNumbers = showAyahNumbers;
    hafizCoverStyle = coverStyle;
    updateHafizTintPaintColor();
    hafizModeApplied = false;
    hafizFirstWordsCount = 0;
    hafizHiddenAyahs.clear();
    hafizRevealedWords.clear();
    hafizPageRevealedWords = 0;
    hafizPeekingAyahKey = null;
    stopHafizContinuousReveal();
    if (enabled) {
      if (firstWordsCount > 0) {
        hafizFirstWordsCount = firstWordsCount;
        applyHafizFirstWords();
      } else {
        hideAllAyahs();
      }
    } else {
      invalidateHafizCovers();
    }
    invalidate();
  }

  public HafizPageProgress getHafizProgress() {
    final HafizPageIndex index = hafizPageIndex;
    if (index == null || index.getEntries().isEmpty()) {
      return new HafizPageProgress(0, 0, 0, 0);
    }
    final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
    final int totalAyahs = entries.size();
    final int totalWords = index.totalWords(hafizShowAyahNumbers);
    if (!hafizModeEnabled) {
      return new HafizPageProgress(totalAyahs, totalAyahs, totalWords, totalWords);
    }
    int revealedAyahs = 0;
    int revealedWordsTotal = 0;
    for (int i = 0; i < totalAyahs; i++) {
      final HafizPageIndex.AyahEntry entry = entries.get(i);
      final int ayahTotal = entry.wordCount(hafizShowAyahNumbers);
      if (hafizPerPage) {
        final int baseline = entry.getHasWordData() ? Math.min(hafizFirstWordsCount, ayahTotal) : 0;
        final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
        final int rev = Math.max(
            baseline,
            Math.max(0, Math.min(ayahTotal, hafizPageRevealedWords - wordsBefore)));
        revealedWordsTotal += rev;
        if (ayahTotal > 0 && rev >= ayahTotal) {
          revealedAyahs++;
        }
      } else {
        if (hafizHiddenAyahs.contains(entry.getKey())) {
          // 0 revealed
        } else if (hafizRevealedWords.containsKey(entry.getKey())) {
          final int baseline = entry.getHasWordData() ? Math.min(hafizFirstWordsCount, ayahTotal) : 0;
          final int rev = Math.max(
              baseline,
              hafizRevealedWords.get(entry.getKey()));
          revealedWordsTotal += Math.min(rev, ayahTotal);
          if (ayahTotal > 0 && rev >= ayahTotal) {
            revealedAyahs++;
          }
        } else if (hafizFirstWordsCount > 0 && ayahTotal > 0 && entry.getHasWordData()) {
          final int rev = Math.min(hafizFirstWordsCount, ayahTotal);
          revealedWordsTotal += rev;
          if (rev >= ayahTotal) {
            revealedAyahs++;
          }
        } else {
          revealedAyahs++;
          revealedWordsTotal += ayahTotal;
        }
      }
    }
    return new HafizPageProgress(revealedAyahs, totalAyahs, revealedWordsTotal, totalWords);
  }

  public boolean isAyahHidden(int sura, int ayah) {
    if (!hafizModeEnabled) {
      return false;
    }
    if (hafizPerPage) {
      return getHafizWordCount(sura, ayah) > 0 && getHafizRevealedWords(sura, ayah) <= 0;
    }
    return hafizHiddenAyahs.contains(ayahKey(sura, ayah));
  }

  /** Number of words in the ayah that are currently revealed while hafiz mode is on. */
  public int getHafizRevealedWords(int sura, int ayah) {
    final HafizPageIndex index = hafizPageIndex;
    if (index == null) {
      return 0;
    }
    final HafizPageIndex.AyahEntry entry = index.entry(sura, ayah);
    if (entry == null) {
      return 0;
    }
    final int totalWords = entry.wordCount(hafizShowAyahNumbers);
    // the first words baseline applies to every ayah on the page that has word-level bounds
    final int baseline = entry.getHasWordData() ? Math.min(hafizFirstWordsCount, totalWords) : 0;
    if (hafizPerPage) {
      final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
      final int revealedWords =
          Math.max(0, Math.min(totalWords, hafizPageRevealedWords - wordsBefore));
      return Math.max(baseline, revealedWords);
    }
    final Integer revealedWords = hafizRevealedWords.get(entry.getKey());
    final int revealed = revealedWords == null ? 0 : revealedWords;
    return Math.max(baseline, revealed);
  }

  /** True when only part of the ayah is revealed (hafiz mode progressive reveal). */
  public boolean isAyahPartiallyRevealed(int sura, int ayah) {
    final int revealedWords = getHafizRevealedWords(sura, ayah);
    return hafizModeEnabled
        && revealedWords > 0
        && revealedWords < getHafizWordCount(sura, ayah);
  }

  /**
   * Applies the configured short press action. In per page mode this reveals the next ayah or
   * word, always starting from the beginning of the page.
   */
  public void revealHafizOnTap(int sura, int ayah, HafizRevealStyle style) {
    if (!hafizModeEnabled) {
      return;
    }
    clearHafizFirstWordsBaseline();
    stopHafizContinuousReveal();
    if (hafizPerPage) {
      if (style == HafizRevealStyle.WORD_BY_WORD) {
        revealNextHafizPageWord();
      } else {
        revealNextHafizPageAyah();
      }
    } else if (style == HafizRevealStyle.WORD_BY_WORD) {
      revealNextHafizWord(sura, ayah);
    } else {
      toggleAyahVisibility(sura, ayah);
    }
    performHafizHaptic();
  }

  /**
   * Applies the configured long press action. In per page mode this reveals everything from the
   * beginning of the page up to the pressed ayah.
   */
  public void revealHafizOnLongPress(int sura, int ayah, HafizRevealStyle style) {
    if (!hafizModeEnabled) {
      return;
    }
    if (style == HafizRevealStyle.PEEK) {
      startHafizPeek(sura, ayah);
      performHafizHaptic();
      return;
    }
    clearHafizFirstWordsBaseline();
    stopHafizContinuousReveal();
    stopHafizPeek();
    if (style == HafizRevealStyle.WORD_BY_WORD_CONTINUOUS) {
      startHafizContinuousReveal(sura, ayah);
    } else if (hafizPerPage) {
      revealHafizUpToAyah(sura, ayah);
    } else if (style == HafizRevealStyle.WORD_BY_WORD) {
      revealNextHafizWord(sura, ayah);
    } else {
      toggleAyahVisibility(sura, ayah);
    }
    performHafizHaptic();
  }

  /**
   * Temporarily reveals an ayah while the finger is held down, without altering reveal progress.
   * In per-page mode this always peeks the first hidden ayah; in per-ayah mode it peeks the
   * chosen (pressed) ayah.
   */
  public void startHafizPeek(int sura, int ayah) {
    if (!hafizModeEnabled) {
      return;
    }
    stopHafizContinuousReveal();
    final HafizPageIndex index = hafizPageIndex;
    if (index == null || index.getEntries().isEmpty()) {
      return;
    }
    String targetKey = null;
    if (hafizPerPage) {
      final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
      for (int i = 0; i < entries.size(); i++) {
        final HafizPageIndex.AyahEntry entry = entries.get(i);
        final int total = entry.wordCount(hafizShowAyahNumbers);
        if (total <= 0) {
          continue;
        }
        final int revealed = getHafizRevealedWords(entry.getSuraAyah().sura, entry.getSuraAyah().ayah);
        if (revealed < total) {
          targetKey = entry.getKey();
          break;
        }
      }
    } else if (sura > 0 && ayah > 0) {
      final HafizPageIndex.AyahEntry entry = index.entry(sura, ayah);
      if (entry != null) {
        final int total = entry.wordCount(hafizShowAyahNumbers);
        final int revealed = getHafizRevealedWords(sura, ayah);
        if (total <= 0 || revealed < total) {
          targetKey = entry.getKey();
        }
      }
    }
    if (targetKey != null && !targetKey.equals(hafizPeekingAyahKey)) {
      hafizPeekingAyahKey = targetKey;
      invalidateHafizCovers();
    }
  }

  /** Re-covers the peeked ayah when the finger lifts. */
  public void stopHafizPeek() {
    if (hafizPeekingAyahKey != null) {
      hafizPeekingAyahKey = null;
      invalidateHafizCovers();
    }
  }

  /**
   * Reveals word by word while the finger is held down. In per page mode the reveal runs from the
   * beginning of the page up to the pressed ayah; in per ayah mode it reveals the pressed ayah.
   */
  public void startHafizContinuousReveal(int sura, int ayah) {
    if (!hafizModeEnabled) {
      return;
    }
    clearHafizFirstWordsBaseline();
    stopHafizContinuousReveal();

    final boolean perPage = hafizPerPage;
    if (perPage) {
      final HafizPageIndex index = hafizPageIndex;
      final HafizPageIndex.AyahEntry entry = index != null ? index.entry(sura, ayah) : null;
      if (entry == null || entry.wordCount(hafizShowAyahNumbers) <= 0) {
        return;
      }
    }

    hafizContinuousRunnable = new Runnable() {
      @Override
      public void run() {
        if (!hafizModeEnabled || hafizPerPage != perPage) {
          hafizContinuousRunnable = null;
          return;
        }
        boolean revealed = false;
        final int totalWords = getHafizWordCount(sura, ayah);
        if (totalWords > 0 && getHafizRevealedWords(sura, ayah) < totalWords) {
          if (perPage) {
            revealNextHafizPageWord();
          } else {
            revealNextHafizWord(sura, ayah);
          }
          revealed = true;
        }
        if (revealed) {
          hafizHandler.postDelayed(this, HAFIZ_CONTINUOUS_DELAY_MS);
        } else {
          hafizContinuousRunnable = null;
        }
      }
    };
    hafizHandler.postDelayed(hafizContinuousRunnable, HAFIZ_CONTINUOUS_DELAY_MS);
  }

  /** Stops an ongoing continuous reveal (e.g. when the finger is lifted). */
  public void stopHafizContinuousReveal() {
    if (hafizContinuousRunnable != null) {
      hafizHandler.removeCallbacks(hafizContinuousRunnable);
      hafizContinuousRunnable = null;
    }
  }

  /**
   * Toggles the hafiz mode cover for an ayah. A covered or partially revealed ayah is fully
   * revealed, and an already revealed ayah is covered again.
   *
   * @return true if the ayah's visibility changed
   */
  public boolean toggleAyahVisibility(int sura, int ayah) {
    if (!hafizModeEnabled) {
      return false;
    }
    clearHafizFirstWordsBaseline();

    final String key = ayahKey(sura, ayah);
    final HafizPageIndex index = hafizPageIndex;
    if (index == null || index.entry(key) == null) {
      return false;
    }

    if (hafizHiddenAyahs.contains(key) || hafizRevealedWords.containsKey(key)) {
      uncoverAyah(key);
    } else {
      coverAyah(key);
    }
    return true;
  }

  public void revealAyah(int sura, int ayah) {
    revealAyah(ayahKey(sura, ayah));
  }

  public void revealAyah(String ayahKey) {
    if (!hafizModeEnabled) {
      return;
    }
    clearHafizFirstWordsBaseline();
    if (hafizPerPage) {
      final HafizPageIndex index = hafizPageIndex;
      final HafizPageIndex.AyahEntry entry = index != null ? index.entry(ayahKey) : null;
      if (entry != null) {
        revealHafizUpToAyah(entry.getSuraAyah().sura, entry.getSuraAyah().ayah);
      }
      return;
    }
    final boolean removedWords = hafizRevealedWords.remove(ayahKey) != null;
    final boolean removedHidden = hafizHiddenAyahs.remove(ayahKey);
    if (removedHidden || removedWords) {
      invalidateHafizCovers();
    }
  }

  /** Reveals one more word of the ayah (per ayah mode). */
  public void revealNextHafizWord(int sura, int ayah) {
    if (!hafizModeEnabled || hafizPerPage) {
      return;
    }
    clearHafizFirstWordsBaseline();
    final int totalWords = getHafizWordCount(sura, ayah);
    if (totalWords <= 0) {
      revealAyah(sura, ayah);
      return;
    }
    final String key = ayahKey(sura, ayah);
    if (!hafizHiddenAyahs.contains(key) && !hafizRevealedWords.containsKey(key)) {
      // already fully revealed
      return;
    }
    setHafizRevealedWords(sura, ayah, getHafizRevealedWords(sura, ayah) + 1);
  }

  /** Reveals the next word of the page (per page mode). */
  public void revealNextHafizPageWord() {
    if (!hafizModeEnabled || !hafizPerPage) {
      return;
    }
    final HafizPageIndex index = hafizPageIndex;
    if (index == null) {
      return;
    }
    final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
    for (int i = 0; i < entries.size(); i++) {
      final HafizPageIndex.AyahEntry entry = entries.get(i);
      final int totalWords = entry.wordCount(hafizShowAyahNumbers);
      if (totalWords <= 0) {
        continue;
      }
      final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
      final int baseline = Math.min(hafizFirstWordsCount, totalWords);
      final int revealedWords = Math.max(
          baseline,
          Math.max(0, Math.min(totalWords, hafizPageRevealedWords - wordsBefore)));
      if (revealedWords < totalWords) {
        hafizPageRevealedWords = Math.max(hafizPageRevealedWords, wordsBefore + revealedWords + 1);
        invalidateHafizCovers();
        return;
      }
    }
  }

  /** Reveals the next ayah of the page (per page mode). */
  public void revealNextHafizPageAyah() {
    if (!hafizModeEnabled || !hafizPerPage) {
      return;
    }
    clearHafizFirstWordsBaseline();
    final HafizPageIndex index = hafizPageIndex;
    if (index == null) {
      return;
    }
    final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
    for (int i = 0; i < entries.size(); i++) {
      final HafizPageIndex.AyahEntry entry = entries.get(i);
      final int totalWords = entry.wordCount(hafizShowAyahNumbers);
      if (totalWords <= 0) {
        continue;
      }
      final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
      final int revealedWords =
          Math.max(0, Math.min(totalWords, hafizPageRevealedWords - wordsBefore));
      if (revealedWords < totalWords) {
        hafizPageRevealedWords = wordsBefore + totalWords;
        invalidateHafizCovers();
        return;
      }
    }
  }

  /** Hides the last revealed ayah of the page (per page mode). */
  public void hidePreviousHafizPageAyah() {
    if (!hafizModeEnabled || !hafizPerPage) {
      return;
    }
    clearHafizFirstWordsBaseline();
    final HafizPageIndex index = hafizPageIndex;
    if (index == null) {
      return;
    }
    int targetStart = -1;
    final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
    for (int i = 0; i < entries.size(); i++) {
      final HafizPageIndex.AyahEntry entry = entries.get(i);
      final int totalWords = entry.wordCount(hafizShowAyahNumbers);
      if (totalWords <= 0) {
        continue;
      }
      final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
      final int revealedWords =
          Math.max(0, Math.min(totalWords, hafizPageRevealedWords - wordsBefore));
      if (revealedWords > 0) {
        // this is the last ayah with at least one revealed word
        targetStart = wordsBefore;
      }
    }
    if (targetStart >= 0) {
      hafizPageRevealedWords = targetStart;
      invalidateHafizCovers();
    }
  }

  /** Reveals every ayah on the page (used by the hafiz mode toolbar menu). */
  public void revealAllHafizAyahs() {
    if (!hafizModeEnabled) {
      return;
    }
    hafizFirstWordsCount = 0;
    hafizHiddenAyahs.clear();
    hafizRevealedWords.clear();
    hafizPageRevealedWords = getTotalPageWords();
    hafizModeApplied = true;
    invalidateHafizCovers();
  }

  /** Covers every ayah on the page (used by the hafiz mode toolbar menu). */
  public void hideAllHafizAyahs() {
    if (!hafizModeEnabled) {
      return;
    }
    hafizFirstWordsCount = 0;
    hafizHiddenAyahs.clear();
    hafizRevealedWords.clear();
    hafizPageRevealedWords = 0;
    if (!hafizPerPage && hafizPageIndex != null) {
      hafizHiddenAyahs.addAll(hafizPageIndex.getEntryByKey().keySet());
    }
    hafizModeApplied = true;
    invalidateHafizCovers();
  }

  /** Reveals only the first word of every ayah on the page. */
  public void revealFirstWordOfEachAyah() {
    if (!hafizModeEnabled) {
      return;
    }
    hafizFirstWordsCount = 1;
    applyHafizFirstWords();
  }

  private void applyHafizFirstWords() {
    if (hafizPageIndex == null) {
      // the coordinates are not ready yet, setAyahData will apply this state later
      return;
    }
    hafizHiddenAyahs.clear();
    hafizRevealedWords.clear();
    hafizPageRevealedWords = 0;
    hafizModeApplied = true;
    invalidateHafizCovers();
  }

  private void clearHafizFirstWordsBaseline() {
    if (hafizFirstWordsCount <= 0 || hafizPerPage) {
      // in per page mode the first words of every ayah stay revealed while the page reveal
      // continues, so the baseline is kept
      return;
    }
    final int count = hafizFirstWordsCount;
    hafizFirstWordsCount = 0;
    final HafizPageIndex index = hafizPageIndex;
    if (index != null) {
      // keep the revealed first words of each ayah and continue from there
      for (HafizPageIndex.AyahEntry entry : index.getEntries()) {
        final int totalWords = entry.wordCount(hafizShowAyahNumbers);
        if (totalWords > 0) {
          hafizRevealedWords.put(entry.getKey(), Math.min(count, totalWords));
        }
      }
    }
  }

  /** Reveals everything from the start of the page up to the given ayah (per page mode). */
  public void revealHafizUpToAyah(int sura, int ayah) {
    if (!hafizModeEnabled || !hafizPerPage) {
      return;
    }
    clearHafizFirstWordsBaseline();
    final HafizPageIndex index = hafizPageIndex;
    final HafizPageIndex.AyahEntry entry = index != null ? index.entry(sura, ayah) : null;
    if (entry == null) {
      return;
    }
    final int totalWords = entry.wordCount(hafizShowAyahNumbers);
    if (totalWords <= 0) {
      return;
    }
    final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
    hafizPageRevealedWords = Math.max(hafizPageRevealedWords, wordsBefore + totalWords);
    invalidateHafizCovers();
  }

  private void setHafizRevealedWords(int sura, int ayah, int revealedWords) {
    final String key = ayahKey(sura, ayah);
    final int totalWords = getHafizWordCount(sura, ayah);
    if (totalWords <= 0) {
      revealAyah(key);
      return;
    }

    if (revealedWords <= 0) {
      hafizRevealedWords.remove(key);
      coverAyah(key);
    } else if (revealedWords >= totalWords) {
      uncoverAyah(key);
    } else {
      hafizHiddenAyahs.remove(key);
      hafizRevealedWords.put(key, revealedWords);
      invalidateHafizCovers();
    }
  }

  private void coverAyah(String ayahKey) {
    hafizHiddenAyahs.add(ayahKey);
    hafizRevealedWords.remove(ayahKey);
    invalidateHafizCovers();
  }

  private void uncoverAyah(String ayahKey) {
    hafizHiddenAyahs.remove(ayahKey);
    hafizRevealedWords.remove(ayahKey);
    invalidateHafizCovers();
  }

  private void invalidateHafizCovers() {
    hafizCoversDirty = true;
    notifyHafizProgressChanged();
    invalidate();
  }

  private void notifyHafizProgressChanged() {
    final OnHafizProgressChangedListener listener = hafizProgressListener;
    if (listener != null) {
      listener.onHafizProgressChanged(getHafizProgress());
    }
  }

  private void performHafizHaptic() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
  }

  private int getHafizWordCount(int sura, int ayah) {
    final HafizPageIndex index = hafizPageIndex;
    if (index == null) {
      return 0;
    }
    final HafizPageIndex.AyahEntry entry = index.entry(sura, ayah);
    return entry == null ? 0 : entry.wordCount(hafizShowAyahNumbers);
  }

  private int getTotalPageWords() {
    final HafizPageIndex index = hafizPageIndex;
    return index == null ? 0 : index.totalWords(hafizShowAyahNumbers);
  }

  private void hideAllAyahs() {
    final HafizPageIndex index = hafizPageIndex;
    if (index == null || index.getEntries().isEmpty()) {
      return;
    }

    hafizRevealedWords.clear();
    hafizPageRevealedWords = 0;
    hafizHiddenAyahs.clear();
    for (HafizPageIndex.AyahEntry entry : index.getEntries()) {
      final String ayahKey = entry.getKey();
      final boolean active = isActivelyHighlighted(ayahKey);
      if (hafizPerPage) {
        if (active) {
          // keep the currently selected / playing ayah visible
          revealAyah(ayahKey);
        }
      } else if (!active) {
        hafizHiddenAyahs.add(ayahKey);
      }
    }
    hafizModeApplied = true;
    invalidateHafizCovers();
  }

  private boolean isActivelyHighlighted(String ayahKey) {
    return containsHighlight(currentHighlights.get(HighlightTypes.SELECTION), ayahKey)
        || containsHighlight(currentHighlights.get(HighlightTypes.AUDIO), ayahKey);
  }

  private static boolean containsHighlight(Set<AyahHighlight> highlights, String ayahKey) {
    if (highlights == null) {
      return false;
    }
    for (AyahHighlight highlight : highlights) {
      if (ayahKey.equals(highlight.getKey())) {
        return true;
      }
    }
    return false;
  }

  private boolean shouldRevealForHighlight(HighlightType type) {
    return hafizModeEnabled
        && (type == HighlightTypes.SELECTION || type == HighlightTypes.AUDIO);
  }

  private static String ayahKey(int sura, int ayah) {
    return sura + ":" + ayah;
  }

  public void setNightMode(boolean isNightMode, int textBrightness, int backgroundBrightness) {
    this.isNightMode = isNightMode;
    if (isNightMode) {
      nightModeTextBrightness = textBrightness;
      nightModeBackgroundBrightness = backgroundBrightness;
      // we need a new color filter now
      isColorFilterOn = false;
    }
    // Re-init overlay params color based on the new night mode setting
    initOverlayParamsColor();
    updateHafizTintPaintColor();
    adjustNightMode();
  }

  private void updateHafizTintPaintColor() {
    hafizTintPaint.setStyle(Paint.Style.FILL);
    hafizTintPaint.setColor(isNightMode ? 0x26FFFFFF : 0x1E212529);
    hafizBlurVeilPaint.setStyle(Paint.Style.FILL);
    hafizBlurVeilPaint.setColor(isNightMode ? 0x14FFFFFF : 0x0E212529);
  }

  class AnimationUpdateListener implements ValueAnimator.AnimatorUpdateListener, Animator.AnimatorListener {
    /*
    This is an inner class because it needs access to invalidate()
     */
    Set<AyahHighlight> highlights;
    TransitionAyahHighlight transitionHighlight;

    public AnimationUpdateListener(Set<AyahHighlight> highlights, TransitionAyahHighlight transitionHighlight) {
      this.highlights = highlights;
      this.transitionHighlight = transitionHighlight;
    }

    @Override
    public void onAnimationUpdate(ValueAnimator animation) {
      List<AyahBounds> value = (List<AyahBounds>) animation.getAnimatedValue();
      highlightCoordinates.put(transitionHighlight, value);
      invalidate();
    }

    @Override
    public void onAnimationStart(Animator animation) {

    }

    @Override
    public void onAnimationEnd(Animator animation) {
      highlightCoordinates.remove(transitionHighlight);
      highlights.remove(transitionHighlight);
      highlights.add(transitionHighlight.getDestination());
    }

    @Override
    public void onAnimationCancel(Animator animation) {
      highlightCoordinates.remove(transitionHighlight);
      highlights.remove(transitionHighlight);
    }

    @Override
    public void onAnimationRepeat(Animator animation) {
    }
  }

  private void highlightFloatableAyah(Set<AyahHighlight> highlights, AyahHighlight destinationHighlight, HighlightAnimationConfig config) {
    AyahHighlight previousHighlight = highlights.iterator().next();
    AyahHighlight sourceHighlight;

    List<AyahBounds> startingBounds;
    if (previousHighlight.isTransition()) {
      // The ayah changed during animating
      startingBounds = (List<AyahBounds>)animator.getAnimatedValue();
      animator.cancel();
      sourceHighlight = ((TransitionAyahHighlight)previousHighlight).getSource();
    } else {
      sourceHighlight = previousHighlight;
      startingBounds = highlightCoordinates.get(sourceHighlight);
    }

    final TransitionAyahHighlight transitionHighlight = new TransitionAyahHighlight(sourceHighlight, destinationHighlight);

    if (startingBounds == null) {
      startingBounds = new ArrayList<>();
    }

    // yes we make copies, because normalizing the bounds will change them
    List<AyahBounds> sourceBounds = new ArrayList<>(startingBounds);

    List<AyahBounds> destinationBounds = new ArrayList<>();
    final List<AyahBounds> source = highlightCoordinates.get(destinationHighlight);
    if (source != null) {
      destinationBounds.addAll(source);
    }

    highlights.clear();
    highlights.add(transitionHighlight);

    animator = ValueAnimator.ofObject(config.getTypeEvaluator(), sourceBounds, destinationBounds);

    animator.setDuration(config.getDuration());

    AnimationUpdateListener listener = new AnimationUpdateListener(highlights, transitionHighlight);
    animator.addUpdateListener(listener);
    animator.addListener(listener);
    animator.setInterpolator(config.getInterpolator());
    animator.start();
  }

  private boolean shouldFloatHighlight(Set<AyahHighlight> highlights, HighlightType type, AyahHighlight destinationHighlight) {
    // only animating AUDIO highlights, for now
    if (!type.isTransitionAnimated()) {
      return false;
    }

    // can only animate from one ayah to another, for now
    if (highlights.size() != 1 || highlightCoordinates == null) {
      return false;
    }

    AyahHighlight previousAyahHighlight = highlights.iterator().next();

    if (destinationHighlight.equals(previousAyahHighlight)) {
      // can't animate to the same location
      return false;
    }

    List<AyahBounds> startingBounds;
    if (previousAyahHighlight.isTransition()) {
      if (animator == null) {
        return false;
      }
      startingBounds = (List<AyahBounds>) animator.getAnimatedValue();
    } else {
      startingBounds = highlightCoordinates.get(previousAyahHighlight);
    }

    List<AyahBounds> destinationBounds = highlightCoordinates.get(destinationHighlight);
    // normalization needs rectangles on both sides, including when retargeting a transition.
    return startingBounds != null && !startingBounds.isEmpty()
        && destinationBounds != null && !destinationBounds.isEmpty();
  }

  public void highlightAyah(int surah, int ayah, int word, HighlightType type) {
    if (shouldRevealForHighlight(type)) {
      revealAyah(surah, ayah);
    }
    final Set<AyahHighlight> highlights = currentHighlights.get(type);
    final SingleAyahHighlight singleAyahHighlight = new SingleAyahHighlight(surah, ayah, word);
    if (highlights == null) {
      final Set<AyahHighlight> updatedHighlights = new HashSet<>();
      updatedHighlights.add(singleAyahHighlight);
      currentHighlights.put(type, updatedHighlights);
    } else if (type.isSingle()) {
      // If multiple highlighting not allowed (e.g. audio)
      // clear all others of this type first
      // only if highlight type is floatable
      if (shouldFloatHighlight(highlights, type, singleAyahHighlight)) {
        highlightFloatableAyah(highlights, singleAyahHighlight, HighlightTypes.INSTANCE.getAnimationConfig(type));
      } else {
        // cancel before replacing highlights, since its callbacks modify this set.
        if (type.isTransitionAnimated() && animator != null) {
          animator.cancel();
        }
        highlights.clear();
        highlights.add(singleAyahHighlight);
      }
    } else {
      highlights.add(singleAyahHighlight);
      currentHighlights.put(type, highlights);
    }
  }

  @Override
  public void setImageDrawable(Drawable bitmap) {
    clearHafizBlurredBitmap();
    // clear the color filter before setting the image
    clearColorFilter();
    // this allows the filter to be enabled again if needed
    isColorFilterOn = false;

    super.setImageDrawable(bitmap);
    if (bitmap != null) {
      adjustNightMode();
    }
  }

  public void adjustNightMode() {
    if (isNightMode && !isColorFilterOn) {
      float[] matrix =
          NightModeColorMatrix.create(nightModeTextBrightness, nightModeBackgroundBrightness);
      setColorFilter(new ColorMatrixColorFilter(matrix));
      isColorFilterOn = true;
    } else if (!isNightMode) {
      clearColorFilter();
      isColorFilterOn = false;
    }

    invalidate();
  }

  private static class OverlayParams {
    boolean init = false;
    Paint paint = null;
    float offsetX;
    float topBaseline;
    float bottomBaseline;
    String suraText = null;
    String juzText = null;
    String pageText = null;
    String rub3Text = null;
    String manzilText = null;
  }

  public void setOverlayText(String suraText, String juzText, String pageText, String rub3Text, String manzilText) {
    // Calculate page bounding rect from ayahinfo db
    if (pageBounds == null) {
      return;
    }

    overlayParams = new OverlayParams();
    overlayParams.suraText = suraText;
    overlayParams.juzText = juzText;
    overlayParams.pageText = pageText;
    overlayParams.rub3Text = rub3Text;
    overlayParams.manzilText = manzilText;
    overlayParams.paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DEV_KERN_TEXT_FLAG);
    overlayParams.paint.setTextSize(fontSize);
//    if (juzText.contains("ج")) {
//      // change typeface for Arabic
//      overlayParams.paint.setTypeface(TypefaceManager.getHeaderFooterTypeface(context));
//    }
    if (!didDraw) {
      invalidate();
    }
  }

  public void setPageBounds(RectF rect) {
    pageBounds = rect;
  }

  private boolean initOverlayParams(Matrix matrix) {
    if (overlayParams == null || pageBounds == null) {
      return false;
    }

    // Overlay params previously initiated; skip
    if (overlayParams.init) {
      return true;
    }

    initOverlayParamsColor();

    // Use font metrics to calculate the maximum possible height of the text
    FontMetrics fm = overlayParams.paint.getFontMetrics();

    final RectF mappedRect = new RectF();
    matrix.mapRect(mappedRect, pageBounds);

    // Calculate where the text's baseline should be
    // (for top text and bottom text)
    // (p.s. parts of the glyphs will be below the baseline such as a
    // 'y' or 'ي')
    overlayParams.topBaseline = -fm.top;
    overlayParams.bottomBaseline = getHeight() - fm.bottom;

    // Calculate the horizontal margins off the edge of screen
    overlayParams.offsetX = Math.min(
        mappedRect.left, getWidth() - mappedRect.right);

    overlayParams.init = true;
    return true;
  }

  private void initOverlayParamsColor() {
    if (overlayParams == null) {
      return;
    }
    int overlayColor = overlayTextColor;
    if (isNightMode) {
      overlayColor = Color.rgb(nightModeTextBrightness,
          nightModeTextBrightness, nightModeTextBrightness);
    }
    overlayParams.paint.setColor(overlayColor);
  }

  private void overlayText(Canvas canvas, Matrix matrix) {
    if (overlayParams == null || !initOverlayParams(matrix)) {
      return;
    }

    overlayParams.paint.setTextAlign(Align.LEFT);
    canvas.drawText(overlayParams.suraText,
        overlayParams.offsetX + horizontalSafeOffset,
        overlayParams.topBaseline + topSafeOffset,
        overlayParams.paint);
    overlayParams.paint.setTextAlign(Align.CENTER);
    canvas.drawText(overlayParams.pageText,
        getWidth() / 2.0f,
        overlayParams.bottomBaseline - bottomSafeOffset,
        overlayParams.paint);
    // Merge the current rub3 text with the juz' text
    overlayParams.paint.setTextAlign(Align.RIGHT);
    canvas.drawText(overlayParams.juzText + overlayParams.rub3Text + overlayParams.manzilText,
        (getWidth() - overlayParams.offsetX) - horizontalSafeOffset,
        overlayParams.topBaseline + topSafeOffset,
        overlayParams.paint);
    didDraw = true;
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    if (overlayParams != null) {
      overlayParams.init = false;
    }
  }

  @Override
  protected void onDraw(@NonNull Canvas canvas) {
    final Drawable d = getDrawable();
    if (d == null) {
      // no image, forget it.
      return;
    }

    // draw the highlights that go under the page image first
    if (pageCoordinates != null) {
      underlayHighlightsDrawer.draw(pageCoordinates, canvas, this);
    }

    // Save the canvas before applying any clippings
    canvas.save();

    // Draw highlights that involve clipping the canvas (HIDE, COLOR)
    // Note: this must be done before the super.onDraw call so that HighlightsDrawer has a chance
    //       to apply canvas clippings (e.g. hiding) before the image is drawn
    if (pageCoordinates != null) {
      clippingHighlightsDrawer.draw(pageCoordinates, canvas, this);
    }

    // Clip out the parts of the page that are still covered by hafiz mode
    if (hafizModeEnabled) {
      drawHafizCovers(canvas);
    }

    // Draw the page image (excluding clipped out sections)
    super.onDraw(canvas);

    // Restore the canvas to remove any clippings so the remaining highlights/drawers don't get clipped
    canvas.restore();

    // Draw subtle placeholder bars or blurred covers for covered ayahs
    if (hafizModeEnabled) {
      if (hafizCoverStyle == HafizCoverStyle.SUBTLE_TINT) {
        drawHafizTintedCovers(canvas);
      } else if (hafizCoverStyle == HafizCoverStyle.BLUR) {
        drawHafizBlurredCovers(canvas, d);
      }
    }

    // Draw remaining highlights (other than HIDE, COLOR)
    if (pageCoordinates != null) {
      highlightsDrawer.draw(pageCoordinates, canvas, this);
    }

    // Draw overlay text
    didDraw = false;
    if (overlayParams != null) {
      overlayText(canvas, getImageMatrix());
    }

    // run additional image draw helpers if any
    if (imageDrawHelpers != null && pageCoordinates != null) {
      for (ImageDrawHelper imageDrawHelper : imageDrawHelpers) {
        imageDrawHelper.draw(pageCoordinates, canvas, this);
      }
    }

    // for debugging
    if (DEBUG_BOUNDS && pageCoordinates != null) {
      glyphBoundsDebuggingDrawer.draw(pageCoordinates, canvas, this);
    }
  }

  private void rebuildHafizCoveredRectsIfNeeded() {
    if (!hafizCoversDirty) {
      return;
    }
    hafizCoversDirty = false;
    cachedHafizCoveredRects.clear();

    final HafizPageIndex index = hafizPageIndex;
    if (!hafizModeEnabled || index == null) {
      return;
    }

    final List<HafizPageIndex.AyahEntry> entries = index.getEntries();
    if (hafizPerPage) {
      for (int i = 0; i < entries.size(); i++) {
        final HafizPageIndex.AyahEntry entry = entries.get(i);
        if (hafizPeekingAyahKey != null && hafizPeekingAyahKey.equals(entry.getKey())) {
          continue;
        }
        final int totalWords = entry.wordCount(hafizShowAyahNumbers);
        if (totalWords <= 0) {
          continue;
        }
        final int baseline = entry.getHasWordData() ? Math.min(hafizFirstWordsCount, totalWords) : 0;
        final int wordsBefore = entry.wordsBefore(hafizShowAyahNumbers);
        final int revealedWords = Math.max(
            baseline,
            Math.max(0, Math.min(totalWords, hafizPageRevealedWords - wordsBefore)));
        if (revealedWords >= totalWords) {
          continue;
        }
        index.appendCoveredBounds(entry, revealedWords, hafizShowAyahNumbers, cachedHafizCoveredRects);
      }
    } else {
      for (int i = 0; i < entries.size(); i++) {
        final HafizPageIndex.AyahEntry entry = entries.get(i);
        final String key = entry.getKey();
        if (hafizPeekingAyahKey != null && hafizPeekingAyahKey.equals(key)) {
          continue;
        }
        if (hafizHiddenAyahs.contains(key)) {
          index.appendCoveredBounds(entry, 0, hafizShowAyahNumbers, cachedHafizCoveredRects);
          continue;
        }
        final int totalWords = entry.wordCount(hafizShowAyahNumbers);
        final Integer trackedRevealed = hafizRevealedWords.get(key);
        if (trackedRevealed != null) {
          if (totalWords <= 0 || trackedRevealed < totalWords) {
            index.appendCoveredBounds(
                entry, trackedRevealed, hafizShowAyahNumbers, cachedHafizCoveredRects);
          }
        } else if (hafizFirstWordsCount > 0 && totalWords > 0 && entry.getHasWordData()) {
          final int revealedWords = Math.min(hafizFirstWordsCount, totalWords);
          if (revealedWords < totalWords) {
            index.appendCoveredBounds(
                entry, revealedWords, hafizShowAyahNumbers, cachedHafizCoveredRects);
          }
        }
      }
    }
  }

  private void drawHafizCovers(Canvas canvas) {
    rebuildHafizCoveredRectsIfNeeded();
    if (cachedHafizCoveredRects.isEmpty()) {
      return;
    }
    final Matrix imageMatrix = getImageMatrix();
    final int padLeft = getPaddingLeft();
    final int padTop = getPaddingTop();
    for (int i = 0; i < cachedHafizCoveredRects.size(); i++) {
      hafizCoverRect.set(cachedHafizCoveredRects.get(i));
      imageMatrix.mapRect(hafizCoverRect);
      hafizCoverRect.offset(padLeft, padTop);
      clipOutRect(canvas, hafizCoverRect);
    }
  }

  private void drawHafizTintedCovers(Canvas canvas) {
    if (cachedHafizCoveredRects.isEmpty()) {
      return;
    }
    final Matrix imageMatrix = getImageMatrix();
    final int padLeft = getPaddingLeft();
    final int padTop = getPaddingTop();
    for (int i = 0; i < cachedHafizCoveredRects.size(); i++) {
      hafizCoverRect.set(cachedHafizCoveredRects.get(i));
      imageMatrix.mapRect(hafizCoverRect);
      hafizCoverRect.offset(padLeft, padTop);
      if (hafizCoverRect.height() > hafizTintVerticalInsetPx * 4f) {
        hafizCoverRect.inset(0f, hafizTintVerticalInsetPx);
      }
      canvas.drawRoundRect(
          hafizCoverRect, hafizTintCornerRadiusPx, hafizTintCornerRadiusPx, hafizTintPaint);
    }
  }

  private void drawHafizBlurredCovers(Canvas canvas, @NonNull Drawable drawable) {
    if (cachedHafizCoveredRects.isEmpty()) {
      return;
    }
    final Bitmap blurred = getOrCreateHafizBlurredBitmap(drawable);
    if (blurred == null) {
      drawHafizTintedCovers(canvas);
      return;
    }
    final int srcW = drawable.getIntrinsicWidth();
    final int srcH = drawable.getIntrinsicHeight();
    if (srcW <= 0 || srcH <= 0) {
      drawHafizTintedCovers(canvas);
      return;
    }

    final Matrix imageMatrix = getImageMatrix();
    final int padLeft = getPaddingLeft();
    final int padTop = getPaddingTop();
    hafizBlurClipPath.reset();
    for (int i = 0; i < cachedHafizCoveredRects.size(); i++) {
      hafizCoverRect.set(cachedHafizCoveredRects.get(i));
      imageMatrix.mapRect(hafizCoverRect);
      hafizCoverRect.offset(padLeft, padTop);
      if (hafizCoverRect.height() > hafizTintVerticalInsetPx * 4f) {
        hafizCoverRect.inset(0f, hafizTintVerticalInsetPx);
      }
      hafizBlurClipPath.addRoundRect(
          hafizCoverRect, hafizTintCornerRadiusPx, hafizTintCornerRadiusPx, Path.Direction.CW);
    }

    canvas.save();
    canvas.clipPath(hafizBlurClipPath);
    canvas.drawPath(hafizBlurClipPath, hafizBlurVeilPaint);

    hafizBlurPaint.setColorFilter(getColorFilter());
    hafizBlurPaint.setAlpha(215);
    hafizBlurMatrix.setScale(
        (float) srcW / blurred.getWidth(),
        (float) srcH / blurred.getHeight());
    hafizBlurMatrix.postConcat(imageMatrix);
    hafizBlurMatrix.postTranslate(padLeft, padTop);
    canvas.drawBitmap(blurred, hafizBlurMatrix, hafizBlurPaint);
    canvas.restore();
  }

  private Bitmap getOrCreateHafizBlurredBitmap(@NonNull Drawable drawable) {
    if (cachedHafizBlurredBitmap != null
        && !cachedHafizBlurredBitmap.isRecycled()
        && cachedHafizBlurredSourceDrawable == drawable) {
      return cachedHafizBlurredBitmap;
    }
    clearHafizBlurredBitmap();

    final int srcW = drawable.getIntrinsicWidth();
    final int srcH = drawable.getIntrinsicHeight();
    if (srcW <= 0 || srcH <= 0) {
      return null;
    }

    final int maxDim = Math.max(srcW, srcH);
    final float scale = Math.min(1f, 152f / maxDim);
    final int dstW = Math.max(8, Math.round(srcW * scale));
    final int dstH = Math.max(8, Math.round(srcH * scale));

    final Bitmap downscaled = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
    final Canvas downscaleCanvas = new Canvas(downscaled);
    if (drawable instanceof BitmapDrawable) {
      final Bitmap srcBitmap = ((BitmapDrawable) drawable).getBitmap();
      if (srcBitmap == null || srcBitmap.isRecycled()) {
        downscaled.recycle();
        return null;
      }
      final Paint scalePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
      downscaleCanvas.drawBitmap(srcBitmap, null, new Rect(0, 0, dstW, dstH), scalePaint);
    } else {
      final Rect oldBounds = drawable.copyBounds();
      drawable.setBounds(0, 0, dstW, dstH);
      drawable.draw(downscaleCanvas);
      drawable.setBounds(oldBounds);
    }

    final int radius = Math.max(dstW, dstH) >= 32 ? 2 : 1;
    applyPremultipliedBoxBlur(downscaled, radius, 2);

    cachedHafizBlurredBitmap = downscaled;
    cachedHafizBlurredSourceDrawable = drawable;
    return cachedHafizBlurredBitmap;
  }

  private void clearHafizBlurredBitmap() {
    if (cachedHafizBlurredBitmap != null && !cachedHafizBlurredBitmap.isRecycled()) {
      cachedHafizBlurredBitmap.recycle();
    }
    cachedHafizBlurredBitmap = null;
    cachedHafizBlurredSourceDrawable = null;
  }

  private static void applyPremultipliedBoxBlur(@NonNull Bitmap bitmap, int radius, int passes) {
    final int w = bitmap.getWidth();
    final int h = bitmap.getHeight();
    if (w <= 1 || h <= 1 || radius <= 0) {
      return;
    }
    final int[] pixels = new int[w * h];
    final int[] scratch = new int[w * h];
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h);

    final int window = radius * 2 + 1;
    for (int pass = 0; pass < passes; pass++) {
      // Horizontal pass: pixels -> scratch
      for (int y = 0; y < h; y++) {
        final int rowOffset = y * w;
        for (int x = 0; x < w; x++) {
          int sumA = 0;
          int sumPR = 0;
          int sumPG = 0;
          int sumPB = 0;
          for (int k = -radius; k <= radius; k++) {
            final int sx = Math.max(0, Math.min(w - 1, x + k));
            final int p = pixels[rowOffset + sx];
            final int a = (p >>> 24) & 0xFF;
            sumA += a;
            if (a > 0) {
              sumPR += ((p >>> 16) & 0xFF) * a;
              sumPG += ((p >>> 8) & 0xFF) * a;
              sumPB += (p & 0xFF) * a;
            }
          }
          final int outA = sumA / window;
          if (outA == 0) {
            scratch[rowOffset + x] = 0;
          } else {
            final int outR = Math.min(255, sumPR / sumA);
            final int outG = Math.min(255, sumPG / sumA);
            final int outB = Math.min(255, sumPB / sumA);
            scratch[rowOffset + x] = (outA << 24) | (outR << 16) | (outG << 8) | outB;
          }
        }
      }

      // Vertical pass: scratch -> pixels
      for (int x = 0; x < w; x++) {
        for (int y = 0; y < h; y++) {
          int sumA = 0;
          int sumPR = 0;
          int sumPG = 0;
          int sumPB = 0;
          for (int k = -radius; k <= radius; k++) {
            final int sy = Math.max(0, Math.min(h - 1, y + k));
            final int p = scratch[sy * w + x];
            final int a = (p >>> 24) & 0xFF;
            sumA += a;
            if (a > 0) {
              sumPR += ((p >>> 16) & 0xFF) * a;
              sumPG += ((p >>> 8) & 0xFF) * a;
              sumPB += (p & 0xFF) * a;
            }
          }
          final int outA = sumA / window;
          if (outA == 0) {
            pixels[y * w + x] = 0;
          } else {
            final int outR = Math.min(255, sumPR / sumA);
            final int outG = Math.min(255, sumPG / sumA);
            final int outB = Math.min(255, sumPB / sumA);
            pixels[y * w + x] = (outA << 24) | (outR << 16) | (outG << 8) | outB;
          }
        }
      }
    }

    bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
  }

  private static void clipOutRect(Canvas canvas, RectF rect) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      canvas.clipOutRect(rect);
    } else {
      canvas.clipRect(rect, Region.Op.DIFFERENCE);
    }
  }

  @Override
  protected void onDetachedFromWindow() {
    stopHafizContinuousReveal();
    hafizPeekingAyahKey = null;
    clearHafizBlurredBitmap();
    super.onDetachedFromWindow();
  }
}
