package com.example.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewFetcherTest {

    @Test
    fun detectsPowBlockBrowserVerificationChallenge() {
        val html = """
            <!doctype html><html lang="en"><head>
            <link rel="icon" href="challenge-assets/favicon.svg">
            <script src="challenge-assets/challenge.js" defer></script>
            <title>MangaDex - Browser verification...</title>
            </head><body><h1>Browser verification</h1>
            <p>Checking that you're not a bot...</p>
            <footer>Powered by POWBlock</footer></body></html>
        """.trimIndent()
        assertTrue(WebViewFetcher.isChallengeBody(html))
    }

    @Test
    fun keepsPlainJsonAndCloudflareBehavior() {
        assertFalse(WebViewFetcher.isChallengeBody("""{"data":[{"id":"abc"}]}"""))
        assertFalse(WebViewFetcher.isChallengeBody(""))
        assertTrue(WebViewFetcher.isChallengeBody("<title>Just a moment...</title>"))
        assertTrue(WebViewFetcher.isChallengeBody("_cf_chl_opt = {}"))
    }
}
