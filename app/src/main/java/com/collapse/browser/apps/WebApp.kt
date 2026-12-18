package com.collapse.browser.apps

/**
 * Uma aplicação web própria registrada no navegador (ex.: Quadro Infinito).
 *
 * As aplicações abrem como abas normais do navegador, portanto têm acesso a
 * tudo o que um site comum tem (JavaScript, armazenamento local, cookies),
 * sem limitar a navegação pela internet.
 *
 * @param id identificador estável
 * @param name nome exibido
 * @param url endereço de entrada (https://, ou http:// para servidores locais/de desenvolvimento)
 * @param description texto opcional
 * @param builtIn true quando vem de assets/webapps.json (empacotado no APK)
 */
data class WebApp(
    val id: String,
    val name: String,
    val url: String,
    val description: String = "",
    val builtIn: Boolean = false
)
