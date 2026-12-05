package com.ipvio.stream

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAdBlockTest {
    @Test fun adHostsAreBlockedWithSubdomains() {
        assertTrue(WebAdBlock.blocked("https://ads.doubleclick.net/tag/js/gpt.js"))
        assertTrue(WebAdBlock.blocked("https://www.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(WebAdBlock.blocked("https://c.popads.net/pop.js"))
        assertFalse(WebAdBlock.blocked("https://frembed.example/embed/123"))
        assertFalse(WebAdBlock.blocked("https://cdn.example-cdn.net/hls/movie.m3u8"))
    }

    @Test fun navigationIsLockedAfterCapture() {
        val page = "https://player.example.net/embed/9"
        assertFalse(WebAdBlock.navBlocked(page, "https://player.example.net/embed/10", streamCaptured = true))
        assertTrue(WebAdBlock.navBlocked(page, "https://some-ads.example.org/click", streamCaptured = true))
        assertFalse(WebAdBlock.navBlocked(page, "https://other-cdn.example.com/go", streamCaptured = false))
        assertTrue(WebAdBlock.navBlocked(page, "intent://scan#Intent", streamCaptured = false))
        assertTrue(WebAdBlock.navBlocked(page, "https://ads.doubleclick.net/x", streamCaptured = false))
    }

    @Test fun registrableDomains() {
        assertTrue(WebAdBlock.sameSite("https://a.b.example.com/x", "https://cdn.example.com/y"))
        assertFalse(WebAdBlock.sameSite("https://example.com/x", "https://example.org/y"))
        assertTrue(WebAdBlock.sameSite("https://www.example.co.uk/x", "https://cdn.example.co.uk/y"))
    }
}
