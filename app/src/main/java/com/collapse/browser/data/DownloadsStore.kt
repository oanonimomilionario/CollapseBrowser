package com.collapse.browser.data

import android.content.Context
import androidx.core.content.edit

/** Guarda os IDs (do DownloadManager do Android) dos downloads iniciados pelo navegador. */
class DownloadsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("collapse_downloads", Context.MODE_PRIVATE)

    fun ids(): List<Long> =
        (prefs.getString(KEY, "") ?: "")
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }

    fun add(id: Long) = save(listOf(id) + ids().filterNot { it == id })

    fun remove(id: Long) = save(ids().filterNot { it == id })

    private fun save(ids: List<Long>) = prefs.edit { putString(KEY, ids.take(500).joinToString(",")) }

    private companion object {
        const val KEY = "download_ids"
    }
}
