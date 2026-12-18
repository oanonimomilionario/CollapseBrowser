package com.collapse.browser.browser

import android.net.Uri
import com.collapse.browser.data.SearchEngine
import java.net.URLEncoder

/** Converte o que o usuário digitou em uma URL carregável (endereço ou pesquisa). */
object UrlResolver {

    const val INTERNAL_SCHEME = "collapse"

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val hostRegex = Regex(
        "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|\\[[0-9a-fA-F:]+]|([a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,63})(:\\d{1,5})?([/?#].*)?$"
    )
    private val localHostRegex = Regex(
        "^(localhost|127\\.\\d+\\.\\d+\\.\\d+|10\\.\\d+\\.\\d+\\.\\d+|192\\.168\\.\\d+\\.\\d+|172\\.(1[6-9]|2\\d|3[01])\\.\\d+\\.\\d+)([:/?#].*)?$"
    )

    /** Resultado da interpretação da barra de endereço. */
    sealed class Target {
        data class Load(val url: String) : Target()
        data class Internal(val route: String) : Target()
        object None : Target()
    }

    fun resolve(input: String, engine: SearchEngine): Target {
        val text = input.trim()
        if (text.isEmpty()) return Target.None

        if (text.startsWith("$INTERNAL_SCHEME://", ignoreCase = true)) {
            return Target.Internal(text.substringAfter("://").trimEnd('/').lowercase())
        }
        if (text.equals("about:blank", ignoreCase = true)) return Target.Load("about:blank")

        if (!text.contains(' ')) {
            // Já tem esquema http(s)://
            val lower = text.lowercase()
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return Target.Load(text)
            }
            // Parece um endereço (dominio.com, localhost:3000, 192.168.0.10)
            if (hostRegex.matches(text)) {
                val scheme = if (localHostRegex.matches(lower)) "http" else "https"
                return Target.Load("$scheme://$text")
            }
            // Outros esquemas conhecidos (mailto:, tel:, intent:) — deixados para o tratamento de links externos
            if (schemeRegex.containsMatchIn(text) && !lower.startsWith("javascript:") &&
                (lower.startsWith("mailto:") || lower.startsWith("tel:") || lower.startsWith("intent:"))
            ) {
                return Target.Load(text)
            }
        }
        return Target.Load(searchUrl(text, engine))
    }

    fun searchUrl(query: String, engine: SearchEngine): String =
        engine.queryUrl + URLEncoder.encode(query, "UTF-8")

    /** Valida/normaliza um endereço digitado em formulários (atalhos, apps, página inicial). */
    fun normalizeAddress(input: String): String? {
        val text = input.trim()
        if (text.isEmpty() || text.contains(' ')) return null
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return if (Uri.parse(text).host.isNullOrEmpty()) null else text
        }
        if (hostRegex.matches(text)) {
            val scheme = if (localHostRegex.matches(lower)) "http" else "https"
            return "$scheme://$text"
        }
        return null
    }

    fun hostOf(url: String): String =
        (Uri.parse(url).host ?: url).removePrefix("www.")

    /** Letra usada como "ícone" de sites e apps. */
    fun avatarLetter(title: String, url: String): String {
        val source = title.trim().ifEmpty { hostOf(url) }
        return source.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
    }

    fun isHttpUrl(url: String?): Boolean =
        url != null && (url.startsWith("http://", true) || url.startsWith("https://", true))
}
