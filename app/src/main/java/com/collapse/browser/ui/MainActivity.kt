package com.collapse.browser.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.collapse.browser.R
import com.collapse.browser.apps.WebAppRegistry
import com.collapse.browser.browser.BrowserCallbacks
import com.collapse.browser.browser.BrowserTab
import com.collapse.browser.browser.DownloadHelper
import com.collapse.browser.browser.TabError
import com.collapse.browser.browser.TabManager
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.data.BrowserData
import com.collapse.browser.data.SettingsStore
import com.collapse.browser.data.SiteEntry
import com.collapse.browser.databinding.ActivityMainBinding
import com.collapse.browser.databinding.ItemMenuBinding
import com.collapse.browser.databinding.SheetTabsBinding
import com.collapse.browser.util.dp
import com.collapse.browser.util.onSubmit
import com.collapse.browser.util.toast
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.net.URISyntaxException

/**
 * Tela principal: tela inicial, barra de endereço, WebView da aba atual,
 * barra inferior de navegação, menu e gerenciador de abas.
 */
class MainActivity : BaseActivity(), BrowserCallbacks {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settings: SettingsStore
    private lateinit var data: BrowserData
    private lateinit var apps: WebAppRegistry
    private lateinit var tabManager: TabManager

    private val shortcutAdapter = TileAdapter(true, ::onShortcutClick, ::onShortcutLongClick)
    private val appsAdapter = TileAdapter(false, { openApp(it.key) })
    private val recentAdapter = RowAdapter({ loadInCurrentTab(it.key) })

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingDownload: DownloadHelper.Request? = null
    private var logoPulse: ObjectAnimator? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            fileChooserCallback?.onReceiveValue(
                WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            )
            fileChooserCallback = null
        }

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val request = pendingDownload ?: return@registerForActivityResult
            pendingDownload = null
            if (granted) startDownload(request) else toast(R.string.download_permission_denied)
        }

    // ------------------------------------------------------------------ ciclo de vida

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.mainColumn)

        settings = SettingsStore(this)
        data = BrowserData(this)
        apps = WebAppRegistry(this)
        tabManager = TabManager(this, settings, this)

        seedDefaultShortcuts()
        setupHome()
        setupAddressBar()
        setupBottomBar()
        setupErrorView()
        startLogoPulse()
        onBackPressedDispatcher.addCallback(this) { handleBack() }

        // Ao trocar entre modo claro e escuro o Android recria a tela: as abas são restauradas.
        restoreSession(force = savedInstanceState != null)
        if (savedInstanceState == null) handleIntent(intent)
        if (tabManager.count == 0) tabManager.newTab(isPrivate = false)
        tabManager.current?.let { tabManager.loadPendingIfNeeded(it) }
        showCurrentTab()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        showCurrentTab()
    }

    override fun onResume() {
        super.onResume()
        tabManager.resumeAll()
        tabManager.applySettingsToAll()
        if (settings.pendingWebHistoryClear) {
            tabManager.clearAllWebHistory()
            settings.pendingWebHistoryClear = false
        }
        if (tabManager.current?.showingHome == true) refreshHome()
        updateUi()
    }

    override fun onPause() {
        tabManager.pauseAll()
        CookieManager.getInstance().flush()
        saveSession()
        super.onPause()
    }

    override fun onDestroy() {
        logoPulse?.cancel()
        logoPulse = null
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        tabManager.destroy()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ intents

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString ?: return
                if (UrlResolver.isHttpUrl(url)) tabManager.newTab(isPrivate = false, url = url)
            }
            Intent.ACTION_WEB_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() } ?: return
                tabManager.newTab(isPrivate = false, url = UrlResolver.searchUrl(query, settings.searchEngine))
            }
            ACTION_OPEN_URL -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return
                if (intent.getBooleanExtra(EXTRA_NEW_TAB, false) || tabManager.current == null) {
                    tabManager.newTab(isPrivate = false, url = url)
                } else {
                    loadInCurrentTab(url)
                }
            }
        }
    }

    // ------------------------------------------------------------------ configuração da interface

    private fun setupHome() {
        val home = binding.home
        home.shortcutsList.layoutManager = GridLayoutManager(this, 4)
        home.shortcutsList.adapter = shortcutAdapter
        home.appsList.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        home.appsList.adapter = appsAdapter
        home.recentList.layoutManager = LinearLayoutManager(this)
        home.recentList.adapter = recentAdapter
        home.homeSearchInput.onSubmit { text ->
            navigateTo(text)
            home.homeSearchInput.setText("")
            home.homeSearchInput.clearFocus()
        }
        home.manageAppsButton.setOnClickListener {
            startActivity(Intent(this, AppsActivity::class.java))
        }
    }

    private fun setupAddressBar() {
        binding.addressInput.onSubmit { text ->
            binding.addressInput.clearFocus()
            navigateTo(text)
        }
        binding.addressInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) binding.addressInput.setText(tabManager.current?.url.orEmpty())
        }
        binding.bookmarkButton.setOnClickListener { toggleBookmark() }
    }

    private fun setupBottomBar() {
        binding.backButton.setOnClickListener { handleBack() }
        binding.forwardButton.setOnClickListener { goForward() }
        binding.refreshButton.setOnClickListener { refreshOrStop() }
        binding.homeButton.setOnClickListener { goHome() }
        binding.tabsButton.setOnClickListener { showTabsSheet() }
        binding.menuButton.setOnClickListener { showMenuSheet() }
    }

    private fun setupErrorView() {
        binding.errorView.errorRetryButton.setOnClickListener {
            val tab = tabManager.current ?: return@setOnClickListener
            val failing = tab.error?.failingUrl
            tab.error = null
            if (!failing.isNullOrEmpty()) tab.webView.loadUrl(failing) else tab.webView.reload()
            updateUi()
        }
        binding.errorView.errorHomeButton.setOnClickListener { goHome() }
    }

    // ------------------------------------------------------------------ navegação

    /** Interpreta o texto da barra (endereço, pesquisa ou rota interna collapse://). */
    private fun navigateTo(input: String) {
        hideKeyboard()
        when (val target = UrlResolver.resolve(input, settings.searchEngine)) {
            is UrlResolver.Target.Load -> loadInCurrentTab(target.url)
            is UrlResolver.Target.Internal -> openInternal(target.route)
            UrlResolver.Target.None -> Unit
        }
    }

    private fun loadInCurrentTab(url: String) {
        val tab = tabManager.current ?: tabManager.newTab(isPrivate = false)
        if (!UrlResolver.isHttpUrl(url) && !url.startsWith("about:")) {
            onOpenExternal(tab, Uri.parse(url))
            return
        }
        tab.error = null
        tab.pendingUrl = null
        tab.showingHome = false
        tab.homeOverPage = false
        tab.webView.loadUrl(url)
        showCurrentTab()
    }

    private fun openInternal(route: String) {
        when (route) {
            "", "home" -> {
                val tab = tabManager.current ?: return
                tab.showingHome = true
                tab.homeOverPage = tab.url.isNotEmpty()
                showCurrentTab()
            }
            "apps" -> startActivity(Intent(this, AppsActivity::class.java))
            "history" -> startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_HISTORY))
            "bookmarks" -> startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_BOOKMARKS))
            "downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
            "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
            "about" -> startActivity(Intent(this, AboutActivity::class.java))
            else -> toast(R.string.invalid_url)
        }
    }

    private fun goHome() {
        val homePage = settings.homePage
        if (homePage.isNotEmpty()) {
            loadInCurrentTab(homePage)
            return
        }
        val tab = tabManager.current ?: return
        tab.showingHome = true
        tab.homeOverPage = tab.url.isNotEmpty()
        showCurrentTab()
        binding.home.root.alpha = 0f
        binding.home.root.animate().alpha(1f).setDuration(180).start()
    }

    private fun goForward() {
        val tab = tabManager.current ?: return
        when {
            tab.showingHome && tab.homeOverPage -> {
                tab.showingHome = false
                tab.homeOverPage = false
                showCurrentTab()
            }
            !tab.showingHome && tab.webView.canGoForward() -> {
                tab.error = null
                tab.webView.goForward()
            }
        }
        updateUi()
    }

    private fun refreshOrStop() {
        val tab = tabManager.current ?: return
        if (tab.showingHome) return
        if (tab.isLoading) {
            tab.webView.stopLoading()
            tab.isLoading = false
        } else {
            val failing = tab.error?.failingUrl
            tab.error = null
            when {
                tab.pendingUrl != null -> tabManager.loadPendingIfNeeded(tab)
                !failing.isNullOrEmpty() -> tab.webView.loadUrl(failing)
                else -> tab.webView.reload()
            }
        }
        updateUi()
    }

    private fun handleBack() {
        if (customView != null) {
            onHideCustomView()
            return
        }
        if (binding.addressInput.hasFocus()) {
            binding.addressInput.clearFocus()
            hideKeyboard()
            return
        }
        val tab = tabManager.current ?: return
        when {
            tab.showingHome && tab.homeOverPage -> {
                tab.showingHome = false
                tab.homeOverPage = false
                showCurrentTab()
            }
            !tab.showingHome && tab.webView.canGoBack() -> {
                tab.error = null
                tab.webView.goBack()
                updateUi()
            }
            !tab.showingHome -> {
                tab.showingHome = true
                tab.homeOverPage = false
                showCurrentTab()
            }
            tabManager.count > 1 -> closeTab(tab)
            else -> moveTaskToBack(true)
        }
    }

    // ------------------------------------------------------------------ abas

    private fun newTab(isPrivate: Boolean) {
        tabManager.newTab(isPrivate)
        showCurrentTab()
    }

    private fun closeTab(tab: BrowserTab) {
        val hasTabs = tabManager.close(tab)
        if (!hasTabs) tabManager.newTab(isPrivate = false)
        showCurrentTab()
    }

    private fun showCurrentTab() {
        val tab = tabManager.current ?: return
        val container = binding.webContainer
        if (container.childCount != 1 || container.getChildAt(0) !== tab.webView) {
            container.removeAllViews()
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            container.addView(
                tab.webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            tab.webView.alpha = 0f
            tab.webView.animate().alpha(1f).setDuration(150).start()
        }
        if (tab.showingHome) refreshHome()
        updateUi()
    }

    private fun tabTitle(tab: BrowserTab): String {
        val base = when {
            tab.title.isNotBlank() -> tab.title
            tab.url.isNotEmpty() -> UrlResolver.hostOf(tab.url)
            else -> getString(R.string.tab_home_title)
        }
        return if (tab.isPrivate) "$base ${getString(R.string.tab_private_suffix)}" else base
    }

    private fun showTabsSheet() {
        val dialog = BottomSheetDialog(this)
        val sheet = SheetTabsBinding.inflate(layoutInflater)
        var refresh: () -> Unit = {}

        val adapter = RowAdapter(
            onClick = { item ->
                tabManager.tabs.firstOrNull { it.id.toString() == item.key }?.let {
                    tabManager.select(it)
                    showCurrentTab()
                }
                dialog.dismiss()
            },
            onAction = { item ->
                tabManager.tabs.firstOrNull { it.id.toString() == item.key }?.let { closeTab(it) }
                refresh()
            }
        )
        refresh = {
            sheet.tabsTitle.text = getString(R.string.tabs_title, tabManager.count)
            adapter.submit(tabManager.tabs.map { tab ->
                RowItem(
                    key = tab.id.toString(),
                    title = tabTitle(tab),
                    subtitle = tab.url,
                    avatar = UrlResolver.avatarLetter(tab.title, tab.url.ifEmpty { "C" }),
                    active = tab === tabManager.current,
                    showAction = true,
                    accent = tab.isPrivate
                )
            })
        }
        sheet.tabsList.layoutManager = LinearLayoutManager(this)
        sheet.tabsList.adapter = adapter
        sheet.tabsNew.setOnClickListener { dialog.dismiss(); newTab(false) }
        sheet.tabsNewPrivate.setOnClickListener { dialog.dismiss(); newTab(true) }
        sheet.tabsCloseAll.setOnClickListener {
            dialog.dismiss()
            tabManager.closeAll()
            tabManager.newTab(isPrivate = false)
            showCurrentTab()
        }
        refresh()
        dialog.setContentView(sheet.root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
    }

    // ------------------------------------------------------------------ menu principal

    private fun showMenuSheet() {
        val dialog = BottomSheetDialog(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(16))
        }
        fun item(@StringRes label: Int, action: () -> Unit) {
            val row = ItemMenuBinding.inflate(layoutInflater, column, false)
            row.menuLabel.setText(label)
            row.root.setOnClickListener {
                dialog.dismiss()
                action()
            }
            column.addView(row.root)
        }

        item(R.string.menu_new_tab) { newTab(false) }
        item(R.string.menu_new_private_tab) { newTab(true) }
        val pageTab = tabManager.current?.takeIf { !it.showingHome && UrlResolver.isHttpUrl(it.url) }
        if (pageTab != null) {
            val bookmarked = data.bookmarks.contains(pageTab.url)
            item(if (bookmarked) R.string.menu_remove_bookmark else R.string.menu_add_bookmark) { toggleBookmark() }
            item(R.string.menu_add_shortcut) { addCurrentPageAsShortcut(pageTab) }
            item(R.string.menu_share) { sharePage(pageTab) }
        }
        item(R.string.menu_tabs) { showTabsSheet() }
        item(R.string.menu_history) {
            startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_HISTORY))
        }
        item(R.string.menu_bookmarks) {
            startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_BOOKMARKS))
        }
        item(R.string.menu_downloads) { startActivity(Intent(this, DownloadsActivity::class.java)) }
        item(R.string.menu_apps) { startActivity(Intent(this, AppsActivity::class.java)) }
        item(R.string.menu_settings) { startActivity(Intent(this, SettingsActivity::class.java)) }
        item(R.string.menu_about) { startActivity(Intent(this, AboutActivity::class.java)) }

        val scroll = NestedScrollView(this).apply { addView(column) }
        dialog.setContentView(scroll)
        dialog.show()
    }

    private fun toggleBookmark() {
        val tab = tabManager.current ?: return
        if (!UrlResolver.isHttpUrl(tab.url)) return
        if (data.bookmarks.contains(tab.url)) {
            data.bookmarks.remove(tab.url)
            toast(R.string.bookmark_removed)
        } else {
            data.bookmarks.addFirst(SiteEntry(tab.title.ifBlank { UrlResolver.hostOf(tab.url) }, tab.url))
            toast(R.string.bookmark_added)
        }
        updateUi()
    }

    private fun addCurrentPageAsShortcut(tab: BrowserTab) {
        Dialogs.nameAndUrl(
            this,
            R.string.shortcut_add_title,
            initialName = tab.title.ifBlank { UrlResolver.hostOf(tab.url) }.take(40),
            initialUrl = tab.url
        ) { name, url -> addShortcut(name, url) }
    }

    private fun addShortcut(name: String, url: String) {
        if (data.shortcuts.contains(url) || data.shortcuts.addLast(SiteEntry(name, url))) {
            toast(R.string.shortcut_added)
        } else {
            toast(R.string.shortcut_limit)
        }
        refreshHome()
    }

    private fun sharePage(tab: BrowserTab) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tab.title)
            putExtra(Intent.EXTRA_TEXT, tab.url)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share_via)))
    }

    // ------------------------------------------------------------------ tela inicial

    /** Brilho suave e contínuo do buraco negro na tela inicial. */
    private fun startLogoPulse() {
        logoPulse = ObjectAnimator.ofFloat(binding.home.homeLogo, View.ALPHA, 1f, 0.82f).apply {
            duration = 2600
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun seedDefaultShortcuts() {
        if (settings.shortcutsSeeded) return
        listOf(
            "Google" to "https://www.google.com",
            "YouTube" to "https://m.youtube.com",
            "Wikipédia" to "https://pt.wikipedia.org",
            "GitHub" to "https://github.com"
        ).forEach { (name, url) -> data.shortcuts.addLast(SiteEntry(name, url)) }
        settings.shortcutsSeeded = true
    }

    private fun refreshHome() {
        val home = binding.home
        shortcutAdapter.submit(
            data.shortcuts.all().map {
                TileItem(it.url, it.title, UrlResolver.avatarLetter(it.title, it.url))
            } + TileItem(ADD_KEY, getString(R.string.shortcut_add), "+", isAdd = true)
        )

        val appList = apps.all()
        appsAdapter.submit(appList.map { TileItem(it.id, it.name, UrlResolver.avatarLetter(it.name, it.url)) })
        home.appsList.isVisible = appList.isNotEmpty()
        home.appsEmpty.isVisible = appList.isEmpty()

        val recent = data.history.all().take(6)
        recentAdapter.submit(recent.map {
            RowItem(
                key = it.url,
                title = it.title.ifBlank { UrlResolver.hostOf(it.url) },
                subtitle = UrlResolver.hostOf(it.url),
                avatar = UrlResolver.avatarLetter(it.title, it.url)
            )
        })
        home.recentList.isVisible = recent.isNotEmpty()
        home.recentEmpty.isVisible = recent.isEmpty()
    }

    private fun onShortcutClick(item: TileItem) {
        if (item.isAdd) {
            Dialogs.nameAndUrl(this, R.string.shortcut_add_title) { name, url -> addShortcut(name, url) }
        } else {
            loadInCurrentTab(item.key)
        }
    }

    private fun onShortcutLongClick(item: TileItem) {
        val options = arrayOf(getString(R.string.edit), getString(R.string.remove))
        MaterialAlertDialogBuilder(this)
            .setTitle(item.label)
            .setItems(options) { _, which ->
                if (which == 0) {
                    Dialogs.nameAndUrl(
                        this, R.string.shortcut_edit_title,
                        initialName = item.label, initialUrl = item.key
                    ) { name, url ->
                        data.shortcuts.replace(item.key, SiteEntry(name, url))
                        refreshHome()
                    }
                } else {
                    data.shortcuts.remove(item.key)
                    toast(R.string.shortcut_removed)
                    refreshHome()
                }
            }
            .show()
    }

    private fun openApp(id: String) {
        apps.all().firstOrNull { it.id == id }?.let { loadInCurrentTab(it.url) }
    }

    // ------------------------------------------------------------------ estado visual

    private fun updateUi() {
        val tab = tabManager.current ?: return
        val home = tab.showingHome

        binding.home.root.isVisible = home
        binding.addressBar.isVisible = !home
        binding.webContainer.visibility = if (home) View.INVISIBLE else View.VISIBLE

        val error = tab.error
        binding.errorView.root.isVisible = !home && error != null
        if (error != null) {
            binding.errorView.errorTitle.text = error.title
            binding.errorView.errorMessage.text = error.message
        }

        if (!binding.addressInput.hasFocus()) binding.addressInput.setText(tab.url)
        val secure = tab.url.isEmpty() || !tab.url.startsWith("http://", ignoreCase = true)
        binding.securityIcon.setImageResource(if (secure) R.drawable.ic_lock else R.drawable.ic_warning)
        tint(binding.securityIcon, if (secure) R.color.cb_text_muted else R.color.cb_accent)
        binding.securityIcon.contentDescription =
            getString(if (secure) R.string.security_secure else R.string.security_insecure)

        val bookmarked = UrlResolver.isHttpUrl(tab.url) && data.bookmarks.contains(tab.url)
        binding.bookmarkButton.setImageResource(if (bookmarked) R.drawable.ic_star else R.drawable.ic_star_border)
        tint(binding.bookmarkButton, if (bookmarked) R.color.cb_accent else R.color.cb_text_muted)

        setEnabled(binding.backButton, !home || tab.homeOverPage || tabManager.count > 1)
        setEnabled(
            binding.forwardButton,
            (home && tab.homeOverPage) || (!home && tab.webView.canGoForward())
        )
        setEnabled(binding.refreshButton, !home)
        binding.refreshButton.setImageResource(if (tab.isLoading && !home) R.drawable.ic_close else R.drawable.ic_refresh)
        binding.refreshButton.contentDescription =
            getString(if (tab.isLoading) R.string.action_stop else R.string.action_refresh)

        binding.tabsCount.text = if (tabManager.count > 99) "∞" else tabManager.count.toString()
        binding.privateBadge.isVisible = tab.isPrivate
        binding.addressBar.setBackgroundResource(
            if (tab.isPrivate) R.drawable.bg_field_private else R.drawable.bg_field
        )
        updateProgress(tab)
    }

    private fun updateProgress(tab: BrowserTab) {
        val bar = binding.progressBar
        if (tab.isLoading && !tab.showingHome && tab.progress < 100) {
            bar.visibility = View.VISIBLE
            bar.setProgressCompat(tab.progress, true)
        } else {
            bar.visibility = View.INVISIBLE
        }
    }

    private fun tint(view: ImageView, @ColorRes color: Int) {
        ImageViewCompat.setImageTintList(view, ColorStateList.valueOf(ContextCompat.getColor(this, color)))
    }

    private fun setEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else 0.3f
    }

    private fun hideKeyboard() {
        WindowCompat.getInsetsController(window, binding.root).hide(WindowInsetsCompat.Type.ime())
    }

    // ------------------------------------------------------------------ sessão

    /** Sempre salva as abas normais; a preferência "Restaurar abas" só vale ao abrir o app do zero. */
    private fun saveSession() {
        val current = tabManager.current
        data.session.saveAll(
            tabManager.tabs
                .filter { !it.isPrivate && UrlResolver.isHttpUrl(it.url) }
                // time = 1 marca a aba que estava selecionada
                .map { SiteEntry(it.title, it.url, if (it === current) 1L else 0L) }
        )
    }

    private fun restoreSession(force: Boolean) {
        if (!force && !settings.restoreTabs) return
        val saved = data.session.all()
        saved.forEach { tabManager.newDeferredTab(it.url, it.title) }
        val selected = saved.indexOfFirst { it.time == 1L }
        if (selected >= 0) tabManager.select(selected)
    }

    // ------------------------------------------------------------------ BrowserCallbacks

    override fun onPageStarted(tab: BrowserTab, url: String) {
        tab.url = url
        tab.isLoading = true
        if (tab.error?.failingUrl != url) tab.error = null
        if (tab === tabManager.current) updateUi()
    }

    override fun onPageFinished(tab: BrowserTab, url: String) {
        tab.isLoading = false
        tab.progress = 100
        tab.webView.title?.takeIf { it.isNotBlank() }?.let { tab.title = it }
        if (!tab.isPrivate && settings.saveHistory && tab.error == null && UrlResolver.isHttpUrl(url)) {
            data.history.addFirst(SiteEntry(tab.title.ifBlank { UrlResolver.hostOf(url) }, url))
        }
        if (tab === tabManager.current) updateUi()
    }

    override fun onUrlChanged(tab: BrowserTab, url: String) {
        tab.url = url
        if (tab === tabManager.current) updateUi()
    }

    override fun onProgressChanged(tab: BrowserTab, progress: Int) {
        tab.progress = progress
        if (tab === tabManager.current) updateProgress(tab)
    }

    override fun onTitleChanged(tab: BrowserTab, title: String) {
        if (title.isNotBlank()) tab.title = title
    }

    override fun onMainFrameError(tab: BrowserTab, errorCode: Int, description: String, url: String) {
        val message = when (errorCode) {
            WebViewClient.ERROR_HOST_LOOKUP -> getString(R.string.error_host_lookup)
            WebViewClient.ERROR_CONNECT -> getString(R.string.error_connect)
            WebViewClient.ERROR_TIMEOUT -> getString(R.string.error_timeout)
            else -> description
        }
        tab.error = TabError(getString(R.string.error_title), "$message\n\n$url", url)
        tab.isLoading = false
        if (tab === tabManager.current) updateUi()
    }

    override fun onSslError(tab: BrowserTab, error: SslError) {
        // Recursos secundários com certificado inválido são apenas bloqueados;
        // a tela de erro aparece quando é a própria página.
        val isMainPage = error.url == tab.url || error.url == tab.webView.url || tab.url.isEmpty()
        if (!isMainPage) return
        val reason = getString(
            when (error.primaryError) {
                SslError.SSL_EXPIRED -> R.string.ssl_expired
                SslError.SSL_IDMISMATCH -> R.string.ssl_mismatch
                SslError.SSL_NOTYETVALID -> R.string.ssl_not_yet_valid
                SslError.SSL_UNTRUSTED -> R.string.ssl_untrusted
                SslError.SSL_DATE_INVALID -> R.string.ssl_date_invalid
                else -> R.string.ssl_invalid
            }
        )
        tab.error = TabError(
            getString(R.string.error_ssl_title),
            getString(R.string.error_ssl_msg, UrlResolver.hostOf(error.url), reason),
            error.url
        )
        tab.isLoading = false
        if (tab === tabManager.current) updateUi()
    }

    override fun onRendererGone(tab: BrowserTab) {
        tabManager.recreateWebView(tab)
        if (tab === tabManager.current) showCurrentTab()
        toast(R.string.renderer_crashed)
    }

    override fun onOpenExternal(tab: BrowserTab, uri: Uri) {
        val intent = try {
            if (uri.scheme.equals("intent", ignoreCase = true)) {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
        } catch (e: URISyntaxException) {
            return
        }
        // Proteções: apenas atividades navegáveis, sem componente explícito.
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        val fallback = intent.getStringExtra("browser_fallback_url")?.takeIf { UrlResolver.isHttpUrl(it) }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.external_title)
            .setMessage(getString(R.string.external_msg, uri.scheme + ":" + (uri.schemeSpecificPart ?: "").take(80)))
            .setPositiveButton(R.string.open) { _, _ ->
                try {
                    startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    if (fallback != null) {
                        tabManager.select(tab)
                        loadInCurrentTab(fallback)
                    } else {
                        toast(R.string.external_none)
                    }
                } catch (e: SecurityException) {
                    toast(R.string.external_none)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onCreateWindow(tab: BrowserTab, resultMsg: Message): Boolean {
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        val newTab = tabManager.newTab(tab.isPrivate)
        newTab.showingHome = false
        transport.webView = newTab.webView
        resultMsg.sendToTarget()
        showCurrentTab()
        return true
    }

    override fun onCloseWindow(tab: BrowserTab) {
        closeTab(tab)
    }

    override fun onShowFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = callback
        return try {
            fileChooserLauncher.launch(params.createIntent())
            true
        } catch (e: ActivityNotFoundException) {
            fileChooserCallback = null
            toast(R.string.file_chooser_failed)
            false
        }
    }

    override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customViewCallback = callback
        binding.fullscreenContainer.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        binding.fullscreenContainer.isVisible = true
        WindowCompat.getInsetsController(window, binding.root).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onHideCustomView() {
        val view = customView ?: return
        customView = null
        binding.fullscreenContainer.removeView(view)
        binding.fullscreenContainer.isVisible = false
        WindowCompat.getInsetsController(window, binding.root).show(WindowInsetsCompat.Type.systemBars())
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
    }

    override fun onDownloadRequested(
        tab: BrowserTab,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {
        // Abas abertas só para iniciar um download (target="_blank") ficam vazias: fecha-as.
        if ((tab.url.isEmpty() || tab.url == "about:blank") && tabManager.count > 1 && !tab.webView.canGoBack()) {
            closeTab(tab)
        }
        if (!DownloadHelper.isSupported(url)) {
            toast(R.string.download_unsupported)
            return
        }
        val request = DownloadHelper.Request(url, userAgent, contentDisposition, mimeType, contentLength, tab.isPrivate)
        val size = if (contentLength > 0) DownloadHelper.formatSize(contentLength)
        else getString(R.string.download_size_unknown)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.download_confirm_title)
            .setMessage(getString(R.string.download_confirm_msg, request.fileName, size))
            .setPositiveButton(R.string.download_action) { _, _ -> requestDownload(request) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun requestDownload(request: DownloadHelper.Request) {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingDownload = request
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            startDownload(request)
        }
    }

    private fun startDownload(request: DownloadHelper.Request) {
        val id = DownloadHelper.enqueue(this, request)
        if (id != null) toast(getString(R.string.download_started, request.fileName))
        else toast(R.string.download_failed)
    }

    companion object {
        const val ACTION_OPEN_URL = "com.collapse.browser.action.OPEN_URL"
        const val EXTRA_URL = "url"
        const val EXTRA_NEW_TAB = "new_tab"
        private const val ADD_KEY = "__add__"

        fun openUrlIntent(context: Context, url: String, newTab: Boolean): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_URL)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_NEW_TAB, newTab)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
