package com.collapse.browser.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.annotation.StringRes
import com.collapse.browser.R
import com.collapse.browser.data.BrowserData
import com.collapse.browser.data.SearchEngine
import com.collapse.browser.data.SettingsStore
import com.collapse.browser.databinding.ActivitySettingsBinding
import com.collapse.browser.databinding.ItemSectionBinding
import com.collapse.browser.databinding.ItemSettingBinding
import com.collapse.browser.util.toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var settings: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)
        settings = SettingsStore(this)
        setupHeader(binding.header, getString(R.string.settings_title))
        build()
    }

    /** Monta a lista de configurações (reconstruída após cada alteração). */
    private fun build() {
        binding.settingsContainer.removeAllViews()

        section(R.string.settings_section_general)
        action(
            R.string.settings_homepage,
            settings.homePage.ifEmpty { getString(R.string.settings_homepage_default) }
        ) { editHomePage() }
        action(R.string.settings_engine, settings.searchEngine.label) { chooseEngine() }
        toggle(R.string.settings_dark, getString(R.string.settings_dark_sub), settings.darkenPages) {
            settings.darkenPages = it
        }
        toggle(R.string.settings_js, getString(R.string.settings_js_sub), settings.javascriptEnabled) {
            settings.javascriptEnabled = it
        }
        action(R.string.settings_default_browser, getString(R.string.settings_default_browser_sub)) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        section(R.string.settings_section_privacy)
        toggle(
            R.string.settings_third_party,
            getString(R.string.settings_third_party_sub),
            settings.blockThirdPartyCookies
        ) { settings.blockThirdPartyCookies = it }
        toggle(R.string.settings_save_history, getString(R.string.settings_save_history_sub), settings.saveHistory) {
            settings.saveHistory = it
        }
        toggle(R.string.settings_restore_tabs, getString(R.string.settings_restore_tabs_sub), settings.restoreTabs) {
            settings.restoreTabs = it
        }
        action(R.string.settings_private_info, null) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.settings_private_info)
                .setMessage(R.string.settings_private_info_msg)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        section(R.string.settings_section_data)
        action(R.string.settings_clear_history, null) {
            Dialogs.confirm(this, getString(R.string.history_clear_confirm)) {
                BrowserData(this).history.clear()
                settings.pendingWebHistoryClear = true
                toast(R.string.history_cleared)
            }
        }
        action(R.string.settings_clear_cookies, null) {
            Dialogs.confirm(this, getString(R.string.settings_clear_cookies_confirm)) {
                CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
                toast(R.string.settings_cookies_cleared)
            }
        }
        action(R.string.settings_clear_cache, null) {
            Dialogs.confirm(this, getString(R.string.settings_clear_cache_confirm)) {
                val webView = WebView(this)
                webView.clearCache(true)
                webView.destroy()
                WebStorage.getInstance().deleteAllData()
                toast(R.string.settings_cache_cleared)
            }
        }
        action(R.string.settings_downloads, null) {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }

        section(R.string.settings_section_other)
        action(R.string.settings_about, null) {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun section(@StringRes label: Int) {
        val view = ItemSectionBinding.inflate(layoutInflater, binding.settingsContainer, false)
        view.sectionLabel.setText(label)
        binding.settingsContainer.addView(view.root)
    }

    private fun action(@StringRes title: Int, subtitle: String?, onClick: () -> Unit) {
        val row = ItemSettingBinding.inflate(layoutInflater, binding.settingsContainer, false)
        row.settingTitle.setText(title)
        if (subtitle != null) {
            row.settingSubtitle.text = subtitle
            row.settingSubtitle.visibility = View.VISIBLE
        }
        row.root.setOnClickListener { onClick() }
        binding.settingsContainer.addView(row.root)
    }

    private fun toggle(@StringRes title: Int, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val row = ItemSettingBinding.inflate(layoutInflater, binding.settingsContainer, false)
        row.settingTitle.setText(title)
        row.settingSubtitle.text = subtitle
        row.settingSubtitle.visibility = View.VISIBLE
        row.settingSwitch.visibility = View.VISIBLE
        row.settingSwitch.isChecked = value
        row.root.setOnClickListener {
            val newValue = !row.settingSwitch.isChecked
            row.settingSwitch.isChecked = newValue
            onChange(newValue)
        }
        binding.settingsContainer.addView(row.root)
    }

    private fun editHomePage() {
        Dialogs.nameAndUrl(
            this,
            R.string.settings_homepage,
            initialUrl = settings.homePage,
            showName = false,
            allowEmptyUrl = true
        ) { _, url ->
            settings.homePage = url
            build()
        }
    }

    private fun chooseEngine() {
        val engines = SearchEngine.entries
        val labels = engines.map { it.label }.toTypedArray()
        val current = engines.indexOf(settings.searchEngine)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_engine)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                settings.searchEngine = engines[which]
                dialog.dismiss()
                build()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
