package com.collapse.browser.ui

import android.os.Bundle
import androidx.webkit.WebViewCompat
import com.collapse.browser.BuildConfig
import com.collapse.browser.R
import com.collapse.browser.databinding.ActivityAboutBinding

class AboutActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemInsets(binding.root)
        setupHeader(binding.header, getString(R.string.about_title))

        binding.aboutVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        val engineVersion = WebViewCompat.getCurrentWebViewPackage(this)?.versionName
            ?: getString(R.string.about_engine_unknown)
        binding.aboutEngine.text = getString(R.string.about_engine, engineVersion)
    }
}
