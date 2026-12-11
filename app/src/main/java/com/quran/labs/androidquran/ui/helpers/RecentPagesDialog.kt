package com.quran.labs.androidquran.ui.helpers

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.format.DateUtils
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.quran.data.core.QuranInfo
import com.quran.data.dao.RecentPagesDao
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.QuranTheme
import com.quran.labs.androidquran.data.QuranDisplayData
import com.quran.labs.androidquran.util.QuranUtils
import kotlinx.coroutines.launch

/**
 * Modern Material 3 bottom sheet for browsing recent reading history.
 */
object RecentPagesDialog {

  private data class RecentPageItem(
    val page: Int,
    val localizedPage: String,
    val suraName: String,
    val pageAndJuz: String,
    val relativeTime: String
  )

  fun show(
    activity: FragmentActivity,
    recentPagesDao: RecentPagesDao,
    quranInfo: QuranInfo,
    quranDisplayData: QuranDisplayData,
    onPageSelected: (Int) -> Unit
  ) {
    activity.lifecycleScope.launch {
      val recents = recentPagesDao.recentPages()
      if (activity.isFinishing || activity.isDestroyed) return@launch

      val now = System.currentTimeMillis()
      val items = recents.map { recent ->
        val suraName = quranDisplayData.getSuraNameFromPage(activity, recent.page, true)
        val juz = quranInfo.getJuzFromPage(recent.page)
        val pageDesc = activity.getString(R.string.page_description, recent.page, juz)
        val tsMillis = recent.timestamp.toEpochMilliseconds()
        val timeText = if (tsMillis > 0L) {
          DateUtils.getRelativeTimeSpanString(
            tsMillis,
            now,
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
          ).toString()
        } else {
          ""
        }
        RecentPageItem(
          page = recent.page,
          localizedPage = QuranUtils.getLocalizedNumber(recent.page),
          suraName = suraName,
          pageAndJuz = pageDesc,
          relativeTime = timeText
        )
      }

      val dialog = BottomSheetDialog(activity)
      val composeView = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
          QuranTheme(useDarkTheme = isSystemInDarkTheme()) {
            RecentPagesSheetContent(
              items = items,
              onSelectPage = { page ->
                dialog.dismiss()
                onPageSelected(page)
              },
              onClose = { dialog.dismiss() }
            )
          }
        }
      }

      dialog.setContentView(composeView)
      dialog.setOnShowListener {
        val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        sheet?.setBackgroundColor(Color.TRANSPARENT)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.behavior.apply {
          state = BottomSheetBehavior.STATE_EXPANDED
          skipCollapsed = true
        }
      }
      dialog.show()
    }
  }

  @Composable
  private fun RecentPagesSheetContent(
    items: List<RecentPageItem>,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp)
          .padding(top = 10.dp, bottom = 18.dp)
      ) {
        Box(
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .width(36.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outlineVariant)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.recent_pages_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            if (items.isNotEmpty()) {
              Text(
                text = items.first().suraName + " · " + items.first().pageAndJuz,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
          IconButton(onClick = onClose) {
            Icon(
              imageVector = QuranIcons.Close,
              contentDescription = stringResource(R.string.hafiz_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (items.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 36.dp)
          ) {
            Text(
              text = stringResource(R.string.recent_pages_empty),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 420.dp)
          ) {
            itemsIndexed(items, key = { idx, item -> "${item.page}_$idx" }) { index, item ->
              val isLatest = index == 0
              val subtitle = if (item.relativeTime.isNotEmpty()) {
                "${item.pageAndJuz} · ${item.relativeTime}"
              } else {
                item.pageAndJuz
              }

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isLatest) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                } else {
                  MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                  width = 1.dp,
                  color = if (isLatest) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                  } else {
                    MaterialTheme.colorScheme.outlineVariant
                  }
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onSelectPage(item.page) }
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 11.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(40.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                        if (isLatest) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        }
                      )
                  ) {
                    Text(
                      text = item.localizedPage,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      color = if (isLatest) {
                        MaterialTheme.colorScheme.onPrimary
                      } else {
                        MaterialTheme.colorScheme.primary
                      }
                    )
                  }

                  Spacer(modifier = Modifier.width(12.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = item.suraName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      if (isLatest) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                          Text(
                            text = stringResource(R.string.recent_pages_latest),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }

                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(
                    imageVector = QuranIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
