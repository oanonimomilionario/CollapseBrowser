package com.collapse.browser.browser

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.collapse.browser.data.SettingsStore

/** Configuração central e segura de cada WebView. */
object WebViewConfigurator {

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(webView: WebView, tab: BrowserTab, settings: SettingsStore, callbacks: BrowserCallbacks) {
        webView.settings.apply {
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            mediaPlaybackRequiresUserGesture = true
            // Localização só chega ao site depois que o usuário permitir (ver MainActivity).
            setGeolocationEnabled(true)
            // Segurança
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            // Remove o marcador "; wv" para que os sites entreguem a versão completa de navegador.
            userAgentString = userAgentString.replace("; wv", "")
            if (tab.isPrivate) cacheMode = WebSettings.LOAD_NO_CACHE
        }

        CookieManager.getInstance().setAcceptCookie(true)
        applyUserSettings(webView, settings)

        webView.webViewClient = CollapseWebViewClient(tab, callbacks)
        webView.webChromeClient = CollapseChromeClient(tab, callbacks)
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            callbacks.onDownloadRequested(tab, url, userAgent, contentDisposition, mimeType, contentLength)
        }
        webView.setOnLongClickListener { callbacks.onLongPress(tab) }
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
    }

    /** Reaplica as preferências que o usuário pode mudar na tela de Configurações. */
    @SuppressLint("SetJavaScriptEnabled")
    fun applyUserSettings(webView: WebView, settings: SettingsStore) {
        webView.settings.javaScriptEnabled = settings.javascriptEnabled
        CookieManager.getInstance()
            .setAcceptThirdPartyCookies(webView, !settings.blockThirdPartyCookies)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, settings.darkenPages)
        }
    }
}
