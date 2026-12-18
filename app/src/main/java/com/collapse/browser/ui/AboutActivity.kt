package com.collapse.browser.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.animation.DecelerateInterpolator
import androidx.webkit.WebViewCompat
import com.collapse.browser.BuildConfig
import com.collapse.browser.R
import com.collapse.browser.databinding.ActivityAboutBinding

class AboutActivity : BaseActivity() {

    private var collapse: ValueAnimator? = null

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

        // O planetinha aparece inteiro e colapsa logo depois; tocar repete a animação.
        val planet = binding.aboutPlanet
        fun play() {
            collapse?.cancel()
            planet.explosion = 0f
            collapse = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = 700
                duration = 900
                interpolator = DecelerateInterpolator(1.4f)
                addUpdateListener {
                    val v = it.animatedValue as Float
                    planet.explosion = v
                    planet.shockwave = (v * 1.25f).coerceAtMost(1f)
                }
                start()
            }
        }
        planet.setOnClickListener { play() }
        play()
    }

    override fun onDestroy() {
        collapse?.cancel()
        super.onDestroy()
    }
}
