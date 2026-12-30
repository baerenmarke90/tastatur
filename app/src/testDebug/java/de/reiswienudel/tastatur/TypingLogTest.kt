// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.common.InputPointers
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Das Tippprotokoll der Testfassung: ab Werk aus, möglichst wenig darin, und ausschalten heißt weg. Alle Wörter hier sind erfunden. */
@RunWith(RobolectricTestRunner::class)
class TypingLogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun reset() = TypingLog.turn(context, false)

    private fun word(typed: String, written: String, known: Boolean = false, before: String = "ich") {
        TypingLog.word(context, typed, written, false, known, NgramContext(NgramContext.WordInfo(before)), SuggestedWords.getEmptyInstance(), InputPointers(4), null) { if (it == "ich") 199 else 90 }
    }
    private fun lines(): List<String> {
        TypingLog.writer.submit {}.get()
        return TypingLog.read(context).map { it.substringAfter('\t') }
    }

    @Test fun ab_Werk_schreibt_es_nichts() {
        assertFalse(TypingLog.isOn(context))
        word("hba", "hab")
        TypingLog.changed(context, "hba", "hab", false)
        TypingLog.reverted(context, "hba", "hab")
        assertEquals(emptyList(), lines())
    }

    @Test fun nur_Auffaelliges_steht_darin() {
        TypingLog.turn(context, true)
        word("Geheimnis", "Geheimnis", known = true)
        word("hba", "hab")
        word("Hasu", "Haus", before = "Musterdorf")
        TypingLog.changed(context, "hba", "habe", true)
        TypingLog.changed(context, "Montag", "Zahnarzt", false)
        val all = lines()
        assertEquals(3, all.size, "$all")
        assertTrue(all[0].startsWith("ersetzt\tich\thba\thab"))
        assertTrue(all[1].startsWith("ersetzt\t…\tHasu\tHaus"), "das Wort davor ist kein Allerweltswort")
        assertEquals("geändert\twar ersetzt\thba\thabe", all[2])
        assertEquals(1, TypingLog.good(context))
        TypingLog.delete(context, TypingLog.read(context)[0])
        assertEquals(2, lines().size)
        TypingLog.turn(context, false)
        assertEquals(emptyList(), lines())
    }

    @Test fun Adressen_Zahlen_und_Codes_bleiben_draussen() {
        listOf("max@example.org", "example.org/a", "4711", "a1b2", "XKQZ", "aBcD", "x", "langeslangeslangeslangeslanges").forEach { assertFalse(TypingLog.isPlain(it), it) }
        listOf("hba", "Hasu", "geht's", "E-mial").forEach { assertTrue(TypingLog.isPlain(it), it) }
        TypingLog.turn(context, true)
        word("max@example.org", "max@example.org")
        word("4711", "4711")
        assertEquals(emptyList(), lines())
    }

    @Test fun Eintraege_verfallen_und_werden_nicht_zu_viele() {
        TypingLog.turn(context, true)
        repeat(TypingLog.MOST + 5) { word("hba", "hab") }
        assertEquals(TypingLog.MOST, lines().size)
        val today = System.currentTimeMillis() / (24 * 60 * 60 * 1000L)
        assertEquals(emptyList(), TypingLog.read(context, today + TypingLog.DAYS))
    }
}
