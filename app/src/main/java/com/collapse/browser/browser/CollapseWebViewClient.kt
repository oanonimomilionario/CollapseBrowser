package com.collapse.browser.browser

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.collapse.browser.apps.LocalApps

class CollapseWebViewClient(
    private val tab: BrowserTab,
    private val callbacks: BrowserCallbacks
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        return when (uri.scheme?.lowercase()) {
            // Navegação web normal (inclui redirecionamentos) fica dentro do WebView.
            "http", "https", "about", "data", "blob", "file" -> false
            // Bloqueia "javascript:" vindo de navegação de nível superior.
            "javascript" -> true
            // Demais esquemas (intent:, mailto:, tel:, market:, apps) vão para outros aplicativos.
            else -> {
                callbacks.onOpenExternal(tab, uri)
                true
            }
        }
    }

    /** Entrega os apps embutidos no APK (ex.: Quadro Infinito). */
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        LocalApps.intercept(view.context, request.url)

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        callbacks.onPageStarted(tab, url)
    }

    override fun onPageFinished(view: WebView, url: String) {
        callbacks.onPageFinished(tab, url)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        callbacks.onUrlChanged(tab, url)
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError
    ) {
        if (request.isForMainFrame) {
            callbacks.onMainFrameError(
                tab,
                error.errorCode,
                error.description?.toString().orEmpty(),
                request.url.toString()
            )
        }
    }

    /**
     * Erros de certificado NUNCA são ignorados: a conexão é sempre cancelada.
     */
    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        callbacks.onSslError(tab, error)
    }

    /** Evita que o app feche quando o processo de renderização do WebView trava. */
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        callbacks.onRendererGone(tab)
        return true
    }
}
