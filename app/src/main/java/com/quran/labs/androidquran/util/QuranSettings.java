package com.quran.labs.androidquran.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.preference.PreferenceManager;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.quran.common.upgrade.PreferencesUpgrade;
import com.quran.data.model.SuraAyah;
import com.quran.labs.androidquran.BuildConfig;
import com.quran.labs.androidquran.R;
import com.quran.labs.androidquran.data.Constants;
import com.quran.labs.androidquran.data.HafizCoverStyle;
import com.quran.labs.androidquran.data.HafizModeType;
import com.quran.labs.androidquran.data.HafizRevealStyle;
import com.quran.labs.androidquran.service.QuranDownloadService;
import com.quran.mobile.feature.pagetheme.PageTheme;
import com.quran.mobile.feature.pagetheme.PageThemeConstants;
import com.quran.mobile.feature.pagetheme.PageThemeSettings;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;


public class QuranSettings implements PageThemeSettings {
  private static final String PREFS_FILE = "com.quran.labs.androidquran.per_installation";
  private static final String PREF_AYAH_SEARCH_VOCAL = "ayah_search_vocal";
  private static final String PREF_AYAH_SEARCH_SHOW_TRANSLATION = "ayah_search_show_translation";
  private static final String PREF_AYAH_SEARCH_SHOW_SIMILARITY = "ayah_search_show_similarity";
  private static final String PREF_AYAH_SEARCH_RECENT_QUERIES = "ayah_search_recent_queries";
  private static final String PREF_KEEP_NAVIGATION_BAR = "keepNavigationBarVisible";
  private static final String PREF_COLLECTION_READING_SHOW_TRANSLATION =
      "collection_reading_show_translation";
  private static final String PREF_COLLECTIONS_COLLAPSED = "collections_collapsed";
  private static final String PREF_READING_BOOKMARKS_COLLAPSED = "reading_bookmarks_collapsed";
  private static final String PREF_TAGS_COLLAPSED = "tags_collapsed";
  private static final String PREF_COLLECTION_READING_CONTINUOUS = "collection_reading_continuous";
  private static final String PREF_COLLECTION_READING_MODE = "collection_reading_mode";
  private static final String PREF_COLLECTION_READING_STYLE = "collection_reading_style";
  private static final String PREF_COLLECTION_READING_TEXT_SIZE = "collection_reading_text_size";
  private static final String PREF_AYAH_SEARCH_USE_MUSHAF = "ayah_search_use_mushaf";
  private static final String PREF_TRANSLATION_MODERN_MODE = "translation_modern_mode";
  private static final String PREF_MIGRATED_UNIFIED_COLLECTIONS = "migrated_unified_collections";
  private static final String PREF_HAFIZ_BAR_X_FRACTION = "hafiz_bar_x_fraction";
  private static final String PREF_HAFIZ_BAR_Y_FRACTION = "hafiz_bar_y_fraction";
  private static final String PREF_SHOW_JUZ_TAB = "showJuzTab";
  private static final String PREF_SHOW_KHATAM_PLAN = "showKhatamPlan";
  private static final String PREF_HIFZ_SORT_BY = "hifz_sort_by";
  private static final String PREF_HIFZ_SORT_ASC = "hifz_sort_asc";
  private static final String PREF_COLLECTION_SORT_PREFIX = "collection_sort_";

  private volatile SuraAyah activeHifzScopeStart = null;
  private volatile SuraAyah activeHifzScopeEnd = null;

  private static QuranSettings instance;

  private final Context appContext;
  private final SharedPreferences prefs;
  private final SharedPreferences perInstallationPrefs;

  public static synchronized QuranSettings getInstance(@NonNull Context context) {
    if (instance == null) {
      instance = new QuranSettings(context.getApplicationContext());
    }
    return instance;
  }

  @VisibleForTesting
  public static void setInstance(QuranSettings settings) {
    instance = settings;
  }

  private QuranSettings(@NonNull Context appContext) {
    this.appContext = appContext;
    prefs = PreferenceManager.getDefaultSharedPreferences(appContext);
    perInstallationPrefs = appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
  }

  public void registerPreferencesListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
    prefs.registerOnSharedPreferenceChangeListener(listener);
  }

  public void unregisterPreferencesListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
    prefs.unregisterOnSharedPreferenceChangeListener(listener);
  }

  public boolean isLockOrientation() {
    return prefs.getBoolean(Constants.PREF_LOCK_ORIENTATION, false);
  }

  public boolean isLandscapeOrientation() {
    return prefs.getBoolean(Constants.PREF_LANDSCAPE_ORIENTATION, false);
  }

  public boolean navigateWithVolumeKeys() {
    return prefs.getBoolean(Constants.PREF_USE_VOLUME_KEY_NAV, false);
  }

  public boolean isKeepNavigationBarVisible() {
    return prefs.getBoolean(PREF_KEEP_NAVIGATION_BAR, false);
  }

  public void setKeepNavigationBarVisible(boolean keepVisible) {
    prefs.edit().putBoolean(PREF_KEEP_NAVIGATION_BAR, keepVisible).apply();
  }

  public boolean shouldStream() {
    return prefs.getBoolean(Constants.PREF_PREFER_STREAMING, false);
  }

  public boolean isAyahSearchVocal() {
    return prefs.getBoolean(PREF_AYAH_SEARCH_VOCAL, true);
  }

  public void setAyahSearchVocal(boolean vocal) {
    prefs.edit().putBoolean(PREF_AYAH_SEARCH_VOCAL, vocal).apply();
  }

  public boolean isAyahSearchShowTranslation() {
    return prefs.getBoolean(PREF_AYAH_SEARCH_SHOW_TRANSLATION, true);
  }

  public void setAyahSearchShowTranslation(boolean showTranslation) {
    prefs.edit().putBoolean(PREF_AYAH_SEARCH_SHOW_TRANSLATION, showTranslation).apply();
  }

  public boolean isAyahSearchShowSimilarity() {
    return prefs.getBoolean(PREF_AYAH_SEARCH_SHOW_SIMILARITY, false);
  }

  public void setAyahSearchShowSimilarity(boolean showSimilarity) {
    prefs.edit().putBoolean(PREF_AYAH_SEARCH_SHOW_SIMILARITY, showSimilarity).apply();
  }

  public String getAyahSearchRecentQueries() {
    return prefs.getString(PREF_AYAH_SEARCH_RECENT_QUERIES, "");
  }

  public void setAyahSearchRecentQueries(String encodedQueries) {
    prefs.edit().putString(PREF_AYAH_SEARCH_RECENT_QUERIES, encodedQueries).apply();
  }

  public boolean isCollectionReadingShowTranslation() {
    return prefs.getBoolean(PREF_COLLECTION_READING_SHOW_TRANSLATION, true);
  }

  public void setCollectionReadingShowTranslation(boolean showTranslation) {
    prefs.edit().putBoolean(PREF_COLLECTION_READING_SHOW_TRANSLATION, showTranslation).apply();
  }

  public boolean areCollectionsCollapsed() {
    return prefs.getBoolean(PREF_COLLECTIONS_COLLAPSED, false);
  }

  public void setCollectionsCollapsed(boolean collapsed) {
    prefs.edit().putBoolean(PREF_COLLECTIONS_COLLAPSED, collapsed).apply();
  }

  public boolean areReadingBookmarksCollapsed() {
    return prefs.getBoolean(PREF_READING_BOOKMARKS_COLLAPSED, false);
  }

  public void setReadingBookmarksCollapsed(boolean collapsed) {
    prefs.edit().putBoolean(PREF_READING_BOOKMARKS_COLLAPSED, collapsed).apply();
  }

  public boolean areTagsCollapsed() {
    return prefs.getBoolean(PREF_TAGS_COLLAPSED, false);
  }

  public void setTagsCollapsed(boolean collapsed) {
    prefs.edit().putBoolean(PREF_TAGS_COLLAPSED, collapsed).apply();
  }

  public boolean isCollectionReadingContinuous() {
    return prefs.getBoolean(PREF_COLLECTION_READING_CONTINUOUS, false);
  }

  public void setCollectionReadingContinuous(boolean continuous) {
    prefs.edit().putBoolean(PREF_COLLECTION_READING_CONTINUOUS, continuous).apply();
  }

  public String getCollectionReadingMode() {
    String stored = prefs.getString(PREF_COLLECTION_READING_MODE, null);
    if (stored != null) {
      return stored;
    }
    if (prefs.contains(PREF_COLLECTION_READING_CONTINUOUS)) {
      return isCollectionReadingContinuous() ? "continuous" : "cards";
    }
    return "continuous";
  }

  public void setCollectionReadingMode(String mode) {
    prefs.edit()
        .putString(PREF_COLLECTION_READING_MODE, mode)
        .putBoolean(PREF_COLLECTION_READING_CONTINUOUS, "continuous".equals(mode))
        .apply();
  }

  public String getCollectionReadingStyle() {
    String stored = prefs.getString(PREF_COLLECTION_READING_STYLE, null);
    if (stored != null) {
      return stored;
    }
    return "mushaf";
  }

  public void setCollectionReadingStyle(String style) {
    prefs.edit().putString(PREF_COLLECTION_READING_STYLE, style).apply();
  }

  public boolean isAyahSearchUseMushaf() {
    return prefs.getBoolean(PREF_AYAH_SEARCH_USE_MUSHAF, false);
  }

  public void setAyahSearchUseMushaf(boolean useMushaf) {
    prefs.edit().putBoolean(PREF_AYAH_SEARCH_USE_MUSHAF, useMushaf).apply();
  }

  public boolean isTranslationModernMode() {
    return prefs.getBoolean(PREF_TRANSLATION_MODERN_MODE, true);
  }

  public void setTranslationModernMode(boolean modern) {
    prefs.edit().putBoolean(PREF_TRANSLATION_MODERN_MODE, modern).apply();
  }

  public int getCollectionReadingTextSize() {
    return prefs.getInt(PREF_COLLECTION_READING_TEXT_SIZE, 24);
  }

  public void setCollectionReadingTextSize(int sizeSp) {
    prefs.edit().putInt(PREF_COLLECTION_READING_TEXT_SIZE, sizeSp).apply();
  }

  public boolean hasMigratedUnifiedCollections() {
    return prefs.getBoolean(PREF_MIGRATED_UNIFIED_COLLECTIONS, false);
  }

  public void setMigratedUnifiedCollections(boolean migrated) {
    prefs.edit().putBoolean(PREF_MIGRATED_UNIFIED_COLLECTIONS, migrated).apply();
  }

  public boolean isShowJuzTab() {
    return prefs.getBoolean(PREF_SHOW_JUZ_TAB, false);
  }

  public boolean isShowKhatamPlan() {
    return prefs.getBoolean(PREF_SHOW_KHATAM_PLAN, true);
  }

  public void setShowKhatamPlan(boolean show) {
    prefs.edit().putBoolean(PREF_SHOW_KHATAM_PLAN, show).apply();
  }

  public String getHifzSortBy() {
    return prefs.getString(PREF_HIFZ_SORT_BY, "DEADLINE");
  }

  public boolean isHifzSortAscending() {
    return prefs.getBoolean(PREF_HIFZ_SORT_ASC, true);
  }

  public void setHifzSort(String sortBy, boolean ascending) {
    prefs.edit()
        .putString(PREF_HIFZ_SORT_BY, sortBy)
        .putBoolean(PREF_HIFZ_SORT_ASC, ascending)
        .apply();
  }

  public String getCollectionSortOrder(long collectionId) {
    return prefs.getString(PREF_COLLECTION_SORT_PREFIX + collectionId, "MANUAL");
  }

  public void setCollectionSortOrder(long collectionId, String sortKey) {
    prefs.edit()
        .putString(PREF_COLLECTION_SORT_PREFIX + collectionId, sortKey)
        .apply();
  }

  public SuraAyah getActiveHifzScopeStart() {
    return activeHifzScopeStart;
  }

  public SuraAyah getActiveHifzScopeEnd() {
    return activeHifzScopeEnd;
  }

  public void setActiveHifzScope(SuraAyah start, SuraAyah end) {
    this.activeHifzScopeStart = start;
    this.activeHifzScopeEnd = end;
  }

  public float getHafizBarXFraction() {
    return prefs.getFloat(PREF_HAFIZ_BAR_X_FRACTION, 0.5f);
  }

  public float getHafizBarYFraction() {
    return prefs.getFloat(PREF_HAFIZ_BAR_Y_FRACTION, 1.0f);
  }

  public boolean hasCustomHafizBarPosition() {
    return prefs.contains(PREF_HAFIZ_BAR_X_FRACTION) || prefs.contains(PREF_HAFIZ_BAR_Y_FRACTION);
  }

  public void setHafizBarPosition(float xFraction, float yFraction) {
    prefs.edit()
        .putFloat(PREF_HAFIZ_BAR_X_FRACTION, Math.max(0f, Math.min(1f, xFraction)))
        .putFloat(PREF_HAFIZ_BAR_Y_FRACTION, Math.max(0f, Math.min(1f, yFraction)))
        .apply();
  }

  public void resetHafizBarPosition() {
    prefs.edit()
        .remove(PREF_HAFIZ_BAR_X_FRACTION)
        .remove(PREF_HAFIZ_BAR_Y_FRACTION)
        .apply();
  }

  @Override
  public boolean isNightMode() {
    String appearance = getPageAppearance();
    if (PageThemeConstants.PAGE_APPEARANCE_AUTOMATIC.equals(appearance)) {
      boolean systemNight = (Resources.getSystem().getConfiguration().uiMode
          & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
      return ThemeUtil.isDarkAppearance(currentTheme(), systemNight);
    }
    return PageThemeConstants.PAGE_APPEARANCE_DARK.equals(appearance);
  }

  @Override
  public boolean hasOldBackgroundOption() {
    return prefs.contains(Constants.PREF_USE_OLD_BACKGROUND);
  }

  @Override
  public boolean useOldBackground() {
    return prefs.getBoolean(Constants.PREF_USE_OLD_BACKGROUND, false);
  }

  @Override
  public void setUseOldBackground(boolean useOldBackground) {
    prefs.edit().putBoolean(Constants.PREF_USE_OLD_BACKGROUND, useOldBackground).apply();
  }

  @Override
  public int getNightModeTextBrightness() {
    return Math.max(PageThemeConstants.MIN_NIGHT_MODE_TEXT_BRIGHTNESS,
        prefs.getInt(Constants.PREF_NIGHT_MODE_TEXT_BRIGHTNESS,
            Constants.DEFAULT_NIGHT_MODE_TEXT_BRIGHTNESS));
  }

  @Override
  public void setNightModeTextBrightness(int brightness) {
    prefs.edit().putInt(Constants.PREF_NIGHT_MODE_TEXT_BRIGHTNESS, brightness).apply();
  }

  @Override
  public int getNightModeBackgroundBrightness() {
    return prefs.getInt(Constants.PREF_NIGHT_MODE_BACKGROUND_BRIGHTNESS,
        Constants.DEFAULT_NIGHT_MODE_BACKGROUND_BRIGHTNESS);
  }

  @Override
  public void setNightModeBackgroundBrightness(int brightness) {
    prefs.edit().putInt(Constants.PREF_NIGHT_MODE_BACKGROUND_BRIGHTNESS, brightness).apply();
  }

  @Override
  public int getPageTextBrightness() {
    // avoid damaging the looks of the Quran page
    int brightness = (int) (50 * Math.log1p(getNightModeBackgroundBrightness()) +
        getNightModeTextBrightness());
    return Math.min(brightness, 255);
  }

  public boolean highlightBookmarks() {
    return prefs.getBoolean(Constants.PREF_HIGHLIGHT_BOOKMARKS, true);
  }

  public boolean shouldOverlayPageInfo() {
    return prefs.getBoolean(Constants.PREF_OVERLAY_PAGE_INFO, true);
  }

  public void setShouldOverlayPageInfo(boolean shouldOverlay) {
    prefs.edit().putBoolean(Constants.PREF_OVERLAY_PAGE_INFO, shouldOverlay).apply();
  }

  public boolean shouldDisplayMarkerPopup() {
    return prefs.getBoolean(Constants.PREF_DISPLAY_MARKER_POPUP, true);
  }

  public boolean shouldHighlightBookmarks() {
    return prefs.getBoolean(Constants.PREF_HIGHLIGHT_BOOKMARKS, true);
  }

  public boolean isHafizModeEnabled() {
    return prefs.getBoolean(Constants.PREF_HAFIZ_MODE, false);
  }

  public void setHafizModeEnabled(boolean enabled) {
    prefs.edit().putBoolean(Constants.PREF_HAFIZ_MODE, enabled).apply();
  }

  public String getHafizModeType() {
    return prefs.getString(Constants.PREF_HAFIZ_MODE_TYPE, HafizModeType.PAGE.getKey());
  }

  public void setHafizModeType(String type) {
    prefs.edit().putString(Constants.PREF_HAFIZ_MODE_TYPE, type).apply();
  }

  public boolean isHafizShowAyahNumbers() {
    return prefs.getBoolean(Constants.PREF_HAFIZ_SHOW_AYAH_NUMBERS, true);
  }

  public boolean isHafizSwipeEnabled() {
    return prefs.getBoolean(Constants.PREF_HAFIZ_SWIPE_ENABLED, true);
  }

  public void setHafizSwipeEnabled(boolean enabled) {
    prefs.edit().putBoolean(Constants.PREF_HAFIZ_SWIPE_ENABLED, enabled).apply();
  }

  public int getHafizFirstWordsCount() {
    return prefs.getInt(Constants.PREF_HAFIZ_FIRST_WORDS_COUNT, 0);
  }

  public void setHafizFirstWordsCount(int count) {
    prefs.edit().putInt(Constants.PREF_HAFIZ_FIRST_WORDS_COUNT, count).apply();
  }

  public void setHafizShowAyahNumbers(boolean showAyahNumbers) {
    prefs.edit().putBoolean(Constants.PREF_HAFIZ_SHOW_AYAH_NUMBERS, showAyahNumbers).apply();
  }

  public String getHafizLongPressStyle() {
    return getHafizLongPressStyleForMode(HafizModeType.fromKey(getHafizModeType()));
  }

  public String getHafizLongPressStyleForMode(HafizModeType mode) {
    final String key = mode == HafizModeType.PAGE
        ? Constants.PREF_HAFIZ_PAGE_LONG_PRESS_STYLE
        : Constants.PREF_HAFIZ_AYAH_LONG_PRESS_STYLE;
    final String raw;
    if (prefs.contains(key)) {
      raw = prefs.getString(key, HafizRevealStyle.REVEAL.getKey());
    } else if (prefs.contains(Constants.PREF_HAFIZ_LONG_PRESS_STYLE)) {
      raw = prefs.getString(Constants.PREF_HAFIZ_LONG_PRESS_STYLE, HafizRevealStyle.REVEAL.getKey());
    } else {
      raw = HafizRevealStyle.REVEAL.getKey();
    }
    if (mode == HafizModeType.PAGE && HafizRevealStyle.WORD_BY_WORD.getKey().equals(raw)) {
      return HafizRevealStyle.REVEAL.getKey();
    }
    return raw;
  }

  public void setHafizLongPressStyle(String style) {
    setHafizLongPressStyleForMode(HafizModeType.fromKey(getHafizModeType()), style);
  }

  public void setHafizLongPressStyleForMode(HafizModeType mode, String style) {
    final String key = mode == HafizModeType.PAGE
        ? Constants.PREF_HAFIZ_PAGE_LONG_PRESS_STYLE
        : Constants.PREF_HAFIZ_AYAH_LONG_PRESS_STYLE;
    prefs.edit().putString(key, style).apply();
  }

  public String getHafizShortPressStyle() {
    return getHafizShortPressStyleForMode(HafizModeType.fromKey(getHafizModeType()));
  }

  public String getHafizShortPressStyleForMode(HafizModeType mode) {
    final String key = mode == HafizModeType.PAGE
        ? Constants.PREF_HAFIZ_PAGE_SHORT_PRESS_STYLE
        : Constants.PREF_HAFIZ_AYAH_SHORT_PRESS_STYLE;
    if (prefs.contains(key)) {
      return prefs.getString(key, HafizRevealStyle.REVEAL.getKey());
    }
    return prefs.getString(Constants.PREF_HAFIZ_SHORT_PRESS_STYLE, HafizRevealStyle.REVEAL.getKey());
  }

  public void setHafizShortPressStyle(String style) {
    setHafizShortPressStyleForMode(HafizModeType.fromKey(getHafizModeType()), style);
  }

  public void setHafizShortPressStyleForMode(HafizModeType mode, String style) {
    final String key = mode == HafizModeType.PAGE
        ? Constants.PREF_HAFIZ_PAGE_SHORT_PRESS_STYLE
        : Constants.PREF_HAFIZ_AYAH_SHORT_PRESS_STYLE;
    prefs.edit().putString(key, style).apply();
  }

  public String getHafizCoverStyle() {
    return prefs.getString(Constants.PREF_HAFIZ_COVER_STYLE, HafizCoverStyle.BLANK.getKey());
  }

  public void setHafizCoverStyle(String style) {
    prefs.edit().putString(Constants.PREF_HAFIZ_COVER_STYLE, style).apply();
  }

  public boolean isHafizKeepNavigationBarVisible() {
    if (prefs.contains(Constants.PREF_HAFIZ_KEEP_NAV_BAR)) {
      return prefs.getBoolean(Constants.PREF_HAFIZ_KEEP_NAV_BAR, false);
    }
    return isKeepNavigationBarVisible();
  }

  public void setHafizKeepNavigationBarVisible(boolean keepVisible) {
    prefs.edit().putBoolean(Constants.PREF_HAFIZ_KEEP_NAV_BAR, keepVisible).apply();
  }

  public boolean wantArabicInTranslationView() {
    return prefs.getBoolean(Constants.PREF_AYAH_BEFORE_TRANSLATION, true);
  }

  public boolean wantDyslexicFontInTranslationView() {
    return prefs.getBoolean(Constants.PREF_USE_DYSLEXIC_FONT, false);
  }

  public int getPreferredDownloadAmount() {
    String str = prefs.getString(Constants.PREF_DOWNLOAD_AMOUNT,
        "" + AudioUtils.LookAheadAmount.PAGE);
    int val = AudioUtils.LookAheadAmount.PAGE;
    try {
      val = Integer.parseInt(str);
    } catch (Exception e) {
      // no op
    }

    if (val > AudioUtils.LookAheadAmount.MAX ||
        val < AudioUtils.LookAheadAmount.MIN) {
      return AudioUtils.LookAheadAmount.PAGE;
    }
    return val;
  }

  public int getAyahTextSize() {
    return prefs.getInt(Constants.PREF_AYAH_TEXT_SIZE,
        Constants.DEFAULT_TEXT_SIZE);
  }

  public void setAyahTextSize(int size) {
    prefs.edit().putInt(Constants.PREF_AYAH_TEXT_SIZE, size).apply();
  }

  public int getTranslationTextSize() {
    return prefs.getInt(Constants.PREF_TRANSLATION_TEXT_SIZE,
        Constants.DEFAULT_TEXT_SIZE);
  }

  public int getLastPage() {
    return prefs.getInt(Constants.PREF_LAST_PAGE, Constants.NO_PAGE);
  }

  public int getBookmarksSortOrder() {
    return prefs.getInt(Constants.PREF_SORT_BOOKMARKS, 0);
  }

  public void setBookmarksSortOrder(int sortOrder) {
    prefs.edit().putInt(Constants.PREF_SORT_BOOKMARKS, sortOrder).apply();
  }

  public boolean getBookmarksGroupedByTags() {
    return prefs.getBoolean(Constants.PREF_GROUP_BOOKMARKS_BY_TAG, false);
  }

  public void setBookmarksGroupedByTags(boolean groupedByTags) {
    prefs.edit().putBoolean(Constants.PREF_GROUP_BOOKMARKS_BY_TAG, groupedByTags).apply();
  }

  public String getPageType() {
    return prefs.getString(Constants.PREF_PAGE_TYPE, null);
  }

  // only available for Naskh, should return false by default for non-Naskh pages
  public boolean isSidelines() {
    return prefs.getBoolean(Constants.PREF_SHOW_SIDELINES, false);
  }

  public void setSidelines(boolean sidelines) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_SIDELINES, sidelines).apply();
  }

  // only available for Naskh, should return false by default for non-Naskh pages
  public boolean isShowLineDividers() {
    return prefs.getBoolean(Constants.PREF_SHOW_LINE_DIVIDERS, false);
  }

  public void setShowLineDividers(boolean showLineDividers) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_LINE_DIVIDERS, showLineDividers).apply();
  }

  public void setPageType(String pageType) {
    prefs.edit().putString(Constants.PREF_PAGE_TYPE, pageType).apply();
    clearDefaultImagesDirectory();
  }

  public boolean getShowRecents() {
    return prefs.getBoolean(Constants.PREF_SHOW_RECENTS, true);
  }

  public void setShowRecents(boolean minimizeRecents) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_RECENTS, minimizeRecents).apply();
  }

  public boolean getShowDate() {
    return prefs.getBoolean(Constants.PREF_SHOW_DATE, false);
  }

  public void setShowDate(boolean isDateShown) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_DATE, isDateShown).apply();
  }

  public boolean isHighlightsCollapsed(boolean defaultValue) {
    return prefs.getBoolean(Constants.PREF_HIGHLIGHTS_COLLAPSED, defaultValue);
  }

  public void setHighlightsCollapsed(boolean isCollapsed) {
    prefs.edit().putBoolean(Constants.PREF_HIGHLIGHTS_COLLAPSED, isCollapsed).apply();
  }

  public Set<String> getCollapsedCollections() {
    return prefs.getStringSet(Constants.PREF_COLLAPSED_COLLECTIONS, Collections.emptySet());
  }

  public void setCollapsedCollections(Set<String> collapsedCollections) {
    prefs.edit()
        .putStringSet(Constants.PREF_COLLAPSED_COLLECTIONS, new HashSet<>(collapsedCollections))
        .apply();
  }

  public boolean isQuranSplitWithTranslation() {
    return prefs.getBoolean(Constants.PREF_SPLIT_PAGE_AND_TRANSLATION, false);
  }

  public boolean isShowSuraTranslatedName() {
    return prefs.getBoolean(Constants.PREF_SURA_TRANSLATED_NAME,
        appContext.getResources().getBoolean(R.bool.show_sura_names_translation));
  }

  public String currentTheme() {
    final String theme = prefs.getString(Constants.PREF_APP_THEME, null);
    if (theme == null) {
      final int version = getVersion();
      final String defaultTheme;
      if (version == 0) {
        defaultTheme = Constants.THEME_DEFAULT;
      } else {
        defaultTheme = Constants.THEME_DARK;
      }
      prefs.edit().putString(Constants.PREF_APP_THEME, defaultTheme).apply();
      return defaultTheme;
    }
    return theme;
  }

  @Override
  public String getPageAppearance() {
    String appearance = prefs.getString(Constants.PREF_PAGE_APPEARANCE, null);
    if (appearance == null) {
      return prefs.getBoolean(Constants.PREF_NIGHT_MODE, false) ?
          PageThemeConstants.PAGE_APPEARANCE_DARK : PageThemeConstants.PAGE_APPEARANCE_LIGHT;
    }
    return appearance;
  }

  @Override
  public void setPageAppearance(String appearance) {
    prefs.edit().putString(Constants.PREF_PAGE_APPEARANCE, appearance).apply();
  }

  @NonNull
  @Override
  public String getPageTheme() {
    return PageTheme.fromKey(prefs.getString(Constants.PREF_PAGE_THEME,
        PageThemeConstants.PAGE_THEME_LIGHT)).getStorageKey();
  }

  @Override
  public void setPageTheme(@NonNull String pageTheme) {
    prefs.edit().putString(Constants.PREF_PAGE_THEME, pageTheme).apply();
  }

  public int getPageThemeBackgroundColor() {
    if (isNightMode()) {
      int brightness = getNightModeBackgroundBrightness();
      return Color.rgb(brightness, brightness, brightness);
    }
    return getDayPageBackgroundColor();
  }

  public int getDayPageBackgroundColor() {
    return PageTheme.fromKey(getPageTheme()).backgroundColor(appContext);
  }

  public boolean isLightPage() {
    return !isNightMode() && PageThemeConstants.PAGE_THEME_LIGHT.equals(getPageTheme());
  }

  // probably should eventually move this to Application.onCreate..
  public void upgradePreferences(PreferencesUpgrade preferencesUpgrade) {
    int version = getVersion();
    if (version != BuildConfig.VERSION_CODE) {
      if (version == 0) {
        // try fetching from prefs instead of from per installation prefs
        version = prefs.getInt(Constants.PREF_VERSION, 0);
      }

      PageThemePreferences.migrate(prefs, version != 0);

      // allow specific flavors of the app to handle their own upgrade logic.
      // this is important because different flavors have different version codes, so
      // common code here would likely be wrong for other flavors (unless it depends on
      // relative offsets to the version code instead of the actual version code).
      if (preferencesUpgrade.upgrade(appContext, version, BuildConfig.VERSION_CODE)) {
        // make sure that the version code now says that we're up to date.
        setVersion(BuildConfig.VERSION_CODE);
      }

      // remove debug info that is no longer needed
      perInstallationPrefs.edit().remove("debugDidDownloadPages")
          .remove("debugPageDownloadedPath")
          .remove("debugPagesDownloadedTime")
          .remove("debugPagesDownloaded")
          .apply();
    }
  }

  public int getCurrentAudioRevision() {
    return perInstallationPrefs.getInt(Constants.PREF_CURRENT_AUDIO_REVISION, 1);
  }

  public void setCurrentAudioRevision(int version) {
    perInstallationPrefs.edit()
        .putInt(Constants.PREF_CURRENT_AUDIO_REVISION, version).apply();
  }

  public boolean haveMigratedLegacyBookmarksToMobileSync() {
    return perInstallationPrefs.getBoolean(
        Constants.PREF_MOBILE_SYNC_LEGACY_BOOKMARKS_MIGRATED, false);
  }

  public void setMigratedLegacyBookmarksToMobileSync() {
    perInstallationPrefs.edit()
        .putBoolean(Constants.PREF_MOBILE_SYNC_LEGACY_BOOKMARKS_MIGRATED, true)
        .apply();
  }

  public boolean didPresentSdcardPermissionsDialog() {
    return perInstallationPrefs.getBoolean(Constants.PREF_DID_PRESENT_PERMISSIONS_DIALOG, false);
  }

  public void setSdcardPermissionsDialogPresented() {
    perInstallationPrefs.edit()
        .putBoolean(Constants.PREF_DID_PRESENT_PERMISSIONS_DIALOG, true).apply();
  }

  /** Marks the education as seen and returns whether this is its first presentation. */
  public boolean markMovableBookmarkEducationSeen() {
    final boolean isFirstPresentation = !perInstallationPrefs.getBoolean(
        Constants.PREF_HAS_SEEN_MOVABLE_BOOKMARK_EDUCATION, false);
    if (isFirstPresentation) {
      perInstallationPrefs.edit()
          .putBoolean(Constants.PREF_HAS_SEEN_MOVABLE_BOOKMARK_EDUCATION, true).apply();
    }
    return isFirstPresentation;
  }

  public String getAppCustomLocation() {
    final String path = perInstallationPrefs.getString(Constants.PREF_APP_LOCATION, getDefaultLocation());
    if (path == null) {
      return getDefaultLocation();
    } else {
      return path;
    }
  }

  public boolean shouldShowAnnouncement(int announcementId) {
    return perInstallationPrefs.getInt(Constants.PREF_LAST_SEEN_ANNOUNCEMENT, 0) < announcementId;
  }

  public void markAnnouncementSeen(int announcementId) {
    if (shouldShowAnnouncement(announcementId)) {
      perInstallationPrefs.edit()
          .putInt(Constants.PREF_LAST_SEEN_ANNOUNCEMENT, announcementId).apply();
    }
  }

  public String getDefaultLocation() {
    return appContext.getFilesDir().getAbsolutePath();
  }

  public void setAppCustomLocation(String newLocation) {
    if (newLocation == null) {
      perInstallationPrefs.edit().remove(Constants.PREF_APP_LOCATION).apply();
    } else {
      perInstallationPrefs.edit().putString(Constants.PREF_APP_LOCATION, newLocation).apply();
    }
  }

  SharedPreferences perInstallationPreferences() {
    return perInstallationPrefs;
  }

  public void setActiveTranslations(Set<String> activeTranslations) {
    perInstallationPrefs.edit()
        .putStringSet(Constants.PREF_ACTIVE_TRANSLATIONS, activeTranslations).apply();
  }

  public Set<String> getActiveTranslations() {
    if (!perInstallationPrefs.contains(Constants.PREF_ACTIVE_TRANSLATIONS)) {
      String translation = perInstallationPrefs.getString(Constants.PREF_ACTIVE_TRANSLATION, null);
      Set<String> active = new HashSet<>();
      if (translation != null) {
        active.add(translation);
      }
      return active;
    } else {
      return new HashSet<>(perInstallationPrefs.getStringSet(
          Constants.PREF_ACTIVE_TRANSLATIONS, Collections.emptySet()));
    }
  }

  public boolean isFreshInstall() {
    return getVersion() == 0 && prefs.getInt(Constants.PREF_VERSION, 0) == 0;
  }

  public int getVersion() {
    return perInstallationPrefs.getInt(Constants.PREF_VERSION, 0);
  }

  public void setVersion(int version) {
    perInstallationPrefs.edit().putInt(Constants.PREF_VERSION, version).apply();
  }

  public boolean shouldFetchPages() {
    return perInstallationPrefs.getBoolean(Constants.PREF_SHOULD_FETCH_PAGES, false);
  }

  public void setShouldFetchPages(boolean shouldFetchPages) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_SHOULD_FETCH_PAGES, shouldFetchPages)
        .apply();
  }

  public void removeShouldFetchPages() {
    perInstallationPrefs.edit().remove(Constants.PREF_SHOULD_FETCH_PAGES).apply();
  }

  public boolean haveUpdatedTranslations() {
    return perInstallationPrefs.getBoolean(Constants.PREF_HAVE_UPDATED_TRANSLATIONS, false);
  }

  public void setHaveUpdatedTranslations(boolean haveUpdatedTranslations) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_HAVE_UPDATED_TRANSLATIONS,
        haveUpdatedTranslations).apply();
  }

  public long getLastUpdatedTranslationDate() {
    return perInstallationPrefs.getLong(Constants.PREF_LAST_UPDATED_TRANSLATIONS,
        System.currentTimeMillis());
  }

  public void setLastUpdatedTranslationDate(long date) {
    perInstallationPrefs.edit().putLong(Constants.PREF_LAST_UPDATED_TRANSLATIONS, date).apply();
  }

  public String getLastDownloadItemWithError() {
    return perInstallationPrefs.getString(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM, "");
  }

  public int getLastDownloadErrorCode() {
    return perInstallationPrefs.getInt(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR, 0);
  }

  public void setLastDownloadError(String lastDownloadItem, int lastDownloadError) {
    perInstallationPrefs.edit()
        .putInt(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR, lastDownloadError)
        .putString(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM, lastDownloadItem)
        .apply();
  }

  public void clearLastDownloadError() {
    perInstallationPrefs.edit()
        .remove(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR)
        .remove(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM)
        .apply();
  }

  private void clearDefaultImagesDirectory() {
    perInstallationPrefs.edit().remove(Constants.PREF_DEFAULT_IMAGES_DIR).apply();
  }

  public boolean haveDefaultImagesDirectory() {
    return perInstallationPrefs.contains(Constants.PREF_DEFAULT_IMAGES_DIR);
  }

  public void setDefaultImagesDirectory(String directory) {
    perInstallationPrefs.edit().putString(Constants.PREF_DEFAULT_IMAGES_DIR, directory).apply();
  }

  String getDefaultImagesDirectory() {
    return perInstallationPrefs.getString(Constants.PREF_DEFAULT_IMAGES_DIR, "");
  }

  public void setWasShowingTranslation(boolean wasShowingTranslation) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_WAS_SHOWING_TRANSLATION,
        wasShowingTranslation).apply();
  }

  public boolean getWasShowingTranslation() {
    return perInstallationPrefs.getBoolean(Constants.PREF_WAS_SHOWING_TRANSLATION, false);
  }

  public boolean didCheckPartialImages(String pageType) {
    final Set<String> checkedSets =
        perInstallationPrefs.getStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES,
            Collections.emptySet());
    return checkedSets.contains(pageType);
  }

  public void setCheckedPartialImages(String pageType) {
    final Set<String> checkedSets =
        perInstallationPrefs.getStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES,
            Collections.emptySet());
    final Set<String> setToSave = new HashSet<>(checkedSets);
    setToSave.add(pageType);
    perInstallationPrefs.edit()
        .putStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES, setToSave).apply();
  }
}
