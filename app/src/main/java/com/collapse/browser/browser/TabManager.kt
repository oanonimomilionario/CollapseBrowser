package com.collapse.browser.browser

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import com.collapse.browser.data.SettingsStore

/** Gerencia a lista de abas abertas e seus WebViews. */
class TabManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val callbacks: BrowserCallbacks
) {
    val tabs = mutableListOf<BrowserTab>()
    var currentIndex: Int = -1
        private set

    private var nextId = 1L

    val current: BrowserTab? get() = tabs.getOrNull(currentIndex)
    val count: Int get() = tabs.size

    fun newTab(isPrivate: Boolean, url: String? = null, select: Boolean = true): BrowserTab {
        val tab = BrowserTab(nextId++, isPrivate)
        tab.webView = createWebView(tab)
        // A nova aba entra logo após a aba atual (mas nunca no meio das fixadas)
        val afterCurrent = if (currentIndex in tabs.indices) currentIndex + 1 else tabs.size
        val insertAt = maxOf(afterCurrent, pinnedCount())
        tabs.add(insertAt, tab)
        if (select || currentIndex < 0) currentIndex = insertAt
        else if (insertAt <= currentIndex) currentIndex++
        if (url != null) {
            tab.showingHome = false
            tab.webView.loadUrl(url)
        }
        return tab
    }

    /** Cria uma aba que só carrega sua URL quando for selecionada (restauração de sessão). */
    fun newDeferredTab(url: String, title: String, pinned: Boolean = false): BrowserTab {
        val tab = BrowserTab(nextId++, false)
        tab.pinned = pinned
        tab.webView = createWebView(tab)
        tab.pendingUrl = url
        tab.url = url
        tab.title = title
        tab.showingHome = false
        tabs.add(tab)
        if (currentIndex < 0) currentIndex = 0
        return tab
    }

    fun select(index: Int) {
        if (index !in tabs.indices) return
        currentIndex = index
        loadPendingIfNeeded(tabs[index])
    }

    fun select(tab: BrowserTab) = select(tabs.indexOf(tab))

    fun loadPendingIfNeeded(tab: BrowserTab) {
        val pending = tab.pendingUrl ?: return
        tab.pendingUrl = null
        tab.webView.loadUrl(pending)
    }

    /** Fecha a aba. Retorna false se não restaram abas. */
    fun close(tab: BrowserTab): Boolean {
        val index = tabs.indexOf(tab)
        if (index < 0) return tabs.isNotEmpty()
        tabs.removeAt(index)
        destroyWebView(tab.webView, tab.isPrivate)
        currentIndex = when {
            tabs.isEmpty() -> -1
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> index.coerceAtMost(tabs.lastIndex)
            else -> currentIndex
        }
        current?.let { loadPendingIfNeeded(it) }
        return tabs.isNotEmpty()
    }

    /** Fecha todas as abas que não estão fixadas. Retorna false se não restou nenhuma. */
    fun closeUnpinned(): Boolean {
        val keep = current?.takeIf { it.pinned }
        tabs.filter { !it.pinned }.forEach { destroyWebView(it.webView, it.isPrivate) }
        tabs.removeAll { !it.pinned }
        currentIndex = when {
            tabs.isEmpty() -> -1
            keep != null -> tabs.indexOf(keep)
            else -> 0
        }
        current?.let { loadPendingIfNeeded(it) }
        return tabs.isNotEmpty()
    }

    /** Move uma aba de posição (arrastar e soltar), mantendo a aba atual selecionada. */
    fun move(from: Int, to: Int) {
        if (from !in tabs.indices || to !in tabs.indices || from == to) return
        val selected = current
        val tab = tabs.removeAt(from)
        tabs.add(to, tab)
        currentIndex = tabs.indexOf(selected)
    }

    /** Fixa/desafixa: a aba vai para o fim do grupo das fixadas. */
    fun setPinned(tab: BrowserTab, pinned: Boolean) {
        if (tab !in tabs) return
        val selected = current
        tabs.remove(tab)
        tab.pinned = pinned
        tabs.add(pinnedCount(), tab)
        currentIndex = tabs.indexOf(selected)
    }

    fun pinnedCount(): Int = tabs.count { it.pinned }

    fun closeAll() {
        tabs.forEach { destroyWebView(it.webView, it.isPrivate) }
        tabs.clear()
        currentIndex = -1
    }

    /** Recria o WebView de uma aba cujo processo de renderização parou. */
    fun recreateWebView(tab: BrowserTab) {
        destroyWebView(tab.webView, tab.isPrivate)
        tab.webView = createWebView(tab)
        tab.error = null
        if (tab.url.isNotEmpty() && UrlResolver.isHttpUrl(tab.url)) {
            tab.webView.loadUrl(tab.url)
        }
    }

    fun applySettingsToAll() {
        tabs.forEach { WebViewConfigurator.applyUserSettings(it.webView, settings) }
    }

    fun clearAllWebHistory() {
        tabs.forEach { it.webView.clearHistory() }
    }

    fun pauseAll() = tabs.forEach { it.webView.onPause() }
    fun resumeAll() = tabs.forEach { it.webView.onResume() }

    fun destroy() = closeAll()

    private fun createWebView(tab: BrowserTab): WebView =
        WebView(context).also { WebViewConfigurator.configure(it, tab, settings, callbacks) }

    private fun destroyWebView(webView: WebView, isPrivate: Boolean) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        if (isPrivate) {
            webView.clearHistory()
            webView.clearFormData()
        }
        webView.destroy()
    }
}
