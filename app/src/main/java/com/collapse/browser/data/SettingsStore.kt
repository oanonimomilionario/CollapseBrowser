package com.collapse.browser.data

import android.content.Context
import androidx.core.content.edit

/** Preferências do usuário, persistidas em SharedPreferences. */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("collapse_settings", Context.MODE_PRIVATE)

    /** URL da página inicial. Vazio = tela inicial própria do Collapse Browser. */
    var homePage: String
        get() = prefs.getString(KEY_HOME, "") ?: ""
        set(value) = prefs.edit { putString(KEY_HOME, value.trim()) }

    var searchEngine: SearchEngine
        get() = SearchEngine.fromId(prefs.getString(KEY_ENGINE, null))
        set(value) = prefs.edit { putString(KEY_ENGINE, value.id) }

    /** Escurecimento algorítmico de sites que não têm modo escuro. */
    var darkenPages: Boolean
        get() = prefs.getBoolean(KEY_DARKEN, true)
        set(value) = prefs.edit { putBoolean(KEY_DARKEN, value) }

    var javascriptEnabled: Boolean
        get() = prefs.getBoolean(KEY_JS, true)
        set(value) = prefs.edit { putBoolean(KEY_JS, value) }

    var blockThirdPartyCookies: Boolean
        get() = prefs.getBoolean(KEY_3P_COOKIES, false)
        set(value) = prefs.edit { putBoolean(KEY_3P_COOKIES, value) }

    /** Animação do planetinha colapsando ao abrir o app. */
    var introAnimation: Boolean
        get() = prefs.getBoolean(KEY_INTRO, true)
        set(value) = prefs.edit { putBoolean(KEY_INTRO, value) }

    var saveHistory: Boolean
        get() = prefs.getBoolean(KEY_SAVE_HISTORY, true)
        set(value) = prefs.edit { putBoolean(KEY_SAVE_HISTORY, value) }

    var restoreTabs: Boolean
        get() = prefs.getBoolean(KEY_RESTORE_TABS, true)
        set(value) = prefs.edit { putBoolean(KEY_RESTORE_TABS, value) }

    var shortcutsSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit { putBoolean(KEY_SEEDED, value) }

    /** Sinaliza para a tela principal que o histórico interno das abas também deve ser limpo. */
    var pendingWebHistoryClear: Boolean
        get() = prefs.getBoolean(KEY_PENDING_CLEAR, false)
        set(value) = prefs.edit { putBoolean(KEY_PENDING_CLEAR, value) }

    private companion object {
        const val KEY_HOME = "home_page"
        const val KEY_ENGINE = "search_engine"
        const val KEY_DARKEN = "darken_pages"
        const val KEY_JS = "javascript"
        const val KEY_3P_COOKIES = "block_third_party_cookies"
        const val KEY_SAVE_HISTORY = "save_history"
        const val KEY_INTRO = "intro_animation"
        const val KEY_RESTORE_TABS = "restore_tabs"
        const val KEY_SEEDED = "shortcuts_seeded"
        const val KEY_PENDING_CLEAR = "pending_web_history_clear"
    }
}
