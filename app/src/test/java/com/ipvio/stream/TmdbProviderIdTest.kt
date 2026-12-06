package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-125: the provider's TMDB id (Xtream "tmdb") rides into the generated list for series too, as it already did for movies. */
class TmdbProviderIdTest {
    private val a = XtreamLogic.Acct("http://srv.tld:8080", "user", "pass")

    @Test fun seriesOfReadsTheTmdbId() {
        val s = XtreamLogic.seriesOf(
            mapOf("series_id" to "44", "name" to "Dark", "category_id" to "2", "tmdb" to "70523"),
            mapOf("2" to "Serien")
        )!!
        assertEquals(70523, s.tmdb)
        val bad = XtreamLogic.seriesOf(
            mapOf("series_id" to "45", "name" to "Dark", "category_id" to "2", "tmdb" to "abc"),
            mapOf("2" to "Serien")
        )!!
        assertEquals(0, bad.tmdb)
    }

    @Test fun lazyEntryCarriesTheTmdbId() {
        val s = XtreamLogic.Series("44", "Dark", null, "Serien", 70523)
        assertTrue(XtreamLogic.lazyEntry(a, s).contains(" tmdb=\"70523\""))
        val none = XtreamLogic.Series("45", "Dark", null, "Serien")
        assertTrue(!XtreamLogic.lazyEntry(a, none).contains("tmdb="))
    }

    @Test fun episodeEntryCarriesTheTmdbId() {
        val s = XtreamLogic.Series("44", "Dark", null, "Serien", 70523)
        val e = XtreamLogic.episodeEntry(a, s, mapOf("id" to "900", "episode_num" to "3", "container_extension" to "mp4"), 2)!!
        assertTrue(e.contains(" tmdb=\"70523\""))
    }

    @Test fun movieEntryStillCarriesTheTmdbId() {
        val e = XtreamLogic.movieEntry(a, mapOf("stream_id" to "8", "name" to "Dune", "tmdb" to "438631", "container_extension" to "mkv"), emptyMap())!!
        assertTrue(e.contains(" tmdb=\"438631\""))
    }
}
