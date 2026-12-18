package com.collapse.browser.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class SiteEntry(
    val title: String,
    val url: String,
    val time: Long = System.currentTimeMillis()
)

/**
 * Lista persistente de sites (histórico, favoritos, atalhos), guardada como JSON.
 * Cada URL aparece no máximo uma vez.
 */
class SiteListStore(context: Context, private val key: String, private val maxSize: Int) {

    private val prefs = context.applicationContext
        .getSharedPreferences("collapse_data", Context.MODE_PRIVATE)

    fun all(): List<SiteEntry> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (url.isEmpty()) null
                else SiteEntry(o.optString("title"), url, o.optLong("time"))
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    fun saveAll(entries: List<SiteEntry>) {
        val array = JSONArray()
        entries.take(maxSize).forEach {
            array.put(
                JSONObject()
                    .put("title", it.title)
                    .put("url", it.url)
                    .put("time", it.time)
            )
        }
        prefs.edit { putString(key, array.toString()) }
    }

    /** Insere no topo (removendo duplicata anterior). */
    fun addFirst(entry: SiteEntry) {
        saveAll(listOf(entry) + all().filterNot { it.url == entry.url })
    }

    /** Insere no final, se ainda não existir. Retorna false se já existia ou se o limite foi atingido. */
    fun addLast(entry: SiteEntry): Boolean {
        val current = all()
        if (current.any { it.url == entry.url } || current.size >= maxSize) return false
        saveAll(current + entry)
        return true
    }

    fun replace(oldUrl: String, entry: SiteEntry) {
        saveAll(all().map { if (it.url == oldUrl) entry else it })
    }

    fun remove(url: String) = saveAll(all().filterNot { it.url == url })

    fun contains(url: String): Boolean = all().any { it.url == url }

    fun clear() = prefs.edit { remove(key) }
}

/** Ponto único de acesso aos repositórios do app. */
class BrowserData(context: Context) {
    val history = SiteListStore(context, "history", 1000)
    val bookmarks = SiteListStore(context, "bookmarks", 2000)
    val shortcuts = SiteListStore(context, "shortcuts", 24)
    val session = SiteListStore(context, "session_tabs", 50)
}
