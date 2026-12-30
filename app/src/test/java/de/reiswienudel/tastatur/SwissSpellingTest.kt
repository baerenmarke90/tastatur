// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.assertEquals

/** In der Schweiz und in Liechtenstein gibt es kein ß, überall sonst bleibt es. */
@RunWith(RobolectricTestRunner::class)
class SwissSpellingTest {
    private fun words(country: String): List<String> {
        val list = mutableListOf("groß", "Straße", "dass", "Haus").mapTo(mutableListOf()) {
            SuggestedWordInfo(it, "", 5, SuggestedWordInfo.KIND_CORRECTION, Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        }
        SwissSpelling.apply(list, Locale.forLanguageTag(country))
        assertEquals(listOf(5, 5, 5, 5), list.map { it.mScore })
        return list.map { it.mWord }
    }

    @Test fun nur_dort_wird_ss_daraus() {
        listOf("de-CH", "de-LI").forEach { assertEquals(listOf("gross", "Strasse", "dass", "Haus"), words(it), it) }
        listOf("de-DE", "de-AT", "de", "fr-CH").forEach { assertEquals(listOf("groß", "Straße", "dass", "Haus"), words(it), it) }
    }
}
