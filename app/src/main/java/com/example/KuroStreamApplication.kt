package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.remote.BROWSER_USER_AGENT
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.MANHWAWEB_REFERER
import com.example.data.remote.XtreamConfigStore
import com.example.data.remote.needsManhwaWebReferer
import okhttp3.Interceptor
import okhttp3.OkHttpClient

class KuroStreamApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        XtreamConfigStore.bind(applicationContext)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(
            OkHttpClient.Builder()
                .cookieJar(HttpClientProvider.cookieJar())
                .addInterceptor(Interceptor { chain ->
                    val request = chain.request()
                    val builder = request.newBuilder().header("User-Agent", BROWSER_USER_AGENT)
                    if (needsManhwaWebReferer(request.url.host)) {
                        builder.header("Referer", MANHWAWEB_REFERER)
                    }
                    chain.proceed(builder.build())
                })
                .build()
        )
        .build()
}
