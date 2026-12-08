package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

class CloudflareChallengeException(
    val challengeUrl: String,
    message: String,
) : IllegalStateException(message)

object WebViewFetcher {
    private val fetchMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun isChallengeBody(html: String): Boolean {
        if (html.isBlank()) return false
        val lower = html.lowercase()
        return lower.contains("_cf_chl_opt") ||
            lower.contains("<title>just a moment...</title>") ||
            lower.contains("challenge-platform/h/") ||
            lower.contains("ddos-guard") ||
            lower.contains("checking your browser before accessing") ||
            lower.contains("browser verification") ||
            lower.contains("challenge-assets/") ||
            lower.contains("powblock")
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetchHtml(
        context: Context,
        url: String,
        referer: String? = null,
        maxWaitMs: Long = 12_000L,
    ): String = fetchMutex.withLock {
        withContext(Dispatchers.Main) {
            val webView = WebView(context.applicationContext)
            var latestHtml = ""
            try {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(webView, true)

                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    userAgentString = HttpClientProvider.userAgent
                    javaScriptCanOpenWindowsAutomatically = false
                }
                webView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val next = request?.url?.toString()
                        return !HttpClientProvider.isSafeHttpUrl(next)
                    }
                }

                val headers = buildMap {
                    if (!referer.isNullOrBlank() && HttpClientProvider.isSafeHttpUrl(referer)) {
                        put("Referer", referer)
                    }
                    put("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                }
                webView.loadUrl(url, headers)

                val deadline = System.currentTimeMillis() + maxWaitMs
                var solved = false
                while (System.currentTimeMillis() < deadline) {
                    delay(750L)
                    val html = evalOuterHtml(webView)
                    if (html.isNotBlank()) {
                        latestHtml = html
                        if (!isChallengeBody(html) && html.length > 800) {
                            solved = true
                            break
                        }
                    }
                }

                cm.flush()
                if (!solved && isChallengeBody(latestHtml)) {
                    val host = Uri.parse(url).host ?: url
                    throw CloudflareChallengeException(
                        challengeUrl = url,
                        message = "Verification required for $host. Tap Verify Source to continue.",
                    )
                }
                latestHtml
            } finally {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    private suspend fun evalOuterHtml(webView: WebView): String =
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript("document.documentElement ? document.documentElement.outerHTML : ''") { raw ->
                val decoded = if (raw.isNullOrBlank() || raw == "null") {
                    ""
                } else {
                    runCatching { json.parseToJsonElement(raw).jsonPrimitive.content }.getOrDefault("")
                }
                if (cont.isActive) cont.resume(decoded)
            }
        }
}
