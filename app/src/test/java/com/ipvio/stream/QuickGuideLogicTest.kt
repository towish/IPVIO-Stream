package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-111: rules of the quick guide in the live player (window, filters, number jump, show strip). */
class QuickGuideLogicTest {
    private fun ch(id: String) = Item(id, Kind.LIVE, id, null, "http://x/$id", null, "G")
    private fun ep(t: String, s: Long, e: Long) = EpgEntry(t, "", s, e)

    @Test fun windowWrapsAroundTheCenter() {
        assertEquals(listOf(8, 9, 0, 1, 2), QuickGuideLogic.window(10, 0))
        assertEquals(listOf(3, 4, 5, 6, 7), QuickGuideLogic.window(10, 5))
    }

    @Test fun windowRepeatsNothingForSmallLists() {
        assertEquals(listOf(0), QuickGuideLogic.window(1, 0))
        assertEquals(3, QuickGuideLogic.window(3, 1).toSet().size)
        assertEquals(4, QuickGuideLogic.window(4, 0).size)
        assertEquals(4, QuickGuideLogic.window(4, 0).toSet().size)
        assertTrue(QuickGuideLogic.window(0, 0).isEmpty())
    }

    @Test fun stepWraps() {
        assertEquals(0, QuickGuideLogic.step(9, 1, 10))
        assertEquals(9, QuickGuideLogic.step(0, -1, 10))
        assertEquals(0, QuickGuideLogic.step(0, 1, 0))
    }

    @Test fun startIndexFallsBackToZero() {
        assertEquals(1, QuickGuideLogic.startIndex(listOf(ch("a"), ch("b")), "b"))
        assertEquals(0, QuickGuideLogic.startIndex(listOf(ch("a")), "zz"))
    }

    @Test fun filtersKeepOrderAndHideEmpty() {
        val all = listOf(ch("1"), ch("2"), ch("3"))
        val qc = CollectionDef(1, "Postes québécois", "⚜", listOf("x"), emptyList(), 0)
        val empty = CollectionDef(2, "NHL", "🏒", listOf("y"), emptyList(), 0)
        val f = QuickGuideLogic.filters(all, listOf("3", "gone"), emptyList(), listOf(qc to listOf(all[0]), empty to emptyList()))
        assertEquals(listOf("Alle Sender", "Favoriten", "⚜ Postes québécois"), f.map { it.label })
        assertEquals(listOf(true, true, false), f.map { it.translate })
        assertEquals(listOf("3"), f[1].items.map { it.id })
    }

    @Test fun jumpInActiveFilter() {
        val f = QuickGuideLogic.filters(listOf(ch("1"), ch("2")), listOf("2"), emptyList(), emptyList())
        assertEquals(1 to 0, QuickGuideLogic.jump(f, 1, mapOf("1" to 103, "2" to 108), 108))
    }

    @Test fun jumpOutsideFilterSwitchesToAll() {
        val f = QuickGuideLogic.filters(listOf(ch("1"), ch("2")), listOf("2"), emptyList(), emptyList())
        assertEquals(0 to 0, QuickGuideLogic.jump(f, 1, mapOf("1" to 103, "2" to 108), 103))
    }

    @Test fun jumpUnknownNumberIsNull() {
        val f = QuickGuideLogic.filters(listOf(ch("1")), emptyList(), emptyList(), emptyList())
        assertNull(QuickGuideLogic.jump(f, 0, mapOf("1" to 103), 999))
    }

    @Test fun stripDropsEndedShows() {
        val s = QuickGuideLogic.strip(listOf(ep("old", 0, 100), ep("c", 300, 400), ep("now", 100, 200), ep("b", 200, 300), ep("d", 400, 500), ep("e", 500, 600)), 150)
        assertEquals(listOf("now", "b", "c", "d"), s.map { it.title })
    }

    @Test fun stripOfEmptyProgramIsEmpty() {
        assertTrue(QuickGuideLogic.strip(emptyList(), 0).isEmpty())
    }

    @Test fun progressIsClamped() {
        assertEquals(0.5f, QuickGuideLogic.progress(ep("n", 100, 200), 150), 0.001f)
        assertEquals(1f, QuickGuideLogic.progress(ep("n", 100, 200), 999), 0.001f)
        assertEquals(0f, QuickGuideLogic.progress(ep("n", 100, 100), 50), 0.001f)
    }

    @Test fun noLivePreviewOfTheChannelAlreadyPlaying() {
        assertTrue(QuickGuideLogic.previewAllowed(setting = true, weakDevice = false, itemId = "b", curId = "a"))
        assertEquals(false, QuickGuideLogic.previewAllowed(setting = true, weakDevice = false, itemId = "a", curId = "a"))
        assertEquals(false, QuickGuideLogic.previewAllowed(setting = true, weakDevice = true, itemId = "b", curId = "a"))
        assertEquals(false, QuickGuideLogic.previewAllowed(setting = false, weakDevice = false, itemId = "b", curId = "a"))
    }

    @Test fun heldOkDoesNotTune() {
        assertTrue(QuickGuideLogic.acceptsOk(repeatCount = 0))
        assertEquals(false, QuickGuideLogic.acceptsOk(repeatCount = 1))
    }

    @Test fun upReachesTheChipsOnlyFromTheFirstChannel() {
        assertTrue(QuickGuideLogic.upToChips(sel = 0, pos = 0))
        assertEquals(false, QuickGuideLogic.upToChips(sel = 3, pos = 0))
        assertEquals(false, QuickGuideLogic.upToChips(sel = 0, pos = 2))
        assertEquals(false, QuickGuideLogic.upToChips(sel = 0, pos = -1))
    }
}
