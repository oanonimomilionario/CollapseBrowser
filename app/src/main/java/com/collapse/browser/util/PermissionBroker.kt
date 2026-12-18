package com.collapse.browser.util

import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Pede permissões do Android em tempo de execução e devolve quais ficaram concedidas.
 * Deve ser criado durante a construção da Activity (antes de onStart).
 */
class PermissionBroker(private val activity: ComponentActivity) {

    private var pending: ((Set<String>) -> Unit)? = null
    private var pendingPermissions: Array<String> = emptyArray()

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val callback = pending
        val asked = pendingPermissions
        pending = null
        pendingPermissions = emptyArray()
        callback?.invoke(grantedOf(asked))
    }

    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    /** Garante as permissões; [onResult] recebe o conjunto das que estão concedidas no fim. */
    fun ensure(permissions: Array<String>, onResult: (Set<String>) -> Unit) {
        val missing = permissions.filterNot { isGranted(it) }
        if (missing.isEmpty() || pending != null) {
            onResult(grantedOf(permissions))
            return
        }
        pending = onResult
        pendingPermissions = permissions
        launcher.launch(missing.toTypedArray())
    }

    private fun grantedOf(permissions: Array<String>): Set<String> =
        permissions.filter { isGranted(it) }.toSet()
}
