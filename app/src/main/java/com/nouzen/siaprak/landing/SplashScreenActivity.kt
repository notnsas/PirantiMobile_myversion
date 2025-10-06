package com.nouzen.siaprak.landing

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import com.nouzen.siaprak.databinding.ActivitySplashScreenBinding

class SplashScreenActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySplashScreenBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Persiapan animasi
        prepareInitialState()

        // Jalankan animasi utama
        startSplashAnimation()
    }

    private fun prepareInitialState() {
        // Atur tampilan awal dengan skala dan opacity
        binding.logoSmk.apply {
            scaleX = 0.7f
            scaleY = 0.7f
            alpha = 0f
            translationY = 100f
        }

        binding.appTitle.apply {
            alpha = 0f
            translationY = 50f
        }

        binding.appSubtitle.apply {
            alpha = 0f
            translationY = 50f
        }
    }

    private fun startSplashAnimation() {
        // Animator untuk logo
        val logoScaleXAnimator = ObjectAnimator.ofFloat(
            binding.logoSmk,
            View.SCALE_X,
            0.7f, 1f
        ).apply {
            duration = 800
            interpolator = DecelerateInterpolator(1.5f)
        }

        val logoScaleYAnimator = ObjectAnimator.ofFloat(
            binding.logoSmk,
            View.SCALE_Y,
            0.7f, 1f
        ).apply {
            duration = 800
            interpolator = DecelerateInterpolator(1.5f)
        }

        val logoFadeAnimator = ObjectAnimator.ofFloat(
            binding.logoSmk,
            View.ALPHA,
            0f, 1f
        ).apply {
            duration = 600
        }

        val logoTranslationAnimator = ObjectAnimator.ofFloat(
            binding.logoSmk,
            View.TRANSLATION_Y,
            100f, 0f
        ).apply {
            duration = 800
            interpolator = DecelerateInterpolator(1.2f)
        }

        // Animator untuk judul
        val titleFadeAnimator = ObjectAnimator.ofFloat(
            binding.appTitle,
            View.ALPHA,
            0f, 1f
        ).apply {
            duration = 500
            startDelay = 400
        }

        val titleTranslationAnimator = ObjectAnimator.ofFloat(
            binding.appTitle,
            View.TRANSLATION_Y,
            50f, 0f
        ).apply {
            duration = 600
            startDelay = 400
            interpolator = DecelerateInterpolator(1.2f)
        }

        // Animator untuk subjudul
        val subtitleFadeAnimator = ObjectAnimator.ofFloat(
            binding.appSubtitle,
            View.ALPHA,
            0f, 1f
        ).apply {
            duration = 500
            startDelay = 600
        }

        val subtitleTranslationAnimator = ObjectAnimator.ofFloat(
            binding.appSubtitle,
            View.TRANSLATION_Y,
            50f, 0f
        ).apply {
            duration = 600
            startDelay = 600
            interpolator = DecelerateInterpolator(1.2f)
        }

        // Gabungkan semua animator
        val animatorSet = AnimatorSet().apply {
            playTogether(
                logoScaleXAnimator,
                logoScaleYAnimator,
                logoFadeAnimator,
                logoTranslationAnimator,
                titleFadeAnimator,
                titleTranslationAnimator,
                subtitleFadeAnimator,
                subtitleTranslationAnimator
            )
        }

        // Jalankan animasi
        animatorSet.start()

        // Perpindahan ke activity selanjutnya
        animatorSet.doOnEnd {
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()

            // Animasi transisi antar activity
            overridePendingTransition(
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
        }
    }
}