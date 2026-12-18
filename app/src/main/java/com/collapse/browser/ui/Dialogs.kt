package com.collapse.browser.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.StringRes
import com.collapse.browser.R
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.databinding.DialogTwoFieldsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object Dialogs {

    /**
     * Diálogo com campos Nome + URL. A URL é validada e normalizada
     * (ex.: "exemplo.com" vira "https://exemplo.com"). O diálogo só fecha com dados válidos.
     */
    fun nameAndUrl(
        context: Context,
        @StringRes title: Int,
        initialName: String = "",
        initialUrl: String = "",
        showName: Boolean = true,
        allowEmptyUrl: Boolean = false,
        onSave: (name: String, url: String) -> Unit
    ) {
        val binding = DialogTwoFieldsBinding.inflate(LayoutInflater.from(context))
        binding.nameInput.setText(initialName)
        binding.urlInput.setText(initialUrl)
        binding.nameLayout.visibility = if (showName) View.VISIBLE else View.GONE

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(binding.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = binding.nameInput.text?.toString()?.trim().orEmpty()
                val rawUrl = binding.urlInput.text?.toString()?.trim().orEmpty()
                binding.nameLayout.error = null
                binding.urlLayout.error = null

                if (allowEmptyUrl && rawUrl.isEmpty()) {
                    onSave(name, "")
                    dialog.dismiss()
                    return@setOnClickListener
                }
                val url = UrlResolver.normalizeAddress(rawUrl)
                when {
                    showName && name.isEmpty() -> binding.nameLayout.error = context.getString(R.string.name_required)
                    url == null -> binding.urlLayout.error = context.getString(R.string.invalid_url)
                    else -> {
                        onSave(name, url)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    fun confirm(
        context: Context,
        message: CharSequence,
        @StringRes positive: Int = R.string.confirm,
        title: CharSequence? = null,
        onConfirm: () -> Unit
    ) {
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
