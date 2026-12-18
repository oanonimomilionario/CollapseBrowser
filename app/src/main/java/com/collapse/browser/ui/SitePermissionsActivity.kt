package com.collapse.browser.ui

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import com.collapse.browser.R
import com.collapse.browser.browser.UrlResolver
import com.collapse.browser.data.SitePermissionStore
import com.collapse.browser.databinding.ActivityListBinding
import com.collapse.browser.util.toast

/** Lista os sites que pediram câmera, microfone ou localização, e o que foi decidido. */
class SitePermissionsActivity : BaseActivity() {

    private lateinit var binding: ActivityListBinding
    private lateinit var store: SitePermissionStore

    private val adapter = RowAdapter(
        onClick = { forget(it.key) },
        onAction = { forget(it.key) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)
        store = SitePermissionStore(this)

        setupHeader(binding.header, getString(R.string.site_permissions_title))
        binding.header.headerAction.visibility = View.VISIBLE
        binding.header.headerAction.setText(R.string.site_permissions_clear_all)
        binding.header.headerAction.setOnClickListener {
            Dialogs.confirm(this, getString(R.string.site_permissions_clear_confirm)) {
                store.clearAll()
                refresh()
            }
        }
        binding.emptyText.setText(R.string.site_permissions_empty)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        refresh()
    }

    private fun refresh() {
        val sites = store.all()
        adapter.submit(sites.map { (host, decisions) ->
            RowItem(
                key = host,
                title = host,
                subtitle = decisions.entries.joinToString(" · ") { (resource, allowed) ->
                    val name = getString(resource.label).replaceFirstChar { it.uppercase() }
                    getString(
                        if (allowed) R.string.site_permission_allowed else R.string.site_permission_blocked,
                        name
                    )
                },
                avatar = UrlResolver.avatarLetter(host, "https://$host"),
                showAction = true,
                accent = decisions.values.any { it }
            )
        })
        binding.emptyText.visibility = if (sites.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun forget(host: String) {
        store.clear(host)
        toast(getString(R.string.site_permission_reset, host))
        refresh()
    }
}
