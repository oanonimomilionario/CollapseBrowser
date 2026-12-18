package com.collapse.browser.ui

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import com.collapse.browser.R
import com.collapse.browser.apps.WebApp
import com.collapse.browser.apps.WebAppRegistry
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.databinding.ActivityListBinding
import com.collapse.browser.util.toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * "Meus apps": área para as aplicações web próprias do usuário.
 * Cada app é um atalho organizado que abre em uma aba normal do navegador.
 */
class AppsActivity : BaseActivity() {

    private lateinit var binding: ActivityListBinding
    private lateinit var registry: WebAppRegistry

    private val adapter = RowAdapter(
        onClick = { item -> find(item.key)?.let { openInBrowser(it.url) } },
        onLongClick = { item -> find(item.key)?.let { showOptions(it) } },
        onAction = { item -> find(item.key)?.let { confirmRemove(it) } }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)

        registry = WebAppRegistry(this)
        setupHeader(binding.header, getString(R.string.apps_title))
        binding.header.headerAction.visibility = View.VISIBLE
        binding.header.headerAction.setText(R.string.apps_add)
        binding.header.headerAction.setOnClickListener {
            Dialogs.nameAndUrl(this, R.string.apps_add_title) { name, url ->
                registry.add(name, url)
                refresh()
            }
        }
        binding.emptyText.setText(R.string.apps_empty)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        refresh()
    }

    private fun find(id: String): WebApp? = registry.all().firstOrNull { it.id == id }

    private fun refresh() {
        val apps = registry.all()
        adapter.submit(apps.map {
            RowItem(
                key = it.id,
                title = it.name,
                subtitle = if (it.builtIn) "${getString(R.string.apps_builtin)} · ${it.url}" else it.url,
                avatar = UrlResolver.avatarLetter(it.name, it.url),
                showAction = !it.builtIn,
                accent = it.builtIn
            )
        })
        binding.emptyText.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showOptions(app: WebApp) {
        if (app.builtIn) {
            toast(R.string.apps_builtin_locked)
            return
        }
        val options = arrayOf(getString(R.string.open), getString(R.string.edit), getString(R.string.remove))
        MaterialAlertDialogBuilder(this)
            .setTitle(app.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openInBrowser(app.url)
                    1 -> Dialogs.nameAndUrl(
                        this, R.string.edit, initialName = app.name, initialUrl = app.url
                    ) { name, url ->
                        registry.update(app.copy(name = name, url = url))
                        refresh()
                    }
                    2 -> confirmRemove(app)
                }
            }
            .show()
    }

    private fun confirmRemove(app: WebApp) {
        if (app.builtIn) {
            toast(R.string.apps_builtin_locked)
            return
        }
        Dialogs.confirm(this, app.name, positive = R.string.remove, title = getString(R.string.remove)) {
            registry.remove(app.id)
            refresh()
        }
    }
}
