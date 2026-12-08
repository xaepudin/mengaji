package com.quran.mobile.feature.ayahbookmark.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quran.mobile.feature.ayahbookmark.R
import com.quran.mobile.feature.ayahbookmark.state.AyahBookmarkEvent
import com.quran.mobile.feature.ayahbookmark.state.AyahBookmarkState
import com.quran.mobile.feature.ayahbookmark.state.AyahCollectionChoice

@Composable
internal fun AyahBookmarkSheet(
  state: AyahBookmarkState,
  collections: List<AyahCollectionChoice>,
  onCollectionSelected: (AyahCollectionChoice) -> Unit,
  onCreateCollection: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val eventSink = state.eventSink

  val context = LocalContext.current
  val suraAyahName = remember(context, state.ayah) {
    state.suraAyahNameResolver(context, state.ayah)
  }
  var creatingCollection by remember { mutableStateOf(false) }
  var newCollectionName by remember { mutableStateOf("") }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .imePadding()
      .padding(bottom = 16.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 20.dp, end = 16.dp, bottom = 12.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.ayahbookmark_collections_header),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = suraAyahName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Text(
        text = stringResource(R.string.ayahbookmark_done),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
          .clip(RoundedCornerShape(percent = 100))
          .clickable { eventSink(AyahBookmarkEvent.Done) }
          .padding(horizontal = 10.dp, vertical = 6.dp)
      )
    }

    HorizontalDivider(
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
      modifier = Modifier.padding(horizontal = 20.dp)
    )

    LazyColumn(
      modifier = Modifier
        .weight(1f, fill = false)
        .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
      items(collections, key = { it.id }) { collection ->
        CollectionChoiceRow(
          collection = collection,
          onClick = { onCollectionSelected(collection) }
        )
      }

      item {
        if (creatingCollection) {
          NewCollectionInputRow(
            name = newCollectionName,
            isSubmitting = false,
            nameError = null,
            onNameChange = { newCollectionName = it },
            onCancel = {
              creatingCollection = false
              newCollectionName = ""
            },
            onCreate = { submitted ->
              val name = submitted.trim()
              if (name.isNotEmpty()) {
                onCreateCollection(name)
              }
            }
          )
        } else {
          NewCollectionTriggerRow(onClick = { creatingCollection = true })
        }
      }
    }
  }
}
