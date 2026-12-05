package com.ipvio.stream

/**
 * T-040: ad and redirect defence for the web sources player (WebPlayer). The free hosters
 * finance themselves with pop-ups, redirect chains and overlay ads; on a TV box the redirects
 * also kill the running stream when the page is navigated away mid-play.
 * Three layers, all pure logic so they can be unit tested:
 *  1. requests to known ad/tracker hosts get an empty answer (scripts, frames, pixels),
 *  2. main-frame navigation is locked once the stream was found (the page cannot be
 *     hijacked any more; before that, ad hosts are blocked as navigation targets too),
 *  3. the player switches to the native player on its own once the stream is stable.
 */
object WebAdBlock {
    /** Ad, pop-up and tracker hosts (a host also matches all its subdomains). */
    private val BLOCKED = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "googletagmanager.com", "amazon-adsystem.com", "ads.yahoo.com",
        "popads.net", "popcash.net", "propellerads.com", "adcash.com", "exoclick.com", "exosrv.com",
        "juicyads.com", "trafficjunky.com", "adsterra.com", "hilltopads.com", "clickadu.com",
        "a-ads.com", "mgid.com", "revcontent.com", "outbrain.com", "taboola.com",
        "smartadserver.com", "adform.net", "criteo.com", "pubmatic.com", "rubiconproject.com",
        "openx.net", "appnexus.com", "adsrvr.org", "moatads.com", "scorecardresearch.com",
        "tsyndicate.com", "adskeeper.com", "magsrv.com", "realsrv.com", "galaksion.com",
        "profitableratecpm.com", "profitablecpmrate.com", "effectivecpmcontent.com",
        "highperformanceformat.com", "yllix.com", "bidvertiser.com", "infolinks.com",
        "admaven.com", "ad-maven.com", "evadav.com", "trafficstars.com", "adtng.com",
        "vidazoo.com", "vdo.ai", "coinzilla.com", "push.house", "richpush.co", "adoperator.com",
        "adgebra.com", "onclck.com", "onclickmax.com", "a.adtng.com", "go.adtng.com"
    )

    fun hostOf(url: String): String? = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull()

    /** True when the URL goes to a known ad/tracker host. */
    fun blocked(url: String): Boolean {
        val h = hostOf(url) ?: return false
        return BLOCKED.any { h == it || h.endsWith(".$it") }
    }

    /** Registrable domain (last two labels; three for known two-part public suffixes like co.uk). */
    fun regDomain(host: String): String {
        val parts = host.lowercase().split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return parts.joinToString(".")
        val twoPart = setOf("co.uk", "org.uk", "com.au", "co.nz", "com.br", "co.in", "com.mx", "co.za")
        val lastTwo = parts.takeLast(2).joinToString(".")
        return if (lastTwo in twoPart) parts.takeLast(3).joinToString(".") else lastTwo
    }

    /** True when two URLs belong to the same site (same registrable domain). */
    fun sameSite(a: String?, b: String?): Boolean {
        val ha = a?.let { hostOf(it) } ?: return false
        val hb = b?.let { hostOf(it) } ?: return false
        return regDomain(ha) == regDomain(hb)
    }

    /**
     * Main-frame navigation policy: non-web schemes and ad hosts never load; after the stream
     * was captured the page is locked to its own site, so a late redirect cannot kill playback.
     */
    fun navBlocked(currentUrl: String?, targetUrl: String, streamCaptured: Boolean): Boolean {
        if (!(targetUrl.startsWith("https://") || targetUrl.startsWith("http://"))) return true
        if (blocked(targetUrl)) return true
        if (streamCaptured && currentUrl != null && !sameSite(currentUrl, targetUrl)) return true
        return false
    }

    /** Script injected into every page: window.open and blank-target hijack clicks are neutralised. */
    const val ANTI_POPUP_JS = "(function(){try{window.open=function(){return null;}}catch(e){}" +
        "document.addEventListener('click',function(e){var t=e.target;" +
        "while(t&&t.tagName!=='A')t=t.parentElement;" +
        "if(t&&(t.target==='_blank'||t.target==='_new')){e.preventDefault();e.stopPropagation();}},true);})();"
}
