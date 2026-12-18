package com.collapse.browser.apps

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/**
 * Registro das aplicações web próprias.
 *
 * Duas origens:
 *  1. assets/webapps.json — apps empacotados junto com o APK (editáveis no código-fonte);
 *  2. apps cadastrados pelo usuário dentro do navegador (tela "Meus apps").
 *
 * Formato do assets/webapps.json:
 * {
 *   "version": 1,
 *   "apps": [
 *     { "id": "quadro", "name": "Quadro Infinito", "url": "https://...", "description": "..." }
 *   ]
 * }
 */
class WebAppRegistry(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("collapse_webapps", Context.MODE_PRIVATE)

    fun all(): List<WebApp> = builtIn() + userApps()

    /** Ícone próprio dos apps embutidos (0 = usar a letra inicial). */
    fun iconFor(app: WebApp): Int = when (app.id) {
        QUADRO_ID -> com.collapse.browser.R.drawable.ic_app_quadro
        else -> 0
    }

    fun builtIn(): List<WebApp> {
        val raw = try {
            appContext.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            return emptyList()
        }
        return try {
            parseArray(JSONObject(raw).optJSONArray("apps") ?: JSONArray(), builtIn = true)
        } catch (e: JSONException) {
            emptyList()
        }
    }

    fun userApps(): List<WebApp> {
        val raw = prefs.getString(KEY_USER_APPS, null) ?: return emptyList()
        return try {
            parseArray(JSONArray(raw), builtIn = false)
        } catch (e: JSONException) {
            emptyList()
        }
    }

    fun add(name: String, url: String, description: String = ""): WebApp {
        val app = WebApp(UUID.randomUUID().toString(), name.trim(), url.trim(), description.trim())
        saveUserApps(userApps() + app)
        return app
    }

    fun update(app: WebApp) {
        if (app.builtIn) return
        saveUserApps(userApps().map { if (it.id == app.id) app else it })
    }

    fun remove(id: String) {
        saveUserApps(userApps().filterNot { it.id == id })
    }

    private fun saveUserApps(apps: List<WebApp>) {
        val array = JSONArray()
        apps.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("description", it.description)
            )
        }
        prefs.edit { putString(KEY_USER_APPS, array.toString()) }
    }

    private fun parseArray(array: JSONArray, builtIn: Boolean): List<WebApp> =
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            val name = o.optString("name")
            if (url.isBlank() || name.isBlank()) return@mapNotNull null
            WebApp(
                id = o.optString("id").ifBlank { "app-$i" },
                name = name,
                url = url,
                description = o.optString("description"),
                builtIn = builtIn
            )
        }

    companion object {
        const val ASSET_FILE = "webapps.json"
        const val QUADRO_ID = "quadro-infinito"
        const val KEY_USER_APPS = "user_apps"
    }
}
