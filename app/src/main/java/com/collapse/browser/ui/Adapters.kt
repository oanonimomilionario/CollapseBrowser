package com.collapse.browser.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.collapse.browser.R
import com.collapse.browser.databinding.ItemRowBinding
import com.collapse.browser.databinding.ItemTileBinding

/** Linha genérica (histórico, favoritos, abas, downloads, apps). */
data class RowItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val avatar: String,
    val active: Boolean = false,
    val showAction: Boolean = false,
    val accent: Boolean = false
)

class RowAdapter(
    private val onClick: (RowItem) -> Unit,
    private val onLongClick: ((RowItem) -> Unit)? = null,
    private val onAction: ((RowItem) -> Unit)? = null
) : RecyclerView.Adapter<RowAdapter.Holder>() {

    class Holder(val binding: ItemRowBinding) : RecyclerView.ViewHolder(binding.root)

    private val items = mutableListOf<RowItem>()

    fun submit(list: List<RowItem>) {
        items.clear()
        items.addAll(list)
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val b = holder.binding
        val context = b.root.context
        b.rowTitle.text = item.title
        b.rowSubtitle.text = item.subtitle
        b.rowSubtitle.visibility = if (item.subtitle.isEmpty()) View.GONE else View.VISIBLE
        b.avatar.text = item.avatar
        b.avatar.setTextColor(
            ContextCompat.getColor(context, if (item.accent) R.color.cb_accent else R.color.cb_text)
        )
        b.activeIndicator.visibility = if (item.active) View.VISIBLE else View.INVISIBLE
        b.rowAction.visibility = if (item.showAction && onAction != null) View.VISIBLE else View.GONE
        b.root.setOnClickListener { onClick(item) }
        b.root.setOnLongClickListener {
            val handler = onLongClick ?: return@setOnLongClickListener false
            handler(item)
            true
        }
        b.rowAction.setOnClickListener { onAction?.invoke(item) }
    }
}

/** Bloco quadrado (atalhos e apps na tela inicial). */
data class TileItem(
    val key: String,
    val label: String,
    val letter: String,
    val isAdd: Boolean = false,
    val icon: Int = 0
)

class TileAdapter(
    private val fillCellWidth: Boolean,
    private val onClick: (TileItem) -> Unit,
    private val onLongClick: ((TileItem) -> Unit)? = null
) : RecyclerView.Adapter<TileAdapter.Holder>() {

    class Holder(val binding: ItemTileBinding) : RecyclerView.ViewHolder(binding.root)

    private val items = mutableListOf<TileItem>()

    fun submit(list: List<TileItem>) {
        items.clear()
        items.addAll(list)
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemTileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val params = binding.root.layoutParams
        if (fillCellWidth) {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            val margin = (6 * parent.resources.displayMetrics.density).toInt()
            binding.root.setPadding(margin, binding.root.paddingTop, margin, binding.root.paddingBottom)
        }
        binding.root.layoutParams = params
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val b = holder.binding
        val context = b.root.context
        b.tileLabel.text = item.label
        if (item.isAdd) {
            b.tileIcon.text = "+"
            b.tileIcon.setBackgroundResource(R.drawable.bg_tile_add)
            b.tileIcon.setTextColor(ContextCompat.getColor(context, R.color.cb_text_muted))
        } else if (item.icon != 0) {
            b.tileIcon.text = ""
            b.tileIcon.setBackgroundResource(item.icon)
        } else {
            b.tileIcon.text = item.letter
            b.tileIcon.setBackgroundResource(R.drawable.bg_tile)
            b.tileIcon.setTextColor(ContextCompat.getColor(context, R.color.cb_text))
        }
        b.root.setOnClickListener { onClick(item) }
        b.root.setOnLongClickListener {
            if (item.isAdd) return@setOnLongClickListener false
            val handler = onLongClick ?: return@setOnLongClickListener false
            handler(item)
            true
        }
    }
}
