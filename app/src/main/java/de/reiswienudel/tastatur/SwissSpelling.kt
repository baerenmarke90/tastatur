// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import java.util.Locale

/** In Switzerland and Liechtenstein there is no "ß". The German dictionary has it, so the suggestions are changed to "ss". */
object SwissSpelling {
    fun apply(suggestions: MutableList<SuggestedWordInfo>, locale: Locale) {
        if (locale.language != "de" || locale.country !in COUNTRIES) return
        suggestions.replaceAll {
            if ('ß' !in it.mWord) it
            else SuggestedWordInfo(it.mWord.replace("ß", "ss"), it.mPrevWordsContext, it.mScore, it.mKindAndFlags, it.mSourceDict,
                it.mIndexOfTouchPointOfSecondWord, it.mAutoCommitFirstWordConfidence)
        }
    }

    private val COUNTRIES = setOf("CH", "LI")
}
