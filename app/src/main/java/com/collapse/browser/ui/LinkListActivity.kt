package com.collapse.browser.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import com.collapse.browser.R
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.data.BrowserData
import com.collapse.browser.data.SettingsStore
import com.collapse.browser.data.SiteEntry
import com.collapse.browser.data.SiteListStore
import com.collapse.browser.databinding.ActivityListBinding
import com.collapse.browser.util.toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date

/** Lista de Histórico ou de Favoritos. */
class LinkListActivity : BaseActivity() {

    private lateinit var binding: ActivityListBinding
    private lateinit var store: SiteListStore
    private var mode = MODE_HISTORY
    private val adapter = RowAdapter(
        onClick = { openInBrowser(it.key) },
        onLongClick = { showOptions(it) },
        onAction = { remove(it.key) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)

        mode = intent.getIntExtra(EXTRA_MODE, MODE_HISTORY)
        val data = BrowserData(this)
        store = if (mode == MODE_BOOKMARKS) data.bookmarks else data.history

        setupHeader(
            binding.header,
            getString(if (mode == MODE_BOOKMARKS) R.string.menu_bookmarks else R.string.menu_history)
        )
        if (mode == MODE_HISTORY) {
            binding.header.headerAction.visibility = View.VISIBLE
            binding.header.headerAction.setText(R.string.history_clear)
            binding.header.headerAction.setOnClickListener {
                Dialogs.confirm(this, getString(R.string.history_clear_confirm)) {
                    store.clear()
                    SettingsStore(this).pendingWebHistoryClear = true
                    toast(R.string.history_cleared)
                    refresh()
                }
            }
        }
        binding.emptyText.setText(
            if (mode == MODE_BOOKMARKS) R.string.bookmarks_empty else R.string.history_empty
        )
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        refresh()
    }

    private fun refresh() {
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val entries = store.all()
        adapter.submit(entries.map {
            val host = UrlResolver.hostOf(it.url)
            RowItem(
                key = it.url,
                title = it.title.ifBlank { host },
                subtitle = if (mode == MODE_HISTORY && it.time > 0) "$host · ${dateFormat.format(Date(it.time))}" else it.url,
                avatar = UrlResolver.avatarLetter(it.title, it.url),
                showAction = true
            )
        })
        binding.emptyText.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun remove(url: String) {
        store.remove(url)
        refresh()
    }

    private fun showOptions(item: RowItem) {
        val options = mutableListOf(getString(R.string.open), getString(R.string.menu_new_tab))
        if (mode == MODE_BOOKMARKS) options += getString(R.string.edit)
        options += getString(R.string.remove)
        MaterialAlertDialogBuilder(this)
            .setTitle(item.title)
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    getString(R.string.open) -> openInBrowser(item.key)
                    getString(R.string.menu_new_tab) -> openInBrowser(item.key, newTab = true)
                    getString(R.string.edit) -> Dialogs.nameAndUrl(
                        this, R.string.edit, initialName = item.title, initialUrl = item.key
                    ) { name, url ->
                        store.replace(item.key, SiteEntry(name, url))
                        refresh()
                    }
                    getString(R.string.remove) -> remove(item.key)
                }
            }
            .show()
    }

    companion object {
        const val MODE_HISTORY = 0
        const val MODE_BOOKMARKS = 1
        private const val EXTRA_MODE = "mode"

        fun intent(context: Context, mode: Int): Intent =
            Intent(context, LinkListActivity::class.java).putExtra(EXTRA_MODE, mode)
    }
}
