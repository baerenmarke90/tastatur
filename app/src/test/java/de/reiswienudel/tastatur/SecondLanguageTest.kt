// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.Constants.Subtype.ExtraValue
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.SettingsSubtype
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Wer Deutsch schreibt, schreibt auch mal Englisch. Das Deutsche darf darunter nicht leiden. */
@RunWith(RobolectricTestRunner::class)
class SecondLanguageTest {
    private val german = mapOf("das" to 200, "ist" to 200, "in" to 210, "Standard" to 120, "Name" to 150, "Meeting" to 90)
    private val english = mapOf("my" to 200, "is" to 210, "in" to 210, "standard" to 130, "name" to 150, "nice" to 140, "I" to 210, "meeting" to 130)
    private fun words(vararg before: String) = SecondLanguage.Words(before.toList(), { german[it] ?: -1 }, { english[it] ?: -1 })

    @Test fun zu_Deutsch_gehoert_ab_Werk_Englisch() {
        for (tag in listOf("de-DE", "de-AT", "de-CH", "de")) assertEquals(listOf(Locale.US), SecondLanguage.of(Locale.forLanguageTag(tag), ""), tag)
        assertEquals(emptyList(), SecondLanguage.of(Locale.US, ""))
    }

    @Test fun die_eigene_Wahl_gilt() {
        val subtype = SettingsSubtype(Locale.GERMANY, "")
        fun chosen(value: String) = subtype.with(ExtraValue.SECONDARY_LOCALES, value).let { SecondLanguage.of(it.toAdditionalSubtype()) }
        assertEquals(emptyList(), chosen(""), "ausdrücklich keine")
        assertEquals(listOf(Locale.UK), chosen("en-GB"))
    }

    @Test fun Hauptwoerter_bleiben_im_deutschen_Satz_gross() {
        assertEquals(-1, words("das", "ist").frequency("standard"))
        assertEquals(120, words("das", "ist").frequency("Standard"))
        assertEquals(140, words("das", "ist").frequency("nice"), "das gibt es nur auf Englisch")
        assertEquals(150, words("my").frequency("name"))
    }

    @Test fun hob_i_bleibt_klein() {
        assertEquals(-1, words("hob").frequency("I"))
        assertEquals(210, words("nice").frequency("I"))
        assertTrue(words("i").isSecond, "am Anfang ohne Umschalttaste")
    }

    @Test fun erst_ein_englisches_Wort_macht_den_Satz_englisch() {
        assertFalse(words().isSecond)
        assertFalse(words("das", "in").isSecond, "das gibt es in beiden")
        assertTrue(words("is", "in").isSecond)
        assertFalse(words("nice", "das").isSecond, "danach geht es deutsch weiter")
        assertTrue(words("My").isSecond, "am Satzanfang groß")
        assertTrue(words("my").isRight("is"))
        assertFalse(words("das").isRight("is"))
        assertFalse(words("my").isRight("ist"))
    }

    @Test fun das_naechste_Wort_kommt_aus_der_Sprache_des_Satzes() {
        class Words(type: String, locale: Locale) : Dictionary(type, locale) {
            override fun getSuggestions(a: helium314.keyboard.latin.common.ComposedData?, b: helium314.keyboard.latin.NgramContext?, c: Long, d: helium314.keyboard.latin.settings.SettingsValuesForSuggestion?, e: Int, f: Float, g: FloatArray?) = null
            override fun isInDictionary(word: String?) = false
        }
        fun info(word: String, type: String, locale: Locale) = SuggestedWordInfo(word, "", 1, SuggestedWordInfo.KIND_PREDICTION, Words(type, locale), SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        val all = listOf(info("und", Dictionary.TYPE_MAIN, Locale.GERMANY), info("the", Dictionary.TYPE_MAIN, Locale.US), info("Gelerntes", Dictionary.TYPE_USER_HISTORY, Locale.US))
        fun next(vararg before: String) = all.toMutableList().also { SecondLanguage.keepOne(it, words(*before), Locale.GERMANY) }.map { it.mWord }
        assertEquals(listOf("und", "Gelerntes"), next("das"))
        assertEquals(listOf("the", "Gelerntes"), next("my"))
    }
}
