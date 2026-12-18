package com.collapse.browser.ui

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.Cursor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import com.collapse.browser.R
import com.collapse.browser.browser.DownloadHelper
import com.collapse.browser.data.DownloadsStore
import com.collapse.browser.databinding.ActivityListBinding
import com.collapse.browser.util.toast

/** Lista os downloads feitos pelo navegador, com status ao vivo, via DownloadManager. */
class DownloadsActivity : BaseActivity() {

    private lateinit var binding: ActivityListBinding
    private lateinit var store: DownloadsStore
    private lateinit var manager: DownloadManager
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    private val adapter = RowAdapter(
        onClick = { open(it.key.toLong()) },
        onAction = { confirmRemove(it.key.toLong()) }
    )

    private data class Info(
        val id: Long,
        val title: String,
        val status: Int,
        val total: Long,
        val done: Long,
        val mime: String?
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)

        store = DownloadsStore(this)
        manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager

        setupHeader(binding.header, getString(R.string.menu_downloads))
        binding.header.headerAction.visibility = View.VISIBLE
        binding.header.headerAction.setText(R.string.downloads_system)
        binding.header.headerAction.setOnClickListener {
            try {
                startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (e: ActivityNotFoundException) {
                toast(R.string.download_no_app)
            }
        }
        binding.emptyText.setText(R.string.downloads_empty)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun query(): List<Info> {
        val ids = store.ids()
        if (ids.isEmpty()) return emptyList()
        val result = mutableListOf<Info>()
        val cursor: Cursor = manager.query(DownloadManager.Query().setFilterById(*ids.toLongArray())) ?: return emptyList()
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val titleCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
            val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val totalCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val doneCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val mimeCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)
            while (c.moveToNext()) {
                result += Info(
                    id = c.getLong(idCol),
                    title = c.getString(titleCol) ?: "",
                    status = c.getInt(statusCol),
                    total = c.getLong(totalCol),
                    done = c.getLong(doneCol),
                    mime = c.getString(mimeCol)
                )
            }
        }
        // Remove da lista os downloads que o sistema já não conhece (apagados por fora).
        val known = result.map { it.id }.toSet()
        ids.filterNot { it in known }.forEach { store.remove(it) }
        return result.sortedBy { ids.indexOf(it.id) }
    }

    private fun refresh() {
        val items = query()
        adapter.submit(items.map { info ->
            RowItem(
                key = info.id.toString(),
                title = info.title,
                subtitle = statusText(info),
                avatar = info.title.substringAfterLast('.', "").take(3).uppercase().ifEmpty { "↓" },
                showAction = true,
                accent = info.status == DownloadManager.STATUS_FAILED
            )
        })
        binding.emptyText.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun statusText(info: Info): String = when (info.status) {
        DownloadManager.STATUS_PENDING -> getString(R.string.status_pending)
        DownloadManager.STATUS_RUNNING -> {
            val pct = if (info.total > 0) "${info.done * 100 / info.total}%" else DownloadHelper.formatSize(info.done)
            getString(R.string.status_running, pct)
        }
        DownloadManager.STATUS_PAUSED -> getString(R.string.status_paused)
        DownloadManager.STATUS_SUCCESSFUL -> getString(R.string.status_done, DownloadHelper.formatSize(info.total))
        else -> getString(R.string.status_failed)
    }

    private fun open(id: Long) {
        val info = query().firstOrNull { it.id == id } ?: return
        if (info.status != DownloadManager.STATUS_SUCCESSFUL) return
        val uri = manager.getUriForDownloadedFile(id) ?: run {
            toast(R.string.download_no_app)
            return
        }
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, info.mime ?: manager.getMimeTypeForDownloadedFile(id))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(view)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.download_no_app)
        }
    }

    private fun confirmRemove(id: Long) {
        Dialogs.confirm(
            this,
            getString(R.string.download_remove_msg),
            positive = R.string.remove,
            title = getString(R.string.download_remove_title)
        ) {
            manager.remove(id)
            store.remove(id)
            refresh()
        }
    }
}
