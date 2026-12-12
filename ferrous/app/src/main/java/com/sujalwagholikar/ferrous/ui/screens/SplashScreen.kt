package com.sujalwagholikar.ferrous.ui.screens

import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * Plays app/assets/feanimation.svg for exactly one loop (the SVG's own
 * CSS animation is 4.6s, `infinite` in the source file — we load it in
 * a transparent WebView, which is the simplest way to get full CSS
 * keyframe-animation fidelity out of a hand-authored SVG+CSS asset
 * without reimplementing its ~10 keyframe blocks as Compose animations).
 *
 * After SPLASH_DURATION_MS we navigate on regardless of the WebView's
 * own loop count — the SVG loops forever by design (`infinite`), so the
 * app, not the asset, decides when the splash moment ends.
 */
private const val SPLASH_DURATION_MS = 2_400L // first ~half-loop: F-reveal through "Ferrous" wordmark settle

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(SPLASH_DURATION_MS)
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        propagateMinConstraints = true,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#111215"))
                    settings.javaScriptEnabled = false // static CSS animation only, no JS needed
                    loadUrl("file:///android_asset/feanimation.svg")
                }
            },
        )
    }
}
