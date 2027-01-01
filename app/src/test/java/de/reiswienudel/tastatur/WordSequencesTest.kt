// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.NgramContext.WordInfo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Die beiden Wörter davor entscheiden mit. Geprüft mit den echten Häufigkeiten. */
@RunWith(RobolectricTestRunner::class)
class WordSequencesTest {
    private val sequences = WordSequences(File("src/main/assets/word_sequences/de.bin").inputStream())
    private fun after(vararg words: String, beginning: Boolean = false) =
        NgramContext(*(words.reversed().map { WordInfo(it) } + if (beginning) listOf(WordInfo.BEGINNING_OF_SENTENCE_WORD_INFO) else emptyList()).toTypedArray())
    private fun share(word: String, context: NgramContext, frequency: Int = 150) = sequences.share(word, sequences.before(context), frequency)

    @Test fun was_oft_folgt_ist_wahrscheinlicher() {
        assertTrue(share("Wetter", after("das")) > 20 * share("wetter", after("das")))
        assertTrue(share("Hause", after("nach")) > 20 * share("hause", after("nach")))
        assertTrue(share("mehr", after("nicht")) > 100 * share("Mohr", after("nicht")))
        assertTrue(share("uns", after("wir", "sehen")) > share("und", after("wir", "sehen")))
    }

    @Test fun das_vorletzte_Wort_zaehlt_mit() =
        assertTrue(share("dir", after("geht", "es")) > 3 * share("dir", after("ist", "es")))

    /** Am Satzanfang steht alles groß, gezählt ist aber „sie“ und „ich“ so, wie man es sonst schreibt. */
    @Test fun der_grosse_Satzanfang_stoert_nicht() {
        assertEquals(sequences.before(after("ich", beginning = true)), sequences.before(after("Ich", beginning = true)))
        assertTrue(share("ich", NgramContext.BEGINNING_OF_SENTENCE) > 0.01)
    }

    @Test fun ein_Komma_zaehlt() {
        val comma = NgramContext(WordInfo.EMPTY_WORD_INFO).apply { mIsAfterComma = true }
        assertTrue(share("dass", comma, 200) > 10 * share("das", NgramContext.EMPTY_PREV_WORDS_INFO, 200) / 20 && share("dass", comma, 200) > share("Haus", comma, 200) * 20)
    }

    /** Alle Anteile nach einem Wort zusammen sind höchstens eins, auch mit den seltenen. */
    @Test fun die_Anteile_passen_zusammen() {
        val words = listOf("das", "der", "die", "ein", "eine", "nicht", "sehr", "zu", "es", "so", "gut", "immer", "kein", "noch", "nur", "schon")
        assertTrue(words.sumOf { share(it, after("ist"), 220) } in 0.2..1.0)
        assertTrue(share("zwirbelzottel", after("ist"), -1) < 1e-7)
    }

    @Test fun Woerter_sehen_anders_aus_als_Buchstabensalat() {
        assertTrue(sequences.spelling("zwirbel") > sequences.spelling("wzrlbei") + 3)
        assertTrue(abs(sequences.spelling("haus")) < 20)
    }
}
