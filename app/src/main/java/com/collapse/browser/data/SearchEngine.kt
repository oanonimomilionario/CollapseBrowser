package com.collapse.browser.data

/** Mecanismos de pesquisa disponíveis. A consulta é anexada (codificada) ao final de [queryUrl]. */
enum class SearchEngine(val id: String, val label: String, val queryUrl: String) {
    GOOGLE("google", "Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("bing", "Bing", "https://www.bing.com/search?q="),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q="),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/do/search?q="),
    ECOSIA("ecosia", "Ecosia", "https://www.ecosia.org/search?q=");

    companion object {
        val DEFAULT = GOOGLE
        fun fromId(id: String?): SearchEngine = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
