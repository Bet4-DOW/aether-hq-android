package com.aetherhq.companion

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

/**
 * Full Standalone Android App & Optional Home Launcher for Aether HQ:
 * - Automatically serves full offline cache when there is NO internet (LOAD_CACHE_ELSE_NETWORK)
 * - Starts 24/7 Lock-Screen Wake Word Foreground Service on launch
 * - Instant live updates whenever Aether HQ is updated online
 */
class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private val appBaseUrl = "https://ais-dev-4lsdpqgt4whj2d5cyjgg7y-389422631685.europe-west2.run.app"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS),
            101
        )

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = if (isOnline()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.grant(request.resources)
                }
            }
        }
        setContentView(webView)
        loadTargetFromIntent(intent)

        val svc = Intent(this, AetherWakeWordForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svc)
        } else {
            startService(svc)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        loadTargetFromIntent(intent)
    }

    private fun loadTargetFromIntent(intent: Intent?) {
        val voiceTarget = intent?.getStringExtra("voiceTarget")
        val url = if (!voiceTarget.isNullOrBlank()) {
            "$appBaseUrl/?voiceTarget=$voiceTarget"
        } else {
            appBaseUrl
        }
        webView.loadUrl(url)
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
