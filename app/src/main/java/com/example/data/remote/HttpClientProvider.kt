package com.example.data.remote

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object HttpClientProvider {
    private const val FALLBACK_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var userAgent: String = FALLBACK_USER_AGENT
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        runCatching {
            val defaultUa = WebSettings.getDefaultUserAgent(app)
            if (defaultUa.isNotBlank()) {
                userAgent = defaultUa
            }
        }
    }

    private val webViewCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                val urlStr = url.toString()
                cookies.forEach { cookie ->
                    cm.setCookie(urlStr, cookie.toString())
                }
                cm.flush()
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return runCatching {
                val raw = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
                raw.split(";").mapNotNull { part ->
                    Cookie.parse(url, part.trim())
                }
            }.getOrDefault(emptyList())
        }
    }

    fun cookieJar(): CookieJar = webViewCookieJar

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(webViewCookieJar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,application/json,*/*;q=0.8")
                    .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    suspend fun fetchText(url: String, referer: String? = null): String {
        require(isSafeHttpUrl(url)) { "Unsafe URL rejected: $url" }
        val (code, ok, body) = get(url, referer)
        val isProtected = code == 403 || code == 503 || WebViewFetcher.isChallengeBody(body)
        if (isProtected) {
            val ctx = appContext
            if (ctx != null) {
                // The WebView solves the JS challenge and stores the cookie in the shared
                // CookieManager. Retry through OkHttp so callers get the real JSON payload
                // instead of the challenge HTML on the first attempt.
                WebViewFetcher.fetchHtml(ctx, url, referer)
                // The challenge cookie can take a moment to propagate to OkHttp's
                // CookieManager reads, so allow a short second attempt.
                repeat(2) { attempt ->
                    val retry = get(url, referer)
                    if (retry.second && !WebViewFetcher.isChallengeBody(retry.third)) return retry.third
                    if (attempt == 0) delay(500L)
                }
            }
            throw IllegalStateException("HTTP $code fetching $url")
        }
        if (!ok) {
            throw IllegalStateException("HTTP $code fetching $url")
        }
        return body
    }

    private suspend fun get(url: String, referer: String?): Triple<Int, Boolean, String> =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url).get()
            if (!referer.isNullOrBlank() && isSafeHttpUrl(referer)) {
                builder.header("Referer", referer)
            }
            client.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                Triple(response.code, response.isSuccessful, body)
            }
        }
}
