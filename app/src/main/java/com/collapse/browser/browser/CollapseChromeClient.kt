package com.collapse.browser.browser

import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

class CollapseChromeClient(
    private val tab: BrowserTab,
    private val callbacks: BrowserCallbacks
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        callbacks.onProgressChanged(tab, newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        callbacks.onTitleChanged(tab, title.orEmpty())
    }

    /** Links com target="_blank" e window.open() iniciados pelo usuário abrem em nova aba. */
    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message
    ): Boolean {
        if (!isUserGesture) return false // bloqueia pop-ups automáticos
        return callbacks.onCreateWindow(tab, resultMsg)
    }

    override fun onCloseWindow(window: WebView) {
        callbacks.onCloseWindow(tab)
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams
    ): Boolean = callbacks.onShowFileChooser(filePathCallback, fileChooserParams)

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        callbacks.onShowCustomView(view, callback)
    }

    override fun onHideCustomView() {
        callbacks.onHideCustomView()
    }

    /** Câmera e microfone: a interface pergunta ao usuário antes de liberar para o site. */
    override fun onPermissionRequest(request: PermissionRequest) {
        callbacks.onPermissionRequest(tab, request)
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest) {
        callbacks.onPermissionRequestCanceled(request)
    }

    /** Localização: também passa pela pergunta ao usuário. */
    override fun onGeolocationPermissionsShowPrompt(
        origin: String,
        callback: GeolocationPermissions.Callback
    ) {
        callbacks.onGeolocationPrompt(tab, origin, callback)
    }

    override fun onGeolocationPermissionsHidePrompt() {
        callbacks.onGeolocationPromptHidden()
    }
}
