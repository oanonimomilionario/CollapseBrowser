package com.collapse.browser.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.collapse.browser.R
import com.collapse.browser.browser.BrowserTab
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.databinding.ItemTabCardBinding

/** Cartões quadrados das abas abertas, com prévia da página. */
class TabCardAdapter(
    private val tabs: List<BrowserTab>,
    private val listener: Listener
) : RecyclerView.Adapter<TabCardAdapter.Holder>() {

    interface Listener {
        fun currentTab(): BrowserTab?
        fun titleFor(tab: BrowserTab): String
        fun onTabClick(tab: BrowserTab)
        fun onTabClose(tab: BrowserTab)
        fun onTabPin(tab: BrowserTab)
    }

    class Holder(val binding: ItemTabCardBinding) : RecyclerView.ViewHolder(binding.root)

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = tabs[position].id

    override fun getItemCount(): Int = tabs.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemTabCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val tab = tabs[position]
        val b = holder.binding
        val context = b.root.context
        val density = context.resources.displayMetrics.density
        val active = tab === listener.currentTab()

        b.tabTitle.text = listener.titleFor(tab)
        b.tabAvatar.text = UrlResolver.avatarLetter(tab.title, tab.url.ifEmpty { "C" })
        b.tabPrivate.visibility = if (tab.isPrivate) View.VISIBLE else View.GONE

        val thumb = tab.thumbnail
        if (thumb != null && !tab.showingHome) {
            b.tabThumb.scaleType = ImageView.ScaleType.CENTER_CROP
            b.tabThumb.setImageBitmap(thumb)
            b.tabThumb.setPadding(0, 0, 0, 0)
        } else {
            // Sem prévia ainda (tela inicial ou aba restaurada): mostra o planetinha
            val pad = (28 * density).toInt()
            b.tabThumb.scaleType = ImageView.ScaleType.FIT_CENTER
            b.tabThumb.setImageResource(R.drawable.ic_launcher_foreground)
            b.tabThumb.setPadding(pad, pad, pad, pad)
        }

        b.tabCard.strokeWidth = ((if (active) 3 else 1) * density).toInt()
        b.tabCard.strokeColor = ContextCompat.getColor(
            context, if (active) R.color.cb_highlight else R.color.cb_stroke
        )

        b.tabPin.setBackgroundResource(if (tab.pinned) R.drawable.bg_chip_button_highlight else R.drawable.bg_chip_button)
        ImageViewCompat.setImageTintList(
            b.tabPin,
            ColorStateList.valueOf(
                ContextCompat.getColor(context, if (tab.pinned) R.color.cb_on_highlight else R.color.fixed_white)
            )
        )
        b.tabPin.contentDescription = context.getString(if (tab.pinned) R.string.tab_unpin else R.string.tab_pin)
        b.tabClose.visibility = if (tab.pinned) View.GONE else View.VISIBLE

        b.root.setOnClickListener { listener.onTabClick(tab) }
        b.tabClose.setOnClickListener { listener.onTabClose(tab) }
        b.tabPin.setOnClickListener { listener.onTabPin(tab) }
    }
}
