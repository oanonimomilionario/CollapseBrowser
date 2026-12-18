package com.collapse.browser.browser

import android.graphics.Bitmap
import android.webkit.WebView

data class TabError(val title: String, val message: String, val failingUrl: String)

/** Estado de uma aba. Cada aba possui seu próprio WebView (e seu próprio histórico de navegação). */
class BrowserTab(val id: Long, val isPrivate: Boolean) {
    lateinit var webView: WebView

    var title: String = ""
    var url: String = ""
    var progress: Int = 100
    var isLoading: Boolean = false

    /** true quando a aba mostra a tela inicial do navegador em vez do WebView. */
    var showingHome: Boolean = true

    /** true quando o usuário abriu a tela inicial "por cima" de uma página (Voltar retorna à página). */
    var homeOverPage: Boolean = false

    /** Erro de carregamento do frame principal (exibido no lugar da página). */
    var error: TabError? = null

    /** Abas fixadas ficam no começo da lista e não fecham com "Fechar todas". */
    var pinned: Boolean = false

    /** Prévia da página para a tela de abas (capturada ao sair da aba). */
    var thumbnail: Bitmap? = null

    /** URL restaurada da sessão anterior, carregada só quando a aba for aberta (economiza memória). */
    var pendingUrl: String? = null

    val hasPage: Boolean get() = url.isNotEmpty() || pendingUrl != null
}
