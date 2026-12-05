package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveDedupLogicTest {
    private fun ch(id: String, title: String, group: String = "CA| GENERAL FR", quality: String? = null, tvgId: String? = null) =
        Item(id, Kind.LIVE, title, null, "http://x/$id", null, group, quality = quality, tvgId = tvgId)

    @Test fun keepsOnlyTheBestCopy() {
        val all = listOf(
            ch("sd", "CA FR: RDS SD", quality = null),
            ch("plain", "CA FR: RDS"),
            ch("hd", "CA FR: RDS HD", quality = "HD")
        )
        assertEquals(listOf("hd"), LiveDedupLogic.apply(all).map { it.id })
    }

    @Test fun sdOnlyChannelStays() {
        val all = listOf(ch("sd", "CA FR: CANAL M SD"))
        assertEquals(listOf("sd"), LiveDedupLogic.apply(all).map { it.id })
    }

    @Test fun regionalVersionsAreDifferentChannels() {
        val all = listOf(
            ch("mtl", "CA FR: CBC MONTREAL HD", quality = "HD"),
            ch("tor", "CA: CBC TORONTO", quality = null),
            ch("mtl2", "CA: CBC MONTREAL", quality = null)
        )
        assertEquals(listOf("mtl", "tor"), LiveDedupLogic.apply(all).map { it.id })
    }

    @Test fun favouriteCopyWinsOverQuality() {
        val all = listOf(
            ch("plain", "CA FR: LCN"),
            ch("hd", "CA FR: LCN HD", quality = "HD")
        )
        assertEquals(listOf("plain"), LiveDedupLogic.apply(all, setOf("plain")).map { it.id })
    }

    @Test fun guideIdBreaksTheTie() {
        val all = listOf(
            ch("noepg", "CA FR: TVA HD", quality = "HD"),
            ch("epg", "CA FR: TVA HD", quality = "HD", tvgId = "tva.ca")
        )
        assertEquals(listOf("epg"), LiveDedupLogic.apply(all).map { it.id })
    }

    @Test fun moviesAndSeriesPassThrough() {
        val m = Item("m1", Kind.MOVIE, "CA FR: RDS HD", 2020, "http://x/m1", null, "Films", quality = "HD")
        val all = listOf(ch("a", "CA FR: RDS"), ch("b", "CA FR: RDS HD", quality = "HD"), m)
        assertEquals(listOf("b", "m1"), LiveDedupLogic.apply(all).map { it.id })
    }

    @Test fun keptCopyInheritsTheGuideIdOfADroppedCopy() {
        // T-109: the HD copy wins on quality, the plain copy carries the guide ID (8K list: "CA FR: TVA")
        val all = listOf(
            ch("plain", "CA FR: TVA", tvgId = "tva.ca"),
            ch("hd", "CA FR: TVA HD", quality = "HD")
        )
        val out = LiveDedupLogic.apply(all)
        assertEquals(listOf("hd"), out.map { it.id })
        assertEquals("tva.ca", out[0].tvgId)
        // A kept copy with its own ID keeps it; other channels get nothing
        val own = LiveDedupLogic.apply(listOf(ch("a", "CA FR: RDS", tvgId = "rds.ca"), ch("b", "CA FR: RDS HD", quality = "HD", tvgId = "rdshd.ca"),
            ch("c", "CA FR: LCN HD", quality = "HD")))
        assertEquals(listOf("rdshd.ca", null), own.map { it.tvgId })
    }
}
