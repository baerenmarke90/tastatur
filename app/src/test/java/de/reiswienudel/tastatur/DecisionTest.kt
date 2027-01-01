// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Finger, Wort und Satz in einer Rechnung, mit den echten Häufigkeiten und einer deutschen Tastatur. Was ein Wörterbuch vorschlägt, steht hier von Hand. */
class DecisionTest {
    private val sequences = WordSequences(File("src/main/assets/word_sequences/de.bin").inputStream())
    private val frequencies = mapOf("sie" to 214, "sei" to 198, "die" to 252, "das" to 250, "dass" to 220, "und" to 250, "uns" to 190, "nicht" to 225, "nach" to 222, "mach" to 150, "na" to 120, "an" to 225,
        "einreisen" to 93, "einreißen" to 51, "Ferien" to 119, "Ohr" to 110, "ohne" to 190, "für" to 235, "diesen" to 177, "für diesen" to 0, "Wetter" to 142, "wetter" to 59, "wollen" to 185, "sollen" to 190, "mehr" to 205, "Grüße" to 130, "grüne" to 130, "groß" to 190, "Gros" to 60)
    private val rows = listOf("qwertzuiopü" to 0.0, "asdfghjklöä" to 0.0, "yxcvbnm" to 1.7)

    private fun place(letter: Char): Pair<Double, Double> {
        if (letter == 'ß') return place('s')
        val row = rows.indexOfFirst { letter in it.first }
        return (rows[row].second + rows[row].first.indexOf(letter) * if (row == 2) 1.1 else 1.0) to row.toDouble()
    }

    /** [off]: wie weit der Finger bei diesem Buchstaben neben der Mitte lag, als Teil der Breite und Höhe. */
    private fun fingers(word: String, off: Map<Int, Pair<Double, Double>> = emptyMap(), habit: (Char, Char) -> Float = { _, _ -> 0f }) = object : Decision.Fingers {
        override val typed = word
        private fun at(touch: Int) = place(word[touch]).let { (x, y) -> (x + (off[touch]?.first ?: 0.0)) to (y + (off[touch]?.second ?: 0.0)) }
        private fun square(x: Double) = x * x
        override fun away(touch: Int, letter: Char): Double? {
            val (x, y) = at(touch)
            val (keyX, keyY) = place(letter)
            return square((x - keyX) / Decision.SPREAD_X) + square((y - keyY) / Decision.SPREAD_Y)
        }
        override fun awayFromSpace(touch: Int) = at(touch).let { (x, y) -> square(max(0.0, max(3.9 - x, x - 8.2)) / Decision.SPREAD_X) + square((y - 3) / Decision.SPREAD_Y) }
        override fun habit(meant: Char, hit: Char) = habit(meant, hit)
    }

    private fun written(fingers: Decision.Fingers, before: String?, vararg words: String): String? {
        val number = sequences.before(if (before == null) helium314.keyboard.latin.NgramContext.BEGINNING_OF_SENTENCE else helium314.keyboard.latin.NgramContext(helium314.keyboard.latin.NgramContext.WordInfo(before)))
        val candidates = words.map { word ->
            var context = number
            Decision.Candidate(word, word.split(' ').fold(1.0) { all, part -> all * sequences.share(part, context, frequencies[part] ?: -1).also { context = sequences.next(context, part) } })
        }
        return Decision.decide(Decision.Table(fingers), candidates, sequences.spelling(fingers.typed)).winner?.word
    }

    @Test fun genau_Getipptes_bleibt() {
        assertEquals("sie", written(fingers("sie"), null, "sie", "sei", "die"))
        assertEquals("mach", written(fingers("mach"), null, "mach", "nach"))
        assertEquals("na", written(fingers("na"), null, "na", "an"))
        assertEquals("sollen", written(fingers("sollen"), "wir", "sollen", "wollen"))
        assertEquals("dass", written(fingers("dass"), null, "dass", "das"))
    }

    @Test fun Vertipper_werden_verbessert() {
        assertEquals("nicht", written(fingers("nihct"), "ist", "nicht"))
        assertEquals("einreisen", written(fingers("eunreisen", mapOf(1 to (0.4 to 0.0))), "nicht", "einreisen", "einreißen"))
        assertEquals("Ferien", written(fingers("feriem", mapOf(5 to (-0.4 to 0.0))), "brauchen", "Ferien"))
        assertEquals("uns", written(fingers("usn"), "sehen", "uns", "und"))
    }

    @Test fun der_Satz_entscheidet_ueber_gross_und_klein() {
        assertEquals("Wetter", written(fingers("wetter"), "das", "wetter", "Wetter"))
    }

    /** Statt der Leertaste getroffen: das „b“ ganz unten. In der Mitte der Taste war es gemeint. */
    @Test fun ein_verfehltes_Leerzeichen() {
        assertEquals("für diesen", written(fingers("fürbdiesen", mapOf(3 to (0.0 to 0.45))), "Schlüssel", "für diesen"))
        assertNull(written(fingers("hexensuppe"), "die", "Hexe Suppe"))
    }

    /** Lange gedrückt oder als „ss“ getippt, beides ist dasselbe Wort. */
    @Test fun scharfes_S() {
        assertEquals("Grüße", written(fingers("grüße"), "viele", "Grüße", "grüne"))
        assertEquals("Grüße", written(fingers("grüsse"), "viele", "Grüße", "grüne"))
        assertEquals("groß", written(fingers("gross"), "sehr", "groß", "Gros"))
    }

    @Test fun was_niemand_kennt_bleibt_stehen() {
        assertNull(written(fingers("zwirbelzottel"), "der", "Zwirbel"))
        assertNull(written(fingers("lejla"), "für", "Leiter"))
    }

    /** Wer statt „e“ oft „w“ trifft, wird auch dann verstanden, wenn der Finger genau auf dem „w“ lag. */
    @Test fun Gewohnheiten_zaehlen() {
        val habit = { meant: Char, hit: Char -> if (meant == 'e' && hit == 'w') 0.3f else 0f }
        fun fits(word: String, h: (Char, Char) -> Float) = Decision.fits(Decision.Table(fingers("lwswn", habit = h)), word)
        assertTrue(fits("lesen", habit) > fits("lesen") { _, _ -> 0f } + 5)
    }

    @Test fun Vorsicht_verbessert_weniger() {
        fun winner(caution: Double) = Decision.decide(Decision.Table(fingers("feriem", mapOf(5 to (-0.4 to 0.0)))), listOf(Decision.Candidate("Ferien", 1e-4)), sequences.spelling("feriem"), caution).winner
        assertEquals("Ferien", winner(0.0)?.word)
        assertNull(winner(30.0))
    }

    @Test fun zusammengesetzte_Hauptwoerter() {
        val frequency = { word: String -> mapOf("Hexe" to 95, "Hexen" to 97, "Suppe" to 110, "Amazonas" to 90, "Wald" to 130, "Haus" to 150, "zwei" to 200)[word] ?: -1 }
        assertTrue(Meant.compound("hexensuppe", frequency)!! > 0)
        assertTrue(Meant.compound("amazonaswald", frequency)!! > 0)
        assertNull(Meant.compound("überzwei", frequency), "kein Hauptwort")
        assertNull(Meant.compound("hexenxuppe", frequency))
    }
}
