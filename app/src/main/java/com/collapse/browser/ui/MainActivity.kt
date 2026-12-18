package com.collapse.browser.ui

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.URLUtil
import android.content.DialogInterface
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
import android.provider.MediaStore
import android.provider.Settings
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.widget.GridLayout
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.animation.doOnEnd
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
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
import com.collapse.browser.data.SitePermissionStore
import com.collapse.browser.data.SiteResource
import com.collapse.browser.databinding.ActivityMainBinding
import com.collapse.browser.databinding.ItemMenuTileBinding
import com.collapse.browser.databinding.SheetMenuBinding
import com.collapse.browser.databinding.ItemActionRowBinding
import com.collapse.browser.databinding.SheetActionsBinding
import com.collapse.browser.ui.widget.PlanetView
import com.collapse.browser.util.PermissionBroker
import com.collapse.browser.util.dp
import com.collapse.browser.util.onSubmit
import com.collapse.browser.util.toast
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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
    private var introAnimator: Animator? = null
    private var homeFloat: Animator? = null

    private val permissionBroker = PermissionBroker(this)
    private lateinit var sitePermissions: SitePermissionStore
    private var permissionDialog: AlertDialog? = null
    private var activeMediaRequest: PermissionRequest? = null
    private var geolocationPromptActive = false
    private var cameraPhotoFile: File? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = fileChooserCallback
            val photo = cameraPhotoFile
            fileChooserCallback = null
            cameraPhotoFile = null
            if (callback == null) return@registerForActivityResult
            if (result.resultCode != RESULT_OK) {
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }
            val uris = mutableListOf<Uri>()
            val data = result.data
            data?.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris += it }
            }
            if (uris.isEmpty()) data?.data?.let { uris += it }
            // Foto tirada pela câmera: o app de câmera grava no arquivo e não devolve dados.
            if (photo != null && photo.length() > 0) {
                val photoUri = FileProvider.getUriForFile(this, "$packageName.files", photo)
                if (uris.isEmpty() || uris.all { it == photoUri }) {
                    uris.clear()
                    uris += photoUri
                }
            }
            callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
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
        applySystemInsets(binding.browserRoot, listOf(binding.mainColumn, binding.tabsPanel))

        settings = SettingsStore(this)
        data = BrowserData(this)
        apps = WebAppRegistry(this)
        sitePermissions = SitePermissionStore(this)
        tabManager = TabManager(this, settings, this)

        seedDefaultShortcuts()
        setupHome()
        setupAddressBar()
        setupToolbar()
        setupErrorView()
        setupTabsOverlay()
        startHomePlanetFloat()
        onBackPressedDispatcher.addCallback(this) { handleBack() }

        // Ao trocar entre modo claro e escuro o Android recria a tela: as abas são restauradas.
        restoreSession(force = savedInstanceState != null)
        if (savedInstanceState == null) handleIntent(intent)
        if (tabManager.count == 0) tabManager.newTab(isPrivate = false)
        tabManager.current?.let { tabManager.loadPendingIfNeeded(it) }
        showCurrentTab()
        if (shouldPlayIntro(savedInstanceState)) playIntro()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        showCurrentTab()
    }

    override fun onResume() {
        super.onResume()
        homeFloat?.resume()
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
        homeFloat?.pause()
        tabManager.pauseAll()
        CookieManager.getInstance().flush()
        saveSession()
        super.onPause()
    }

    override fun onDestroy() {
        introAnimator?.removeAllListeners()
        introAnimator?.cancel()
        introAnimator = null
        homeFloat?.cancel()
        homeFloat = null
        permissionDialog?.dismiss()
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
            // Como no Chrome: ao digitar, a pílula ocupa a barra inteira
            val showButtons = !hasFocus
            binding.homeButton.isVisible = showButtons && tabManager.current?.showingHome == false
            binding.tabsButton.isVisible = showButtons
            binding.menuButton.isVisible = showButtons
        }
    }

    private fun setupToolbar() {
        binding.refreshButton.setOnClickListener { refreshOrStop() }
        binding.homeButton.setOnClickListener { goHome() }
        binding.tabsButton.setOnClickListener { showTabsOverlay() }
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
            "quadro" -> openApp(WebAppRegistry.QUADRO_ID)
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
        if (binding.introOverlay.isVisible) {
            finishIntro(cancel = true)
            return
        }
        if (binding.tabsOverlay.isVisible) {
            hideTabsOverlay()
            return
        }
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
            // Guarda a prévia da aba que está saindo de cena
            (container.getChildAt(0) as? WebView)?.let { old ->
                tabManager.tabs.firstOrNull { it.webView === old }?.let { captureThumbnail(it) }
            }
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

    // ------------------------------------------------------------------ tela de abas (cartões)

    private var tabsAdapter: TabCardAdapter? = null

    private val tabCardListener = object : TabCardAdapter.Listener {
        override fun currentTab(): BrowserTab? = tabManager.current
        override fun titleFor(tab: BrowserTab): String = tabTitle(tab)

        override fun onTabClick(tab: BrowserTab) {
            tabManager.select(tab)
            showCurrentTab()
            hideTabsOverlay()
        }

        override fun onTabClose(tab: BrowserTab) {
            if (tab.pinned) {
                toast(R.string.tab_pinned_close_hint)
                return
            }
            closeTab(tab)
            refreshTabsOverlay()
        }

        override fun onTabPin(tab: BrowserTab) {
            val pin = !tab.pinned
            tabManager.setPinned(tab, pin)
            toast(if (pin) R.string.tab_pinned else R.string.tab_unpinned)
            refreshTabsOverlay()
        }
    }

    /** Arrastar para reordenar; abas fixadas e não fixadas não se misturam. */
    private val tabDragHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0
    ) {
        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            if (tabManager.tabs[from].pinned != tabManager.tabs[to].pinned) return false
            tabManager.move(from, to)
            recyclerView.adapter?.notifyItemMoved(from, to)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                viewHolder?.itemView?.animate()?.scaleX(1.06f)?.scaleY(1.06f)?.setDuration(120)?.start()
                viewHolder?.itemView?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            }
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }
    })

    private fun setupTabsOverlay() {
        val grid = binding.tabsGrid
        grid.layoutManager = GridLayoutManager(this, 2)
        val adapter = TabCardAdapter(tabManager.tabs, tabCardListener)
        tabsAdapter = adapter
        grid.adapter = adapter
        tabDragHelper.attachToRecyclerView(grid)
        binding.tabsCloseOverlay.setOnClickListener { hideTabsOverlay() }
        binding.tabsNew.setOnClickListener {
            hideTabsOverlay()
            newTab(false)
        }
        binding.tabsNewPrivate.setOnClickListener {
            hideTabsOverlay()
            newTab(true)
        }
        binding.tabsCloseAll.setOnClickListener {
            Dialogs.confirm(this, getString(R.string.tabs_close_all_confirm), positive = R.string.tabs_close_all) {
                if (!tabManager.closeUnpinned()) tabManager.newTab(isPrivate = false)
                showCurrentTab()
                refreshTabsOverlay()
            }
        }
    }

    private fun showTabsOverlay() {
        tabManager.current?.let { captureThumbnail(it) }
        refreshTabsOverlay()
        val overlay = binding.tabsOverlay
        overlay.alpha = 0f
        overlay.isVisible = true
        overlay.animate().alpha(1f).setDuration(180).start()
        // Fundo transparente com desfoque da página (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.mainColumn.setRenderEffect(RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP))
        }
        val index = tabManager.currentIndex
        if (index >= 0) binding.tabsGrid.scrollToPosition(index)
        binding.tabsGrid.scheduleLayoutAnimation()
    }

    private fun hideTabsOverlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) binding.mainColumn.setRenderEffect(null)
        binding.tabsOverlay.animate().alpha(0f).setDuration(150).withEndAction {
            binding.tabsOverlay.isVisible = false
            binding.tabsOverlay.alpha = 1f
        }.start()
    }

    private fun refreshTabsOverlay() {
        binding.tabsTitle.text = getString(R.string.tabs_title, tabManager.count)
        @Suppress("NotifyDataSetChanged")
        tabsAdapter?.notifyDataSetChanged()
    }

    /** Captura uma miniatura quadrada do topo visível da página. */
    private fun captureThumbnail(tab: BrowserTab) {
        if (tab.showingHome) return
        val webView = tab.webView
        if (webView.width <= 0 || webView.height <= 0 || webView.parent == null) return
        try {
            val size = 360
            val scale = size / webView.width.toFloat()
            val height = (minOf(webView.width, webView.height) * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(size, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
            webView.draw(canvas)
            tab.thumbnail = bitmap
        } catch (e: RuntimeException) {
            // Sem prévia desta vez
        } catch (e: OutOfMemoryError) {
            tab.thumbnail = null
        }
    }

    // ------------------------------------------------------------------ menu principal

    private fun showMenuSheet() {
        val dialog = BottomSheetDialog(this)
        val sheet = SheetMenuBinding.inflate(layoutInflater)

        fun tile(@DrawableRes icon: Int, @StringRes label: Int, highlight: Boolean = false, action: () -> Unit) {
            val item = ItemMenuTileBinding.inflate(layoutInflater, sheet.menuGrid, false)
            item.tileIconImage.setImageResource(icon)
            item.tileText.setText(label)
            if (highlight) {
                item.tileIconBox.setBackgroundResource(R.drawable.bg_icon_tile_highlight)
                tint(item.tileIconImage, R.color.cb_on_highlight)
            }
            item.root.setOnClickListener {
                dialog.dismiss()
                action()
            }
            item.root.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply { width = 0 }
            sheet.menuGrid.addView(item.root)
        }

        setupQuickActions(sheet, dialog)

        tile(R.drawable.ic_plus, R.string.menu_new_tab, highlight = true) { newTab(false) }
        tile(R.drawable.ic_private, R.string.menu_new_private_tab) { newTab(true) }
        tile(R.drawable.ic_tabs, R.string.menu_tabs) { showTabsOverlay() }
        val pageTab = tabManager.current?.takeIf { !it.showingHome && UrlResolver.isHttpUrl(it.url) }
        if (pageTab != null) {
            tile(R.drawable.ic_install_mobile, R.string.menu_install_app) { installOnLauncher(pageTab) }
            tile(R.drawable.ic_pin, R.string.menu_add_shortcut) { addCurrentPageAsShortcut(pageTab) }
        }
        tile(R.drawable.ic_history, R.string.menu_history) {
            startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_HISTORY))
        }
        tile(R.drawable.ic_star, R.string.menu_bookmarks) {
            startActivity(LinkListActivity.intent(this, LinkListActivity.MODE_BOOKMARKS))
        }
        tile(R.drawable.ic_download, R.string.menu_downloads) {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }
        tile(R.drawable.ic_apps, R.string.menu_apps) { startActivity(Intent(this, AppsActivity::class.java)) }
        tile(R.drawable.ic_shield, R.string.menu_site_permissions) {
            startActivity(Intent(this, SitePermissionsActivity::class.java))
        }
        tile(R.drawable.ic_settings, R.string.menu_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        tile(R.drawable.ic_info, R.string.menu_about) { startActivity(Intent(this, AboutActivity::class.java)) }

        dialog.setContentView(sheet.root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
    }

    /** Linha de ações rápidas no topo do menu, como no Chrome. */
    private fun setupQuickActions(sheet: SheetMenuBinding, dialog: BottomSheetDialog) {
        val tab = tabManager.current
        val home = tab?.showingHome != false
        val pageTab = tab?.takeIf { !it.showingHome && UrlResolver.isHttpUrl(it.url) }

        fun bind(view: ImageButton, enabled: Boolean, action: () -> Unit) {
            setEnabled(view, enabled)
            view.setOnClickListener {
                dialog.dismiss()
                action()
            }
        }

        bind(
            sheet.quickBack,
            tab != null && (!home || tab.homeOverPage || tabManager.count > 1)
        ) { handleBack() }
        bind(
            sheet.quickForward,
            tab != null && ((home && tab.homeOverPage) || (!home && tab.webView.canGoForward()))
        ) { goForward() }

        val bookmarked = pageTab != null && data.bookmarks.contains(pageTab.url)
        sheet.quickBookmark.setImageResource(if (bookmarked) R.drawable.ic_star_filled else R.drawable.ic_star)
        sheet.quickBookmark.contentDescription =
            getString(if (bookmarked) R.string.menu_remove_bookmark else R.string.menu_add_bookmark)
        if (bookmarked) tint(sheet.quickBookmark, R.color.cb_accent)
        bind(sheet.quickBookmark, pageTab != null) { toggleBookmark() }
        bind(sheet.quickShare, pageTab != null) { pageTab?.let { sharePage(it) } }

        val loading = tab?.isLoading == true && !home
        sheet.quickRefresh.setImageResource(if (loading) R.drawable.ic_close else R.drawable.ic_refresh)
        sheet.quickRefresh.contentDescription =
            getString(if (loading) R.string.action_stop else R.string.action_refresh)
        bind(sheet.quickRefresh, !home) { refreshOrStop() }
    }

    /**
     * "Instalar no celular": cria um ícone na tela do Android que abre a página
     * (ou o app embutido, como o Quadro Infinito) direto no Collapse Browser.
     */
    private fun installOnLauncher(tab: BrowserTab) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            toast(R.string.install_unsupported)
            return
        }
        val url = tab.url
        val localApp = apps.all().firstOrNull { it.url == url }
        val label = (localApp?.name ?: tab.title.ifBlank { UrlResolver.hostOf(url) }).take(40)
        val favicon = tab.webView.favicon
        val icon = when {
            localApp?.id == "quadro-infinito" -> IconCompat.createWithResource(this, R.drawable.ic_app_quadro)
            favicon != null -> IconCompat.createWithBitmap(favicon)
            else -> IconCompat.createWithResource(this, R.mipmap.ic_launcher)
        }
        val shortcut = ShortcutInfoCompat.Builder(this, "site-" + url.hashCode())
            .setShortLabel(label)
            .setIcon(icon)
            .setIntent(openUrlIntent(this, url, newTab = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            .build()
        if (ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)) {
            toast(getString(R.string.install_requested, label))
        } else {
            toast(R.string.install_unsupported)
        }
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

    /** O planeta explodido da tela inicial "respira" e balança devagar. */
    private fun startHomePlanetFloat() {
        val planet = binding.home.homePlanet
        val breathe = ValueAnimator.ofFloat(0.97f, 1.1f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { planet.explosion = it.animatedValue as Float }
        }
        val sway = ObjectAnimator.ofFloat(planet, View.ROTATION, -6f, 6f).apply {
            duration = 5400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        homeFloat = AnimatorSet().apply {
            playTogether(breathe, sway)
            start()
        }
    }

    // ------------------------------------------------------------------ animação de abertura

    private fun shouldPlayIntro(savedInstanceState: Bundle?): Boolean {
        if (savedInstanceState != null || !settings.introAnimation) return false
        if (!ValueAnimator.areAnimatorsEnabled()) return false
        val action = intent?.action
        return action != Intent.ACTION_VIEW && action != Intent.ACTION_WEB_SEARCH && action != ACTION_OPEN_URL
    }

    /** A Terra aparece, treme, racha, explode e o planeta explodido voa para o lado do logotipo. */
    private fun playIntro() {
        val overlay = binding.introOverlay
        val planet = binding.introPlanet
        overlay.isVisible = true
        binding.brandPlanet.visibility = View.INVISIBLE
        planet.explosion = 0f
        planet.shockwave = 0f
        planet.scaleX = 0.5f
        planet.scaleY = 0.5f
        planet.alpha = 0f
        overlay.setOnClickListener { finishIntro(cancel = true) }

        overlay.post {
            if (!overlay.isVisible) return@post
            val pop = AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(planet, View.SCALE_X, 0.5f, 1f),
                    ObjectAnimator.ofFloat(planet, View.SCALE_Y, 0.5f, 1f),
                    ObjectAnimator.ofFloat(planet, View.ALPHA, 0f, 1f)
                )
                duration = 520
                interpolator = OvershootInterpolator(1.6f)
            }
            val amp = dp(7).toFloat()
            val shake = ObjectAnimator.ofFloat(
                planet, View.TRANSLATION_X,
                0f, -amp, amp, -amp, amp, -amp * 0.6f, amp * 0.6f, 0f
            ).apply {
                duration = 460
                startDelay = 220
            }
            // 0–30%: a Terra racha com fogo laranja; 30–100%: os pedaços se separam
            val explode = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1250
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    val v = it.animatedValue as Float
                    planet.explosion = v
                    planet.shockwave = ((v - 0.3f) / 0.7f * 1.25f).coerceIn(0f, 1f)
                }
            }
            introAnimator = AnimatorSet().apply {
                playSequentially(pop, shake, explode, buildIntroFlight(planet))
                doOnEnd { finishIntro(cancel = false) }
                start()
            }
        }
    }

    private fun buildIntroFlight(planet: PlanetView): Animator {
        val target = binding.brandPlanet
        if (!binding.brandGroup.isVisible || target.width == 0) {
            // Abrindo direto numa página: a marca não está no topo, então o planeta só some.
            return AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(planet, View.SCALE_X, 1f, 0.2f),
                    ObjectAnimator.ofFloat(planet, View.SCALE_Y, 1f, 0.2f),
                    ObjectAnimator.ofFloat(planet, View.ALPHA, 1f, 0f),
                    ObjectAnimator.ofFloat(binding.introBackdrop, View.ALPHA, 1f, 0f),
                    ObjectAnimator.ofFloat(binding.introTitle, View.ALPHA, 1f, 0f)
                )
                duration = 500
                startDelay = 200
                interpolator = AccelerateDecelerateInterpolator()
            }
        }
        val targetPos = IntArray(2)
        val overlayPos = IntArray(2)
        target.getLocationInWindow(targetPos)
        binding.introOverlay.getLocationInWindow(overlayPos)
        val planetCx = overlayPos[0] + planet.left + planet.width / 2f
        val planetCy = overlayPos[1] + planet.top + planet.height / 2f
        val targetCx = targetPos[0] + target.width / 2f
        val targetCy = targetPos[1] + target.height / 2f
        val scale = if (planet.width > 0) target.width / planet.width.toFloat() else 0.2f
        return AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(planet, View.TRANSLATION_X, 0f, targetCx - planetCx),
                ObjectAnimator.ofFloat(planet, View.TRANSLATION_Y, 0f, targetCy - planetCy),
                ObjectAnimator.ofFloat(planet, View.SCALE_X, 1f, scale),
                ObjectAnimator.ofFloat(planet, View.SCALE_Y, 1f, scale),
                ObjectAnimator.ofFloat(binding.introBackdrop, View.ALPHA, 1f, 0f),
                ObjectAnimator.ofFloat(binding.introTitle, View.ALPHA, 1f, 0f)
            )
            duration = 650
            startDelay = 250
            interpolator = AccelerateDecelerateInterpolator()
        }
    }

    private fun finishIntro(cancel: Boolean) {
        val animator = introAnimator
        introAnimator = null
        if (cancel && animator != null) {
            animator.removeAllListeners()
            animator.cancel()
        }
        binding.introOverlay.isVisible = false
        binding.brandPlanet.visibility = View.VISIBLE
        if (cancel) {
            binding.brandPlanet.alpha = 0f
            binding.brandPlanet.animate().alpha(1f).setDuration(200).start()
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
        appsAdapter.submit(appList.map {
            TileItem(it.id, it.name, UrlResolver.avatarLetter(it.name, it.url), icon = apps.iconFor(it))
        })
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
        // Tela inicial: marca no topo esquerdo. Navegando: a barra de endereço assume o topo.
        binding.brandGroup.isVisible = home
        binding.brandSpacer.isVisible = home
        binding.addressBar.isVisible = !home
        binding.homeButton.isVisible = !home && !binding.addressInput.hasFocus()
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

        setEnabled(binding.refreshButton, !home)
        binding.refreshButton.setImageResource(if (tab.isLoading && !home) R.drawable.ic_close else R.drawable.ic_refresh)
        binding.refreshButton.contentDescription =
            getString(if (tab.isLoading) R.string.action_stop else R.string.action_refresh)

        binding.tabsCount.text = if (tabManager.count > 99) "∞" else tabManager.count.toString()
        binding.privateBadge.isVisible = tab.isPrivate && home
        binding.addressBar.setBackgroundResource(
            if (tab.isPrivate) R.drawable.bg_omnibox_private else R.drawable.bg_omnibox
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
                // "time" guarda marcadores: 1 = aba selecionada, 2 = aba fixada
                .map {
                    val flags = (if (it === current) FLAG_SELECTED else 0L) or (if (it.pinned) FLAG_PINNED else 0L)
                    SiteEntry(it.title, it.url, flags)
                }
        )
    }

    private fun restoreSession(force: Boolean) {
        if (!force && !settings.restoreTabs) return
        val saved = data.session.all()
        saved.forEach { tabManager.newDeferredTab(it.url, it.title, pinned = it.time and FLAG_PINNED != 0L) }
        val selected = saved.indexOfFirst { it.time and FLAG_SELECTED != 0L }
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
        val accepts = params.acceptTypes.orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        val imageExtensions = setOf(".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif", ".gif")
        val wantsImage = accepts.isEmpty() || accepts.any {
            it.startsWith("image/") || it == "*/*" || it in imageExtensions
        }
        val wantsVideo = accepts.any { it.startsWith("video/") }
        if (wantsImage || wantsVideo) {
            // A câmera só entra como opção depois que o Android liberar a permissão.
            permissionBroker.ensure(arrayOf(Manifest.permission.CAMERA)) { granted ->
                launchFileChooser(params, Manifest.permission.CAMERA in granted, wantsImage, wantsVideo)
            }
        } else {
            launchFileChooser(params, cameraAllowed = false, wantsImage = false, wantsVideo = false)
        }
        return true
    }

    /** Abre o seletor de documentos/arquivos, com a câmera como opção quando fizer sentido. */
    private fun launchFileChooser(
        params: WebChromeClient.FileChooserParams,
        cameraAllowed: Boolean,
        wantsImage: Boolean,
        wantsVideo: Boolean
    ) {
        if (fileChooserCallback == null) return
        val content = params.createIntent()
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        val cameraIntents = mutableListOf<Intent>()
        cameraPhotoFile = null
        if (cameraAllowed && wantsImage) {
            try {
                val dir = File(cacheDir, "captures").apply { mkdirs() }
                val file = File(dir, "foto_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
                cameraPhotoFile = file
                cameraIntents += Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    clipData = ClipData.newRawUri("", uri)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } catch (e: IllegalArgumentException) {
                cameraPhotoFile = null
            }
        }
        if (cameraAllowed && wantsVideo) cameraIntents += Intent(MediaStore.ACTION_VIDEO_CAPTURE)

        val intent = if (params.isCaptureEnabled && cameraIntents.isNotEmpty()) {
            cameraIntents.first()
        } else {
            Intent.createChooser(content, getString(R.string.file_chooser_title)).apply {
                if (cameraIntents.isNotEmpty()) {
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, cameraIntents.toTypedArray())
                }
            }
        }
        try {
            fileChooserLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            fileChooserCallback?.onReceiveValue(null)
            fileChooserCallback = null
            cameraPhotoFile = null
            toast(R.string.file_chooser_failed)
        }
    }

    // ------------------------------------------------------------------ segurar foto ou link

    override fun onLongPress(tab: BrowserTab): Boolean {
        val result = tab.webView.hitTestResult
        val extra = result.extra
        when (result.type) {
            WebView.HitTestResult.IMAGE_TYPE -> {
                if (extra.isNullOrEmpty()) return false
                showPressActions(tab, link = null, image = extra)
            }
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                if (extra.isNullOrEmpty()) return false
                showPressActions(tab, link = extra, image = null)
            }
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                // Foto dentro de um link: o endereço do link chega por mensagem
                val handler = Handler(Looper.getMainLooper()) { msg ->
                    val href = msg.data.getString("url")?.takeIf { it.isNotEmpty() }
                    showPressActions(tab, link = href, image = extra)
                    true
                }
                tab.webView.requestFocusNodeHref(handler.obtainMessage())
            }
            else -> return false
        }
        tab.webView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        return true
    }

    private fun showPressActions(tab: BrowserTab, link: String?, image: String?) {
        if (link == null && image == null) return
        val dialog = BottomSheetDialog(this)
        val sheet = SheetActionsBinding.inflate(layoutInflater)
        sheet.actionsUrl.text = link ?: image
        sheet.actionsIcon.setImageResource(if (image != null) R.drawable.ic_image else R.drawable.ic_link)

        fun action(@DrawableRes icon: Int, @StringRes label: Int, run: () -> Unit) {
            val row = ItemActionRowBinding.inflate(layoutInflater, sheet.actionsList, false)
            row.actionIcon.setImageResource(icon)
            row.actionLabel.setText(label)
            row.root.setOnClickListener {
                dialog.dismiss()
                run()
            }
            sheet.actionsList.addView(row.root)
        }

        if (link != null && UrlResolver.isHttpUrl(link)) {
            action(R.drawable.ic_open_new, R.string.ctx_open_new_tab) { openInBackgroundTab(link, tab.isPrivate) }
            action(R.drawable.ic_private, R.string.ctx_open_private_tab) {
                tabManager.newTab(isPrivate = true, url = link)
                showCurrentTab()
            }
        }
        if (image != null) {
            if (UrlResolver.isHttpUrl(image)) {
                action(R.drawable.ic_image, R.string.ctx_open_image) { openInBackgroundTab(image, tab.isPrivate) }
            }
            action(R.drawable.ic_download, R.string.ctx_download_image) { downloadImage(tab, image) }
            if (UrlResolver.isHttpUrl(image)) {
                action(R.drawable.ic_share, R.string.ctx_share_image) { shareText(image) }
                action(R.drawable.ic_copy, R.string.ctx_copy_image) { copyText(image) }
            }
        }
        if (link != null) {
            action(R.drawable.ic_copy, R.string.ctx_copy_link) { copyText(link) }
            action(R.drawable.ic_share, R.string.ctx_share_link) { shareText(link) }
            if (UrlResolver.isHttpUrl(link)) {
                action(R.drawable.ic_download, R.string.ctx_download_link) {
                    requestDownload(
                        DownloadHelper.Request(link, tab.webView.settings.userAgentString, null, null, -1, tab.isPrivate)
                    )
                }
            }
        }
        dialog.setContentView(sheet.root)
        dialog.show()
    }

    private fun openInBackgroundTab(url: String, isPrivate: Boolean) {
        val opened = tabManager.newTab(isPrivate = isPrivate, url = url, select = false)
        updateUi()
        Snackbar.make(binding.browserRoot, R.string.ctx_opened_background, Snackbar.LENGTH_LONG)
            .setAction(R.string.ctx_view) {
                tabManager.select(opened)
                showCurrentTab()
            }
            .show()
    }

    private fun copyText(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("link", text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(R.string.ctx_copied)
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share_via)))
    }

    private fun downloadImage(tab: BrowserTab, url: String) {
        when {
            UrlResolver.isHttpUrl(url) -> {
                val mime = URLUtil.guessFileName(url, null, null).substringAfterLast('.', "").let { ext ->
                    android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
                } ?: "image/*"
                requestDownload(
                    DownloadHelper.Request(url, tab.webView.settings.userAgentString, null, mime, -1, tab.isPrivate)
                )
            }
            url.startsWith("data:image/", ignoreCase = true) -> saveDataImage(url)
            else -> toast(R.string.download_unsupported)
        }
    }

    /** Salva imagens embutidas na página (data:image/...;base64,...) na pasta Downloads. */
    private fun saveDataImage(dataUrl: String) {
        val header = dataUrl.substringBefore(',')
        if (!header.contains(";base64", ignoreCase = true)) {
            toast(R.string.download_unsupported)
            return
        }
        val mime = header.removePrefix("data:").substringBefore(';').ifBlank { "image/png" }
        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
        val name = "imagem_${System.currentTimeMillis()}.$ext"
        try {
            val bytes = Base64.decode(dataUrl.substringAfter(','), Base64.DEFAULT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("sem destino")
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IOException("sem saída")
            } else {
                if (!permissionBroker.isGranted(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
                    permissionBroker.ensure(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)) { granted ->
                        if (Manifest.permission.WRITE_EXTERNAL_STORAGE in granted) saveDataImage(dataUrl)
                        else toast(R.string.download_permission_denied)
                    }
                    return
                }
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { it.write(bytes) }
            }
            toast(R.string.ctx_image_saved)
        } catch (e: IOException) {
            toast(R.string.download_failed)
        } catch (e: IllegalArgumentException) {
            toast(R.string.download_failed)
        } catch (e: SecurityException) {
            toast(R.string.download_failed)
        }
    }

    // ------------------------------------------------------------------ permissões dos sites

    override fun onPermissionRequest(tab: BrowserTab, request: PermissionRequest) {
        val origin = request.origin
        val wanted = request.resources.mapNotNull {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> SiteResource.CAMERA
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> SiteResource.MICROPHONE
                else -> null
            }
        }.distinct()
        val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources
        if (wanted.isEmpty()) {
            // Conteúdo protegido (vídeos com DRM) é liberado só em sites HTTPS.
            safely {
                if (drm && isSecureOrigin(origin)) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                } else {
                    request.deny()
                }
            }
            return
        }
        if (!isSecureOrigin(origin)) {
            toast(R.string.perm_insecure)
            safely { request.deny() }
            return
        }
        activeMediaRequest = request
        askSitePermission(tab, origin.host ?: origin.toString(), wanted) { allowed ->
            if (activeMediaRequest === request) activeMediaRequest = null
            val resources = mutableListOf<String>()
            if (SiteResource.CAMERA in allowed) resources += PermissionRequest.RESOURCE_VIDEO_CAPTURE
            if (SiteResource.MICROPHONE in allowed) resources += PermissionRequest.RESOURCE_AUDIO_CAPTURE
            if (drm) resources += PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
            safely {
                if (resources.isEmpty()) request.deny() else request.grant(resources.toTypedArray())
            }
        }
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest) {
        if (activeMediaRequest === request) {
            activeMediaRequest = null
            permissionDialog?.dismiss()
        }
    }

    override fun onGeolocationPrompt(tab: BrowserTab, origin: String, callback: GeolocationPermissions.Callback) {
        val uri = Uri.parse(origin)
        if (!isSecureOrigin(uri)) {
            callback.invoke(origin, false, false)
            return
        }
        geolocationPromptActive = true
        askSitePermission(tab, uri.host ?: origin, listOf(SiteResource.LOCATION)) { allowed ->
            geolocationPromptActive = false
            callback.invoke(origin, SiteResource.LOCATION in allowed, false)
        }
    }

    override fun onGeolocationPromptHidden() {
        if (geolocationPromptActive) {
            geolocationPromptActive = false
            permissionDialog?.dismiss()
        }
    }

    /**
     * Pergunta ao usuário (ou usa a decisão lembrada) e depois garante a permissão do Android.
     * Abas privadas nunca guardam a decisão.
     */
    private fun askSitePermission(
        tab: BrowserTab,
        host: String,
        resources: List<SiteResource>,
        onDone: (Set<SiteResource>) -> Unit
    ) {
        val remembered: Map<SiteResource, Boolean> = if (tab.isPrivate) emptyMap() else resources.mapNotNull { r ->
            sitePermissions.get(host, r)?.let { r to it }
        }.toMap()
        if (remembered.size == resources.size) {
            grantAndroidPermissions(resources.filter { remembered[it] == true }, onDone)
            return
        }

        permissionDialog?.dismiss()
        var answered = false
        fun answer(allowed: List<SiteResource>, remember: Boolean?) {
            if (answered) return
            answered = true
            if (remember != null && !tab.isPrivate) resources.forEach { sitePermissions.set(host, it, remember) }
            grantAndroidPermissions(allowed, onDone)
        }
        val names = resources.joinToString(getString(R.string.perm_and)) { getString(it.label) }
        permissionDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_title)
            .setMessage(getString(R.string.perm_message, host, names))
            .setPositiveButton(R.string.perm_allow) { _, _ -> answer(resources, true) }
            .setNeutralButton(R.string.perm_once) { _, _ -> answer(resources, null) }
            .setNegativeButton(R.string.perm_block) { _, _ -> answer(emptyList(), false) }
            .setOnDismissListener { dialog: DialogInterface ->
                answer(emptyList(), null)
                if (permissionDialog === dialog) permissionDialog = null
            }
            .show()
    }

    private fun grantAndroidPermissions(allowed: List<SiteResource>, onDone: (Set<SiteResource>) -> Unit) {
        if (allowed.isEmpty()) {
            onDone(emptySet())
            return
        }
        val permissions = allowed.flatMap { it.androidPermissions.toList() }.distinct().toTypedArray()
        permissionBroker.ensure(permissions) { granted ->
            val ok = allowed.filter { it.isGranted(granted) }.toSet()
            val missing = allowed.filterNot { it in ok }
            if (missing.isNotEmpty()) showAndroidPermissionDenied(missing)
            onDone(ok)
        }
    }

    private fun showAndroidPermissionDenied(missing: List<SiteResource>) {
        val names = missing.joinToString(getString(R.string.perm_and)) { getString(it.label) }
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.perm_android_denied, names))
            .setPositiveButton(R.string.perm_open_settings) { _, _ ->
                try {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    )
                } catch (e: ActivityNotFoundException) {
                    toast(R.string.external_none)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun isSecureOrigin(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) ||
            host == "localhost" || host == "127.0.0.1" || host == "[::1]"
    }

    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalStateException) {
            // A página já cancelou o pedido.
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
        private const val FLAG_SELECTED = 1L
        private const val FLAG_PINNED = 2L

        fun openUrlIntent(context: Context, url: String, newTab: Boolean): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_URL)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_NEW_TAB, newTab)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
