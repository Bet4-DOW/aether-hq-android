package com.aetherhq.companion

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var activePopupView: WebView? = null
    private val appBaseUrl = "https://ais-dev-4lsdpqgt4whj2d5cyjgg7y-389422631685.europe-west2.run.app"

    private fun cleanChromeUserAgent(rawUa: String): String {
        return rawUa
            .replace("; wv", "")
            .replace(Regex("Version/[0-9.]+\\s*"), "")
            .trim()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 101)

        rootContainer = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#090C12")) }
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#090C12"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = cleanChromeUserAgent(settings.userAgentString)
            settings.cacheMode = if (isOnline()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
            cookieManager.setAcceptThirdPartyCookies(this, true)
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.grant(request.resources)
                }
                override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                    closePopupIfOpen()
                    val popup = WebView(this@MainActivity).apply {
                        setBackgroundColor(Color.parseColor("#090C12"))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(true)
                        settings.userAgentString = cleanChromeUserAgent(settings.userAgentString)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        webChromeClient = object : WebChromeClient() {
                            override fun onCloseWindow(window: WebView?) { closePopupIfOpen() }
                        }
                    }
                    activePopupView = popup
                    rootContainer.addView(popup, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    transport.webView = popup
                    resultMsg.sendToTarget()
                    return true
                }
            }
        }
        rootContainer.addView(webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(rootContainer)
        loadTargetFromIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        stopService(Intent(this, AetherWakeWordForegroundService::class.java))
    }

    override fun onStop() {
        super.onStop()
        val svc = Intent(this, AetherWakeWordForegroundService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
        } catch (_: Exception) {}
    }

    private fun closePopupIfOpen() {
        activePopupView?.let { popup ->
            rootContainer.removeView(popup)
            popup.destroy()
            activePopupView = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (activePopupView != null) { closePopupIfOpen(); return }
        if (webView.canGoBack()) { webView.goBack(); return }
        super.onBackPressed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        loadTargetFromIntent(intent)
    }

    private fun loadTargetFromIntent(intent: Intent?) {
        val voiceTarget = intent?.getStringExtra("voiceTarget")
        val url = if (!voiceTarget.isNullOrBlank()) "$appBaseUrl/?voiceTarget=$voiceTarget" else appBaseUrl
        webView.loadUrl(url)
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
