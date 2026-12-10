package com.quran.labs.androidquran.khatam

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@Config(application = Application::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class KhatamPlanRepositoryTest {
  private lateinit var context: Context
  private lateinit var repo: KhatamPlanRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("muroja_khatam_plan", Context.MODE_PRIVATE).edit().clear().commit()
    repo = KhatamPlanRepository(context)
  }

  @Test
  fun `tracks unique pages read today and updates streak across consecutive days`() {
    val day1 = TimeUnit.DAYS.toMillis(20_000)
    val day2 = day1 + TimeUnit.DAYS.toMillis(1)
    val day4 = day1 + TimeUnit.DAYS.toMillis(3)

    repo.savePlan(
      goalType = KhatamGoalType.PAGES_PER_DAY,
      targetDays = 30,
      fixedDailyPages = 2,
      startPage = 1,
      totalPages = 604,
      resetProgress = true,
      nowMillis = day1
    )

    // Reading page 1 twice on day 1 counts only once
    repo.recordPageRead(1, 604, day1)
    repo.recordPageRead(1, 604, day1)
    assertThat(repo.currentState(day1).todayPagesRead).isEqualTo(1)
    assertThat(repo.currentState(day1).streakDays).isEqualTo(0)

    // Reading page 2 completes day 1's daily goal -> streak = 1
    repo.recordPageRead(2, 604, day1)
    assertThat(repo.currentState(day1).todayPagesRead).isEqualTo(2)
    assertThat(repo.currentState(day1).isDailyGoalMet(day1)).isTrue()
    assertThat(repo.currentState(day1).streakDays).isEqualTo(1)

    // Day 2 resets todayPagesRead to 0 while keeping streak = 1 until met again
    assertThat(repo.currentState(day2).todayPagesRead).isEqualTo(0)
    assertThat(repo.currentState(day2).streakDays).isEqualTo(1)

    repo.logManualPages(2, day2)
    assertThat(repo.currentState(day2).streakDays).isEqualTo(2)
    assertThat(repo.currentState(day2).pagesCompletedInCycle).isEqualTo(4)

    // Missing day 3 resets streak on day 4
    assertThat(repo.currentState(day4).streakDays).isEqualTo(0)
  }

  @Test
  fun `turning pages forward immediately updates progress and current page`() {
    val now = TimeUnit.DAYS.toMillis(20_200)
    repo.savePlan(
      goalType = KhatamGoalType.FINISH_IN_DAYS,
      targetDays = 30,
      fixedDailyPages = 20,
      startPage = 1,
      totalPages = 604,
      resetProgress = true,
      nowMillis = now
    )

    repo.onPageEntered(page = 1, previousPage = null, totalPages = 604, nowMillis = now)
    repo.onPageEntered(page = 2, previousPage = 1, totalPages = 604, nowMillis = now)
    repo.onPageEntered(page = 3, previousPage = 2, totalPages = 604, nowMillis = now)

    val state = repo.currentState(now)
    assertThat(state.todayPagesRead).isEqualTo(2)
    assertThat(state.pagesCompletedInCycle).isEqualTo(2)
    assertThat(state.nextPageToRead).isEqualTo(3)
  }

  @Test
  fun `completing cycle and starting next Khatam increments completed count`() {
    val now = TimeUnit.DAYS.toMillis(20_100)
    repo.savePlan(
      goalType = KhatamGoalType.FINISH_IN_DAYS,
      targetDays = 30,
      fixedDailyPages = 20,
      startPage = 603,
      totalPages = 604,
      resetProgress = true,
      nowMillis = now
    )

    assertThat(repo.currentState(now).pagesCompletedInCycle).isEqualTo(602)
    repo.logManualPages(2, now)
    assertThat(repo.currentState(now).isCycleComplete).isTrue()

    repo.startNextKhatamCycle(604, now)
    val next = repo.currentState(now)
    assertThat(next.completedKhatams).isEqualTo(1)
    assertThat(next.pagesCompletedInCycle).isEqualTo(0)
    assertThat(next.currentPage).isEqualTo(1)
  }
}
