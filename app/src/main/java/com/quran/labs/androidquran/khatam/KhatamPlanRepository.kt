package com.quran.labs.androidquran.khatam

import android.content.Context
import android.content.SharedPreferences
import com.quran.data.di.AppScope
import com.quran.mobile.di.qualifier.ApplicationContext
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Persists and updates the user's Khatam / Daily Reading Plan using lightweight SharedPreferences
 * and exposes live updates via [stateFlow].
 */
@SingleIn(AppScope::class)
class KhatamPlanRepository @Inject constructor(
  @ApplicationContext context: Context
) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val mutableState = MutableStateFlow(loadNormalizedState(System.currentTimeMillis()))
  val stateFlow: StateFlow<KhatamPlanState> = mutableState.asStateFlow()

  fun currentState(nowMillis: Long = System.currentTimeMillis()): KhatamPlanState {
    val normalized = rollOverIfNewDay(mutableState.value, nowMillis)
    if (normalized != mutableState.value) {
      persistAndEmit(normalized)
    }
    return normalized
  }

  /**
   * Starts a new plan or updates the active plan's goal settings.
   * When [resetProgress] is true (e.g., starting fresh from [startPage]), cycle progress is
   * initialized to `startPage - 1` pages already read.
   */
  fun savePlan(
    goalType: KhatamGoalType,
    targetDays: Int,
    fixedDailyPages: Int,
    startPage: Int,
    totalPages: Int,
    resetProgress: Boolean,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val safeStart = startPage.coerceIn(1, safeTotal)
    val safeDays = targetDays.coerceIn(1, 365)
    val safeDaily = fixedDailyPages.coerceIn(1, safeTotal)
    val todayKey = dateKey(nowMillis)
    val base = rollOverIfNewDay(mutableState.value, nowMillis)

    val next = if (!base.isActive || resetProgress) {
      base.copy(
        isActive = true,
        goalType = goalType,
        targetDays = safeDays,
        fixedDailyPages = safeDaily,
        totalPages = safeTotal,
        currentPage = safeStart,
        pagesCompletedInCycle = (safeStart - 1).coerceIn(0, safeTotal),
        todayDateKey = todayKey,
        todayPagesRead = if (resetProgress) 0 else base.todayPagesRead,
        todayLoggedPages = if (resetProgress) emptySet() else base.todayLoggedPages,
        startedAtMillis = nowMillis
      )
    } else {
      base.copy(
        isActive = true,
        goalType = goalType,
        targetDays = safeDays,
        fixedDailyPages = safeDaily,
        totalPages = safeTotal,
        currentPage = safeStart,
        pagesCompletedInCycle = base.pagesCompletedInCycle.coerceIn(0, safeTotal)
      )
    }
    persistAndEmit(next)
  }

  /**
   * Called as soon as the user navigates to [page] in the reader. If they moved forward from a
   * previous page in the same session, marks [previousPage] as read immediately so progress never
   * lags behind turning a page, and moves [KhatamPlanState.currentPage] to [page].
   */
  fun onPageEntered(
    page: Int,
    previousPage: Int?,
    totalPages: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    var state = rollOverIfNewDay(mutableState.value, nowMillis)
    if (!state.isActive) return
    val safeTotal = totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safeTotal)

    // If user turned forward sequentially (e.g. Page 1 -> Page 2), count the page they just finished
    if (previousPage != null &&
      previousPage in 1..safeTotal &&
      (safePage == previousPage + 1 || safePage == previousPage + 2) &&
      previousPage !in state.todayLoggedPages
    ) {
      state = applyGoalCheck(
        state.copy(
          totalPages = safeTotal,
          pagesCompletedInCycle = (state.pagesCompletedInCycle + 1).coerceAtMost(safeTotal),
          todayPagesRead = state.todayPagesRead + 1,
          todayLoggedPages = state.todayLoggedPages + previousPage
        ),
        nowMillis
      )
    }

    val updated = state.copy(
      totalPages = safeTotal,
      currentPage = safePage
    )
    if (updated != mutableState.value) {
      persistAndEmit(updated)
    }
  }

  /**
   * Automatically records a page read after dwelling on [page] while reading. Deduplicates pages
   * already counted today so flipping back and forth doesn't double-count.
   */
  fun recordPageRead(
    page: Int,
    totalPages: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    val base = rollOverIfNewDay(mutableState.value, nowMillis)
    if (!base.isActive) return
    val safeTotal = totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safeTotal)

    if (safePage in base.todayLoggedPages) {
      if (safePage != base.currentPage) {
        persistAndEmit(base.copy(currentPage = safePage, totalPages = safeTotal))
      }
      return
    }

    val nextTodayCount = base.todayPagesRead + 1
    val nextCompleted = (base.pagesCompletedInCycle + 1).coerceAtMost(safeTotal)
    val updated = applyGoalCheck(
      base.copy(
        totalPages = safeTotal,
        currentPage = safePage,
        pagesCompletedInCycle = nextCompleted,
        todayPagesRead = nextTodayCount,
        todayLoggedPages = base.todayLoggedPages + safePage
      ),
      nowMillis
    )
    persistAndEmit(updated)
  }

  /**
   * Manually logs [deltaPages] (e.g., when reading from a physical mushaf).
   */
  fun logManualPages(
    deltaPages: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    if (deltaPages <= 0) return
    val base = rollOverIfNewDay(mutableState.value, nowMillis)
    if (!base.isActive) return
    val safeTotal = base.totalPages.coerceAtLeast(1)
    val nextCompleted = (base.pagesCompletedInCycle + deltaPages).coerceAtMost(safeTotal)
    val nextPage = (base.currentPage + deltaPages).coerceIn(1, safeTotal)
    val updated = applyGoalCheck(
      base.copy(
        currentPage = nextPage,
        pagesCompletedInCycle = nextCompleted,
        todayPagesRead = base.todayPagesRead + deltaPages
      ),
      nowMillis
    )
    persistAndEmit(updated)
  }

  /**
   * Directly updates the user's current position in the Khatam cycle (e.g., "I'm now on page 120").
   */
  fun setCurrentPageProgress(
    page: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    val base = rollOverIfNewDay(mutableState.value, nowMillis)
    if (!base.isActive) return
    val safeTotal = base.totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safeTotal)
    val nextCompleted = (safePage - 1).coerceIn(0, safeTotal)
    persistAndEmit(
      base.copy(
        currentPage = safePage,
        pagesCompletedInCycle = nextCompleted
      )
    )
  }

  /**
   * Marks the current Khatam cycle complete, increments [KhatamPlanState.completedKhatams], and
   * begins a fresh cycle from Page 1 with the same reading pace.
   */
  fun startNextKhatamCycle(
    totalPages: Int,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    val base = rollOverIfNewDay(mutableState.value, nowMillis)
    val safeTotal = totalPages.coerceAtLeast(1)
    persistAndEmit(
      base.copy(
        isActive = true,
        totalPages = safeTotal,
        currentPage = 1,
        pagesCompletedInCycle = 0,
        startedAtMillis = nowMillis,
        completedKhatams = base.completedKhatams + 1
      )
    )
  }

  fun clearPlan() {
    val base = mutableState.value
    persistAndEmit(
      KhatamPlanState(
        isActive = false,
        completedKhatams = base.completedKhatams
      )
    )
  }

  private fun applyGoalCheck(state: KhatamPlanState, nowMillis: Long): KhatamPlanState {
    val todayKey = dateKey(nowMillis)
    if (state.todayPagesRead >= state.dailyTargetPages(nowMillis) &&
      state.lastGoalMetDateKey != todayKey
    ) {
      val yesterdayKey = yesterdayDateKey(nowMillis)
      val nextStreak = if (state.lastGoalMetDateKey == yesterdayKey) {
        state.streakDays + 1
      } else {
        1
      }
      return state.copy(
        streakDays = nextStreak,
        lastGoalMetDateKey = todayKey
      )
    }
    return state
  }

  private fun rollOverIfNewDay(state: KhatamPlanState, nowMillis: Long): KhatamPlanState {
    val todayKey = dateKey(nowMillis)
    if (state.todayDateKey == todayKey) return state
    val yesterdayKey = yesterdayDateKey(nowMillis)
    val nextStreak = if (state.lastGoalMetDateKey == yesterdayKey || state.lastGoalMetDateKey == todayKey) {
      state.streakDays
    } else {
      0
    }
    return state.copy(
      todayDateKey = todayKey,
      todayPagesRead = 0,
      todayLoggedPages = emptySet(),
      streakDays = nextStreak
    )
  }

  private fun loadNormalizedState(nowMillis: Long): KhatamPlanState {
    val rawLogged = prefs.getString(KEY_TODAY_LOGGED_PAGES, "").orEmpty()
    val loggedPages = if (rawLogged.isBlank()) {
      emptySet()
    } else {
      rawLogged.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    }
    val raw = KhatamPlanState(
      isActive = prefs.getBoolean(KEY_ACTIVE, false),
      goalType = KhatamGoalType.fromKey(prefs.getString(KEY_GOAL_TYPE, null)),
      targetDays = prefs.getInt(KEY_TARGET_DAYS, 30),
      fixedDailyPages = prefs.getInt(KEY_FIXED_DAILY_PAGES, 20),
      totalPages = prefs.getInt(KEY_TOTAL_PAGES, 604),
      currentPage = prefs.getInt(KEY_CURRENT_PAGE, 1),
      pagesCompletedInCycle = prefs.getInt(KEY_PAGES_COMPLETED, 0),
      todayDateKey = prefs.getString(KEY_TODAY_DATE, "").orEmpty(),
      todayPagesRead = prefs.getInt(KEY_TODAY_PAGES_READ, 0),
      todayLoggedPages = loggedPages,
      streakDays = prefs.getInt(KEY_STREAK_DAYS, 0),
      lastGoalMetDateKey = prefs.getString(KEY_LAST_GOAL_MET_DATE, "").orEmpty(),
      startedAtMillis = prefs.getLong(KEY_STARTED_AT, 0L),
      completedKhatams = prefs.getInt(KEY_COMPLETED_KHATAMS, 0)
    )
    return rollOverIfNewDay(raw, nowMillis)
  }

  private fun persistAndEmit(state: KhatamPlanState) {
    prefs.edit()
      .putBoolean(KEY_ACTIVE, state.isActive)
      .putString(KEY_GOAL_TYPE, state.goalType.key)
      .putInt(KEY_TARGET_DAYS, state.targetDays)
      .putInt(KEY_FIXED_DAILY_PAGES, state.fixedDailyPages)
      .putInt(KEY_TOTAL_PAGES, state.totalPages)
      .putInt(KEY_CURRENT_PAGE, state.currentPage)
      .putInt(KEY_PAGES_COMPLETED, state.pagesCompletedInCycle)
      .putString(KEY_TODAY_DATE, state.todayDateKey)
      .putInt(KEY_TODAY_PAGES_READ, state.todayPagesRead)
      .putString(KEY_TODAY_LOGGED_PAGES, state.todayLoggedPages.joinToString(","))
      .putInt(KEY_STREAK_DAYS, state.streakDays)
      .putString(KEY_LAST_GOAL_MET_DATE, state.lastGoalMetDateKey)
      .putLong(KEY_STARTED_AT, state.startedAtMillis)
      .putInt(KEY_COMPLETED_KHATAMS, state.completedKhatams)
      .apply()
    mutableState.value = state
  }

  private fun dateKey(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(millis))
  }

  private fun yesterdayDateKey(millis: Long): String {
    val cal = Calendar.getInstance().apply {
      timeInMillis = millis
      add(Calendar.DAY_OF_YEAR, -1)
    }
    return dateKey(cal.timeInMillis)
  }

  companion object {
    private const val PREFS_NAME = "muroja_khatam_plan"
    private const val KEY_ACTIVE = "active"
    private const val KEY_GOAL_TYPE = "goal_type"
    private const val KEY_TARGET_DAYS = "target_days"
    private const val KEY_FIXED_DAILY_PAGES = "fixed_daily_pages"
    private const val KEY_TOTAL_PAGES = "total_pages"
    private const val KEY_CURRENT_PAGE = "current_page"
    private const val KEY_PAGES_COMPLETED = "pages_completed"
    private const val KEY_TODAY_DATE = "today_date"
    private const val KEY_TODAY_PAGES_READ = "today_pages_read"
    private const val KEY_TODAY_LOGGED_PAGES = "today_logged_pages"
    private const val KEY_STREAK_DAYS = "streak_days"
    private const val KEY_LAST_GOAL_MET_DATE = "last_goal_met_date"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_COMPLETED_KHATAMS = "completed_khatams"
  }
}
