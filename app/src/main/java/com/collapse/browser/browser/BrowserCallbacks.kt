package com.collapse.browser.browser

import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient

/** Eventos do motor de navegação que a interface precisa tratar. */
interface BrowserCallbacks {
    fun onPageStarted(tab: BrowserTab, url: String)
    fun onPageFinished(tab: BrowserTab, url: String)
    fun onUrlChanged(tab: BrowserTab, url: String)
    fun onProgressChanged(tab: BrowserTab, progress: Int)
    fun onTitleChanged(tab: BrowserTab, title: String)
    fun onMainFrameError(tab: BrowserTab, errorCode: Int, description: String, url: String)
    fun onSslError(tab: BrowserTab, error: SslError)
    fun onRendererGone(tab: BrowserTab)
    fun onOpenExternal(tab: BrowserTab, uri: Uri)
    fun onCreateWindow(tab: BrowserTab, resultMsg: Message): Boolean
    fun onCloseWindow(tab: BrowserTab)
    fun onShowFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean
    fun onPermissionRequest(tab: BrowserTab, request: PermissionRequest)
    fun onPermissionRequestCanceled(request: PermissionRequest)
    fun onGeolocationPrompt(tab: BrowserTab, origin: String, callback: GeolocationPermissions.Callback)
    fun onGeolocationPromptHidden()
    /** Toque longo na página (fotos e links). Retorna true se tratou. */
    fun onLongPress(tab: BrowserTab): Boolean
    fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onHideCustomView()
    fun onDownloadRequested(
        tab: BrowserTab,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    )
}
