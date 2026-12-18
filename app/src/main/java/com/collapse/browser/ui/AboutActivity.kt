package com.collapse.browser.ui

import android.graphics.Paint
import android.os.Bundle
import com.collapse.browser.BuildConfig
import com.collapse.browser.R
import com.collapse.browser.databinding.ActivityAboutBinding

/** Sobre: página em reforma, sempre preta, com barra carregando sem parar. */
class AboutActivity : BaseActivity() {

    override val alwaysDarkBars: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)

        binding.aboutBack.setOnClickListener { finish() }
        binding.aboutLink.paintFlags = binding.aboutLink.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        binding.aboutLink.setOnClickListener {
            openInBrowser(getString(R.string.about_site_url), newTab = true)
        }
        binding.aboutVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
    }
}
