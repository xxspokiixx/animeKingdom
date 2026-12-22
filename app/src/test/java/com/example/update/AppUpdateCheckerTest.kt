package com.example.update

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateCheckerTest {

    private fun asset(name: String) = AppUpdateChecker.ReleaseAsset(name, "https://example.com/$name")

    @Test
    fun `selectAsset ignores debug APKs and prefers ABI-specific release APK`() {
        val assets = listOf(
            asset("KuroStream-0.1.12-debug.apk"),
            asset("KuroStream-0.1.12-app-universal-release.apk"),
        ) + listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64").map { abi ->
            asset("KuroStream-0.1.12-app-$abi-release.apk")
        }
        val chosen = AppUpdateChecker.selectAsset(assets)
        assertNotNull(chosen)
        assertTrue(Build.SUPPORTED_ABIS.any { chosen!!.name.contains(it) })
    }

    @Test
    fun `selectAsset falls back to universal release APK`() {
        val assets = listOf(
            asset("KuroStream-0.1.12-debug.apk"),
            asset("KuroStream-0.1.12-app-universal-release.apk"),
        )
        assertEquals(
            "KuroStream-0.1.12-app-universal-release.apk",
            AppUpdateChecker.selectAsset(assets)?.name,
        )
    }

    @Test
    fun `selectAsset returns null when only debug APKs are present`() {
        assertNull(AppUpdateChecker.selectAsset(listOf(asset("KuroStream-0.1.12-debug.apk"))))
    }

    @Test
    fun `selectAsset ignores ABI-named debug APKs`() {
        val chosen = AppUpdateChecker.selectAsset(listOf(
            asset("KuroStream-0.1.12-app-arm64-v8a-debug.apk"),
            asset("KuroStream-0.1.12-app-universal-release.apk"),
        ))
        assertEquals("KuroStream-0.1.12-app-universal-release.apk", chosen?.name)
    }
}
