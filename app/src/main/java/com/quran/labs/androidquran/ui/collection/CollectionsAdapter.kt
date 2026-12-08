package com.quran.labs.androidquran.ui.collection

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.ui.core.HighlightColors
import com.quran.mobile.collection.model.AyahCollection

class CollectionsAdapter(
  private val onClick: (AyahCollection) -> Unit,
  private val onLongClick: (AyahCollection) -> Unit,
  private val onReadClick: ((AyahCollection) -> Unit)? = null
) : ListAdapter<AyahCollection, CollectionsAdapter.ViewHolder>(Diff) {

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
    val view = LayoutInflater.from(parent.context)
      .inflate(R.layout.item_collection, parent, false)
    return ViewHolder(view)
  }

  override fun onBindViewHolder(holder: ViewHolder, position: Int) {
    val collection = getItem(position)
    val context = holder.itemView.context
    holder.name.text = collection.name
    val color = collection.color
    if (color != null) {
      val spec = HighlightColors[color]
      val bgColor = Color.argb(
        255,
        (spec.color.red * 255).toInt(),
        (spec.color.green * 255).toInt(),
        (spec.color.blue * 255).toInt()
      )
      holder.badge.background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(bgColor)
      }
      holder.badge.setColorFilter(Color.argb(190, 0, 0, 0))
    } else {
      holder.badge.setBackgroundResource(R.drawable.collection_badge_background)
      holder.badge.setColorFilter(ContextCompat.getColor(context, R.color.accent_navy_gold))
    }
    holder.count.text = context.resources.getQuantityString(
      R.plurals.collection_entry_count,
      collection.entryCount,
      collection.entryCount
    )
    if (collection.note.isNotBlank()) {
      holder.note.visibility = View.VISIBLE
      holder.note.text = collection.note
    } else {
      holder.note.visibility = View.GONE
      holder.note.text = null
    }
    if (collection.entryCount > 0 && onReadClick != null) {
      holder.readButton.visibility = View.VISIBLE
      holder.readButton.setOnClickListener { onReadClick.invoke(collection) }
    } else {
      holder.readButton.visibility = View.GONE
      holder.readButton.setOnClickListener(null)
    }
    holder.itemView.setOnClickListener { onClick(collection) }
    holder.itemView.setOnLongClickListener {
      onLongClick(collection)
      true
    }
  }

  class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
    val badge: ImageView = itemView.findViewById(R.id.collection_badge)
    val name: TextView = itemView.findViewById(R.id.collection_name)
    val count: TextView = itemView.findViewById(R.id.collection_count)
    val note: TextView = itemView.findViewById(R.id.collection_note)
    val readButton: View = itemView.findViewById(R.id.collection_read_button)
  }

  private object Diff : DiffUtil.ItemCallback<AyahCollection>() {
    override fun areItemsTheSame(oldItem: AyahCollection, newItem: AyahCollection): Boolean {
      return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: AyahCollection, newItem: AyahCollection): Boolean {
      return oldItem == newItem
    }
  }
}
