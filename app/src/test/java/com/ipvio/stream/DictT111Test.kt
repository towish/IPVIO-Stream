package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-111: every text of the quick guide settings is translated into every language of the app. */
class DictT111Test {
    private fun keys(block: String) = block.lineSequence().filter { it.contains('¦') }.map { it.substringBefore('¦') }.toList()

    @Test
    fun everyLanguageHasEveryRow() {
        val main = keys(DictT111)
        assertEquals(5, main.size)
        for (line in DictT111.lineSequence().filter { it.contains('¦') }) assertEquals(line.substringBefore('¦'), 9, line.split('¦').size)
        for (col in listOf(DictT111Nl, DictT111Ar, DictT111Pl, DictT111Zh, DictT111Pt)) assertEquals(main, keys(col))
    }

    @Test
    fun textsAreTranslated() {
        I18nCore.load(DictT111)
        for ((code, col) in listOf("nl" to DictT111Nl, "ar" to DictT111Ar, "pl" to DictT111Pl, "zh" to DictT111Zh, "pt" to DictT111Pt))
            I18nCore.loadColumn(I18nCore.CODES.indexOf(code), col)
        assertEquals("Quick guide", I18nCore.translate("Schnellguide", 1))
        assertEquals("Guide rapide", I18nCore.translate("Schnellguide", 7))
        for (li in 1 until I18nCore.CODES.size) for (k in keys(DictT111)) {
            val t = I18nCore.translate(k, li)
            assertTrue(I18nCore.CODES[li] + ": " + k, t.isNotBlank())
            assertNotEquals(I18nCore.CODES[li] + ": " + k, k, t)
        }
    }
}
