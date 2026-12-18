package com.collapse.browser.browser

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import com.collapse.browser.data.DownloadsStore

/** Inicia downloads pelo DownloadManager do Android (salvos na pasta pública Downloads). */
object DownloadHelper {

    data class Request(
        val url: String,
        val userAgent: String,
        val contentDisposition: String?,
        val mimeType: String?,
        val contentLength: Long,
        val isPrivate: Boolean
    ) {
        val fileName: String get() = URLUtil.guessFileName(url, contentDisposition, mimeType)
    }

    fun isSupported(url: String): Boolean = UrlResolver.isHttpUrl(url)

    /** Retorna o ID do download, ou null em caso de falha. */
    fun enqueue(context: Context, request: Request): Long? {
        if (!isSupported(request.url)) return null
        return try {
            val uri = Uri.parse(request.url)
            val dmRequest = DownloadManager.Request(uri).apply {
                request.mimeType?.takeIf { it.isNotBlank() }?.let { setMimeType(it) }
                // Envia os cookies da sessão para downloads que exigem login
                CookieManager.getInstance().getCookie(request.url)?.let { addRequestHeader("Cookie", it) }
                addRequestHeader("User-Agent", request.userAgent)
                setTitle(request.fileName)
                setDescription(uri.host ?: "")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, request.fileName)
            }
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(dmRequest)
            DownloadsStore(context).add(id)
            id
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalStateException) {
            null
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return ""
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return if (unit == 0) "$bytes B" else String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
    }
}
