package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-124: Bell-style column navigation (same time, row above/below) and the hole fillers of the grid. */
class GuideNavLogicTest {

    private fun e(start: Long, end: Long, title: String = "x") = EpgEntry(title, "", start, end)

    @Test fun verticalTargetIsTheShowCoveringTheAnchor() {
        val row = listOf(e(0, 1800), e(1800, 3600), e(3600, 5400))
        val t = GuideNavLogic.verticalTarget(row, 2000, { it.start }, { it.end })
        assertEquals(1800L, t?.start)
    }

    @Test fun verticalTargetInAGapTakesTheNearestStart() {
        val row = listOf(e(0, 1000), e(3000, 4000))
        // Anchor 2100: nearer to the 3000 start (900) than to the 0 start (2100)
        assertEquals(3000L, GuideNavLogic.verticalTarget(row, 2100, { it.start }, { it.end })?.start)
        // Anchor 1400: nearer to 0 (1400) than to 3000 (1600)
        assertEquals(0L, GuideNavLogic.verticalTarget(row, 1400, { it.start }, { it.end })?.start)
    }

    @Test fun verticalTargetOnEmptyRowIsNull() {
        assertNull(GuideNavLogic.verticalTarget(emptyList<EpgEntry>(), 100, { it.start }, { it.end }))
    }

    @Test fun fillCoversHeadMiddleAndTail() {
        val out = GuideGapLogic.fill(listOf(e(1000, 2000), e(3000, 4000)), 0, 5000)
        assertEquals(5, out.size)
        assertTrue(out[0].filler && out[0].start == 0L && out[0].end == 1000L)
        assertTrue(out[2].filler && out[2].start == 2000L && out[2].end == 3000L)
        assertTrue(out[4].filler && out[4].start == 4000L && out[4].end == 5000L)
        // Every moment of the window is covered exactly once in order
        var covered = 0L
        for (b in out) { assertEquals(covered, b.start); covered = b.end }
        assertEquals(5000L, covered)
    }

    @Test fun fillLeavesSmallHolesAndBackToBackAlone() {
        val out = GuideGapLogic.fill(listOf(e(0, 1000), e(1030, 2000), e(2000, 3000)), 0, 3000)
        assertEquals(3, out.size)
        assertTrue(out.none { it.filler })
    }

    @Test fun fillOnAnEmptyRowIsOneFiller() {
        val out = GuideGapLogic.fill(emptyList(), 100, 4000)
        assertEquals(1, out.size)
        assertTrue(out[0].filler)
    }

    @Test fun fillHandlesOverlaps() {
        val out = GuideGapLogic.fill(listOf(e(0, 2000), e(1000, 3000)), 0, 3000)
        assertTrue(out.none { it.filler })
        assertEquals(2, out.size)
    }
}
