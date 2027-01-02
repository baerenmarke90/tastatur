// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.view.inputmethod.InputMethodSubtype
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.Constants.Subtype.ExtraValue
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.SettingsSubtype.Companion.getExtraValueOf
import helium314.keyboard.latin.utils.getSecondaryLocales
import helium314.keyboard.latin.utils.locale
import java.util.Locale

/** Who writes German also writes "nice" and "I am on my way". So English is understood too, unless the user chose something else. */
object SecondLanguage {
    fun default(locale: Locale): List<Locale> = if (locale.language == "de") listOf(Locale.US) else emptyList()

    /** What the user chose, which may be nothing at all, otherwise [default]. */
    fun of(locale: Locale, extraValues: String): List<Locale> =
        if (extraValues.getExtraValueOf(ExtraValue.SECONDARY_LOCALES) == null) default(locale) else getSecondaryLocales(extraValues)

    @JvmStatic fun of(subtype: InputMethodSubtype): List<Locale> = of(subtype.locale(), subtype.extraValue)

    /** How often words are used, for the place after [before]. [first] asks the dictionary of the main language, [second] those of the others, both return -1 for unknown words. */
    class Words(private val before: List<String>, private val first: (String) -> Int, private val second: (String) -> Int) {
        /** In the middle of a sentence in the other language, like after "my" or "need a". */
        val isSecond: Boolean by lazy {
            val last = before.lastOrNull() ?: return@lazy false
            isIn(second, last) && (!isIn(first, last) || before.size > 1 && before[before.lastIndex - 1].let { isIn(second, it) && !isIn(first, it) })
        }

        /** "standard" is an English word, but between German ones it is "Standard" in lower case. */
        fun frequency(word: String): Int {
            val own = first(word)
            if (own < 0 && !isSecond && word.length == 1) return own // "hob i" does not become "hob I"
            if (own < 0 && !isSecond && word.firstOrNull()?.isLowerCase() == true && first(word.replaceFirstChar { it.uppercaseChar() }) >= 0) return own
            return maxOf(own, second(word))
        }

        fun ofMainLanguage(word: String) = first(word)

        /** Right as it is, whatever it would be in the main language. */
        fun isRight(typed: String) = isSecond && second(typed) >= 0

        private fun isIn(frequency: (String) -> Int, word: String) = frequency(word) >= 0 || frequency(word.lowercase()) >= 0 || word == "i" && frequency("I") >= 0
    }

    /** The next word comes from the language of the sentence. What the user wrote before always stays. */
    fun keepOne(next: MutableList<SuggestedWordInfo>, words: Words, main: Locale) {
        next.removeAll { info -> info.mSourceDict?.takeIf { it.mDictType == Dictionary.TYPE_MAIN }?.mLocale?.let { (it == main) == words.isSecond } == true }
    }

    fun words(context: NgramContext, first: (String) -> Int, second: (String) -> Int) =
        Words(context.extractPrevWordsContextArray().takeLastWhile { it != NgramContext.BEGINNING_OF_SENTENCE_TAG }, first, second)
}
