package com.custom.nyctvlauncher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var webView: WebView

    // خريطة أسماء حزم (Package Names) التطبيقات الشائعة على Android TV
    private val appPackages = mapOf(
        "youtube" to "com.google.android.youtube.tv",
        "netflix" to "com.netflix.ninja",
        "shahid" to "net.mbc.shahidTV",
        "disney" to "com.disney.disneyplus",
        "prime" to "com.amazon.amazonvideo.livingroom",
        "spotify" to "com.spotify.tv.android"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        // إعدادات الـ WebView لعرض الواجهة بأعلى سرعة ودقة ومنع التكبير (Zoom)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            textZoom = 100
        }
        webView.setInitialScale(0)
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()

        // ربط الجسر البرمجي مع الجافاسكربت باسم AndroidBridge
        webView.addJavascriptInterface(TvBridge(), "AndroidBridge")

        // تحميل ملف الواجهة من مجلد assets
        webView.loadUrl("file:///android_asset/android_tv_launcher.html")
    }

    // منع زر الرجوع من إغلاق اللانشر
    override fun onBackPressed() {
        // اتركها فارغة لأن هذا هو النظام/الواجهة الرئيسية
    }

    // الجسر البرمجي الذي يستدعيه ملف HTML
    inner class TvBridge {

        @JavascriptInterface
        fun openApp(appId: String) {
            runOnUiThread {
                if (appId == "settings") {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                    return@runOnUiThread
                }

                val pkg = appPackages[appId]
                if (pkg != null) {
                    val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                        ?: packageManager.getLaunchIntentForPackage(pkg)
                    if (intent != null) {
                        startActivity(intent)
                    } else {
                        Toast.makeText(this@MainActivity, "التطبيق غير مثبت على الشاشة", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        @JavascriptInterface
        fun openBrowser() {
            runOnUiThread {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "لم يتم العثور على متصفح", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun switchHdmi(hdmiId: String) {
            runOnUiThread {
                try {
                    val tvInputManager = getSystemService(TV_INPUT_SERVICE) as TvInputManager
                    val hdmiNumber = when (hdmiId) {
                        "hdmi1" -> "1"
                        "hdmi2" -> "2"
                        "hdmi3" -> "3"
                        else -> "1"
                    }

                    // البحث الدقيق عن رقم المدخل (1 أو 2 أو 3) لتجنب لخبطة ترتيب التلفزيون
                    val allInputs = tvInputManager.tvInputList
                    val exactMatch = allInputs.firstOrNull { input ->
                        val label = input.loadLabel(this@MainActivity).toString()
                        val id = input.id
                        (label.contains("HDMI", ignoreCase = true) && label.contains(hdmiNumber)) ||
                        (id.contains("HDMI", ignoreCase = true) && id.contains(hdmiNumber))
                    }

                    val targetInput = exactMatch ?: run {
                        val hdmiInputs = allInputs.filter {
                            it.id.contains("HDMI", ignoreCase = true) ||
                            it.loadLabel(this@MainActivity).toString().contains("HDMI", ignoreCase = true)
                        }.sortedBy { it.loadLabel(this@MainActivity).toString() }

                        val targetIndex = hdmiNumber.toInt() - 1
                        if (targetIndex in hdmiInputs.indices) hdmiInputs[targetIndex] else null
                    }

                    if (targetInput != null) {
                        val inputUri = TvContract.buildChannelUriForPassthroughInput(targetInput.id)
                        val intent = Intent(Intent.ACTION_VIEW, inputUri)
                        startActivity(intent)
                    } else {
                        Toast.makeText(this@MainActivity, "مدخل $hdmiId غير متاح", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "تعذر التحويل إلى $hdmiId", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
