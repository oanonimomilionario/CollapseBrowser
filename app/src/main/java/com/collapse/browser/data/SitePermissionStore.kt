package com.collapse.browser.data

import android.Manifest
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.collapse.browser.R

/** Recursos do aparelho que um site pode pedir, com as permissões Android correspondentes. */
enum class SiteResource(val key: String, @StringRes val label: Int, val androidPermissions: Array<String>) {
    CAMERA("camera", R.string.perm_camera, arrayOf(Manifest.permission.CAMERA)),
    MICROPHONE(
        "microphone",
        R.string.perm_microphone,
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.MODIFY_AUDIO_SETTINGS)
    ),
    LOCATION(
        "location",
        R.string.perm_location,
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    );

    /** Considera liberado se o Android concedeu o necessário (localização aproximada basta). */
    fun isGranted(granted: Set<String>): Boolean = when (this) {
        LOCATION -> androidPermissions.any { it in granted }
        else -> androidPermissions.all { it in granted }
    }

    companion object {
        fun fromKey(key: String): SiteResource? = entries.firstOrNull { it.key == key }
    }
}

/** Decisões "Permitir"/"Bloquear" lembradas por site (host). */
class SitePermissionStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("collapse_site_permissions", Context.MODE_PRIVATE)

    fun get(host: String, resource: SiteResource): Boolean? {
        val key = key(host, resource)
        return if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    }

    fun set(host: String, resource: SiteResource, allowed: Boolean) =
        prefs.edit { putBoolean(key(host, resource), allowed) }

    /** Lista host → decisões, em ordem alfabética. */
    fun all(): List<Pair<String, Map<SiteResource, Boolean>>> {
        val result = sortedMapOf<String, MutableMap<SiteResource, Boolean>>()
        for ((key, value) in prefs.all) {
            val host = key.substringBeforeLast(SEPARATOR, "")
            val resource = SiteResource.fromKey(key.substringAfterLast(SEPARATOR))
            if (host.isEmpty() || resource == null || value !is Boolean) continue
            result.getOrPut(host) { mutableMapOf() }[resource] = value
        }
        return result.map { it.key to it.value.toMap() }
    }

    fun clear(host: String) = prefs.edit {
        SiteResource.entries.forEach { remove(key(host, it)) }
    }

    fun clearAll() = prefs.edit { clear() }

    private fun key(host: String, resource: SiteResource) = "$host$SEPARATOR${resource.key}"

    private companion object {
        const val SEPARATOR = "|"
    }
}
