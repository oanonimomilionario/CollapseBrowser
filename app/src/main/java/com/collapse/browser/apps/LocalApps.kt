package com.collapse.browser.apps

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader

/**
 * Serve as aplicações embutidas no APK (pasta assets/) por um endereço https seguro:
 * https://appassets.androidplatform.net/assets/...
 *
 * Assim elas funcionam como sites normais (armazenamento local, câmera, envio de
 * arquivos), sem precisar liberar o acesso a arquivos no WebView.
 */
object LocalApps {

    const val HOST = WebViewAssetLoader.DEFAULT_DOMAIN

    @Volatile
    private var loader: WebViewAssetLoader? = null

    private fun loader(context: Context): WebViewAssetLoader =
        loader ?: synchronized(this) {
            loader ?: WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context.applicationContext))
                .build()
                .also { loader = it }
        }

    fun intercept(context: Context, url: Uri): WebResourceResponse? =
        if (url.host == HOST) loader(context).shouldInterceptRequest(url) else null

    fun isLocalApp(url: String): Boolean = Uri.parse(url).host == HOST
}
