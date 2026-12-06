package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideGridLogicTest {
    @Test fun dayPatternPerLanguage() {
        assertEquals("EE dd.MM.", GuideGridLogic.dayPattern("de"))
        assertEquals("EEE d MMM", GuideGridLogic.dayPattern("fr"))
        assertEquals("EEE MMM d", GuideGridLogic.dayPattern("en"))
        assertEquals("EEE d.M.", GuideGridLogic.dayPattern("hr"))
        assertEquals("EEE d MMM", GuideGridLogic.dayPattern("xx"))
    }

    @Test fun dayPatternFormatsInFrench() {
        val f = java.text.SimpleDateFormat(GuideGridLogic.dayPattern("fr"), java.util.Locale.CANADA_FRENCH)
        f.timeZone = java.util.TimeZone.getTimeZone("America/Toronto")
        // 22 Nov 2026, 12:00 in Montréal
        assertEquals("dim. 22 nov.", f.format(java.util.Date(1_795_366_800_000L)))
    }

    @Test fun headerMarksOnlyWhenTheyFit() {
        assertFalse(GuideGridLogic.labelFits(-4f, 62f, 600f))
        assertTrue(GuideGridLogic.labelFits(0f, 62f, 600f))
        assertTrue(GuideGridLogic.labelFits(538f, 62f, 600f))
        assertFalse(GuideGridLogic.labelFits(540f, 62f, 600f))
    }

    @Test fun blockWidthAndRadius() {
        assertEquals(102f, GuideGridLogic.blockWidth(1800, 3.5f), 0.01f)
        assertEquals(4f, GuideGridLogic.blockWidth(30, 3.5f), 0.01f)
        assertEquals(12f, GuideGridLogic.blockRadius(102f, 12f), 0.01f)
        assertEquals(2f, GuideGridLogic.blockRadius(4f, 12f), 0.01f)
    }

    @Test fun shortFillersAreLeftOut() {
        val l = listOf(0L to 1800L, 1800L to 1860L, 1860L to 3600L)
        assertEquals(listOf(0L to 1800L, 1860L to 3600L), GuideGridLogic.visible(l, { it.first }, { it.second }))
        val ok = listOf(0L to 1800L)
        assertTrue(GuideGridLogic.visible(ok, { it.first }, { it.second }) === ok)
    }

    @Test fun linesThatFit() {
        assertEquals(4, GuideGridLogic.linesThatFit(80f, 19f))
        assertEquals(1, GuideGridLogic.linesThatFit(10f, 19f))
        assertEquals(1, GuideGridLogic.linesThatFit(10f, 0f))
    }

    @Test fun preloadOrderRingsAroundTheCurrentChannel() {
        assertEquals(listOf(5, 6, 4, 7, 3), GuideGridLogic.preloadOrder(100, 5, 2))
        // At the edges only the existing side, never more than 2 × radius + 1 rows
        assertEquals(listOf(0, 1, 2), GuideGridLogic.preloadOrder(100, 0, 2))
        assertEquals(listOf(2, 1, 0), GuideGridLogic.preloadOrder(3, 2, 5))
        assertEquals(25, GuideGridLogic.preloadOrder(18_000, 9_000, GuideGridLogic.PRELOAD_RADIUS).size)
        assertTrue(GuideGridLogic.preloadOrder(0, 0, 12).isEmpty())
    }

    /** Category stand-in: kind "all" / "coll" / "group" and channel ids. */
    private data class Cat(val kind: String, val ids: Set<String>)

    @Test fun defaultCategoryPrefersCollectionThenGroup() {
        fun pick(cats: List<Cat>, cur: String) =
            GuideGridLogic.defaultCategory(cats, { it.kind == "coll" }, { it.kind == "group" }, { cur in it.ids })
        val cats = listOf(
            Cat("all", setOf("tva", "cnn", "bbc")),
            Cat("coll", setOf("rds")),
            Cat("coll", setOf("tva", "rds")),
            Cat("group", setOf("tva")),
            Cat("group", setOf("cnn"))
        )
        assertEquals(2, pick(cats, "tva"))   // its collection, even though the group is smaller
        assertEquals(4, pick(cats, "cnn"))   // no collection: its provider group
        assertEquals(0, pick(cats, "bbc"))   // nowhere else: first category
    }
}
