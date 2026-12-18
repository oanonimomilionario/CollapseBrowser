package com.collapse.browser.ui

import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.collapse.browser.databinding.ViewHeaderBinding

/** Base de todas as telas: barras do sistema pretas e tratamento de recortes/teclado (edge-to-edge). */
abstract class BaseActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Ícones das barras do sistema claros ou escuros conforme o tema do celular.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
    }

    /** Aplica as margens das barras do sistema e do teclado como padding da view. */
    protected fun applySystemInsets(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }
    }

    protected fun setupHeader(header: ViewHeaderBinding, title: CharSequence) {
        header.headerTitle.text = title
        header.headerBack.setOnClickListener { finish() }
    }

    /** Abre uma URL na tela principal do navegador (aba atual). */
    protected fun openInBrowser(url: String, newTab: Boolean = false) {
        startActivity(MainActivity.openUrlIntent(this, url, newTab))
        finish()
    }
}
