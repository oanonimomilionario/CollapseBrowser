package com.collapse.browser.util

import android.content.Context
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import androidx.annotation.StringRes

/** Executa [action] quando o usuário confirma o texto (tecla Ir/Enter). */
fun EditText.onSubmit(action: (String) -> Unit) {
    setOnEditorActionListener { view, actionId, event ->
        val isEnter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER &&
            event.action == KeyEvent.ACTION_DOWN
        if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH ||
            actionId == EditorInfo.IME_ACTION_DONE || isEnter
        ) {
            action(view.text?.toString().orEmpty())
            true
        } else {
            false
        }
    }
}

fun Context.toast(@StringRes res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

fun Context.toast(text: CharSequence) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
