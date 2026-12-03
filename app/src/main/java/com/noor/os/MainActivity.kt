package com.noor.os

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * نور OS — الشاشة الرئيسية (لانشر).
 * الواجهة مكتوبة في assets/index.html وتتواصل مع النظام عبر NoorBridge.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#17323F"))
        web.isHapticFeedbackEnabled = true
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            textZoom = 100
        }
        web.webViewClient = object : WebViewClient() {
            // الواجهة لا تفتح أي روابط خارجية
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean =
                url?.startsWith("file:///android_asset/") != true
        }
        web.addJavascriptInterface(NoorBridge(this), "Noor")
        web.loadUrl("file:///android_asset/index.html")
        setContentView(web)
    }

    // زر الرجوع: يتنقل داخل نور ولا يغلق الشاشة الرئيسية أبدًا
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.noorBack && noorBack()", null)
    }

    // الضغط على زر الرئيسية أثناء فتح نور يرجع للشاشة الرئيسية
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        web.evaluateJavascript("window.noorHome && noorHome()", null)
    }

    override fun onResume() {
        super.onResume()
        web.evaluateJavascript("window.noorResume && noorResume()", null)
    }
}
