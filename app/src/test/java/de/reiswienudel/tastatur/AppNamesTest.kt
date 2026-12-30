// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** App-Namen werden vorgeschlagen, aber aus einem Tippfehler wird nie von selbst einer. */
@RunWith(RobolectricTestRunner::class)
class AppNamesTest {
    private val apps = Dictionary.PhonyDictionary(Dictionary.TYPE_APPS)
    private val main = Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN)
    private fun app(word: String) = info(word, apps)
    private fun word(word: String) = info(word, main)
    private fun info(word: String, from: Dictionary) = SuggestedWordInfo(word, "", 5, SuggestedWordInfo.KIND_CORRECTION, from, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
    private fun after(typed: String, vararg all: SuggestedWordInfo) = all.toMutableList().also { AppNames.onlySuggest(it, typed) }.map { it.mWord }

    @Test fun ein_gewoehnliches_Wort_geht_vor() {
        assertEquals(listOf("Tinte", "Tinder", "Kinder"), after("tinde", app("Tinder"), word("Tinte"), word("Kinder")))
        assertEquals(listOf("tinde", "Tinte", "Tinder"), after("tinde", word("tinde"), app("Tinder"), word("Tinte")))
    }

    @Test fun nur_anders_geschrieben_bleibt_vorn() = assertEquals(listOf("YouTube", "Tube"), after("youtube", app("YouTube"), word("Tube")))

    @Test fun Namen_aus_gewoehnlichen_Woertern_aendern_nichts() = assertEquals(listOf("die", "dir"), after("die", app("Die"), word("die"), word("dir")))

    @Test fun allein_verbessert_ein_App_Name_nichts() {
        assertEquals(listOf("Tinder"), after("tindre", app("Tinder")))
        assertTrue(AppNames.forbidsCorrection(app("Tinder"), "tindre"))
        assertFalse(AppNames.forbidsCorrection(app("Tinder"), "tinder"))
        assertFalse(AppNames.forbidsCorrection(word("Tinte"), "tinde"))
        assertFalse(AppNames.forbidsCorrection(null, "tinde"))
    }
}
