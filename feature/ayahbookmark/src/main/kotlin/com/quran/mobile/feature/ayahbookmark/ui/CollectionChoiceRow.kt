package com.quran.mobile.feature.ayahbookmark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quran.data.model.highlight.HighlightColor
import com.quran.labs.androidquran.common.ui.core.QuranIcons
import com.quran.labs.androidquran.common.ui.core.icons.BookmarkIcon
import com.quran.labs.androidquran.common.ui.core.icons.BookmarkOutlineIcon
import com.quran.mobile.feature.ayahbookmark.R
import com.quran.mobile.feature.ayahbookmark.state.AyahCollectionChoice

@Composable
internal fun CollectionChoiceRow(
  collection: AyahCollectionChoice,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val isDark = isSystemInDarkTheme()
  val iconTint = collection.color?.let { collectionIconColor(it, isDark) }
    ?: MaterialTheme.colorScheme.primary
  val iconVector = when {
    collection.isIncluded -> QuranIcons.CheckCircle
    collection.color != null -> BookmarkIcon
    else -> BookmarkOutlineIcon
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable { onClick() }
      .padding(horizontal = 4.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = iconVector,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(20.dp)
    )
    Text(
      text = collection.name,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = if (collection.isIncluded) FontWeight.Medium else FontWeight.Normal,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 12.dp)
    )
    if (collection.isIncluded) {
      Text(
        text = stringResource(R.string.ayahbookmark_collection_added_badge),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
          .padding(end = 8.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.primaryContainer)
          .padding(horizontal = 8.dp, vertical = 2.dp)
      )
    }
    Text(
      text = collection.entryCount.toString(),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

private fun collectionIconColor(color: HighlightColor, isDark: Boolean): Color {
  return when (color) {
    HighlightColor.YELLOW -> if (isDark) Color(0xFFFDEC63) else Color(0xFFC79200)
    HighlightColor.GREEN -> if (isDark) Color(0xFFC1EC71) else Color(0xFF3E8E41)
    HighlightColor.BLUE -> if (isDark) Color(0xFFADD7FE) else Color(0xFF1976D2)
    HighlightColor.PINK -> if (isDark) Color(0xFFFEB0CA) else Color(0xFFC2185B)
    HighlightColor.PURPLE -> if (isDark) Color(0xFFD8B1FE) else Color(0xFF7B1FA2)
  }
}
