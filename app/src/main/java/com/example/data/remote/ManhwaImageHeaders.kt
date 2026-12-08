package com.example.data.remote

internal const val MANHWAWEB_REFERER = "https://manhwaweb.com/"

// www.yupmanga.com/image-proxy-v2.php returns HTTP 403 to Coil's default OkHttp
// User-Agent and HTTP 200 to a browser User-Agent.
internal const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 16; SM-P610) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

// img1mw.xyz and img2mw.xyz return HTTP 403 unless the request carries this Referer.
// Other manhwa CDNs (notably media.lector-mangas.lat) reject a foreign Referer, so the
// header must be applied per host rather than globally.
internal fun needsManhwaWebReferer(host: String): Boolean =
    host.equals("img1mw.xyz", ignoreCase = true) || host.equals("img2mw.xyz", ignoreCase = true)
