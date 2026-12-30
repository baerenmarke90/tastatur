// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.DictionaryFacilitator
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.Suggest
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.common.CoordinateUtils
import helium314.keyboard.latin.common.StringUtils
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.personalization.PersonalizationHelper
import helium314.keyboard.latin.settings.SettingsValuesForSuggestion
import helium314.keyboard.latin.utils.prefs
import java.util.Locale

/**
 * Hält Tippfehler aus den gelernten Wörtern heraus. Sonst gälte ein Vertipper, der ein paar Mal stehen geblieben ist, als eigenes Wort und würde nie mehr verbessert.
 *
 * Was kein Wörterbuch kennt und einem bekannten Wort ähnelt, wird erst beim dritten Mal gelernt, oder sofort, wenn man es ausdrücklich so haben will: aus den Vorschlägen
 * gewählt oder eine Verbesserung zurückgenommen. Ändert man es, zählt es nicht. Gezählt wird nur im Arbeitsspeicher, gespeichert wird davon nichts.
 */
object LearnedTypos {
    internal const val NEEDED = 3
    private const val MOST = 100
    private const val TIDIED = "learned_words_tidied"
    /** Eine höhere Zahl räumt noch einmal auf. */
    private const val TIDY = 1
    /** Darunter ähnelt das Wort nichts. */
    private const val SIMILAR = -100_000

    private val seen = LinkedHashMap<String, Int>()

    /** Das Wort [typed] bleibt so stehen. Gehört es zu den gelernten? */
    @JvmStatic
    fun mayLearn(context: Context, typed: String, offered: SuggestedWords, locale: Locale, frequency: (String) -> Int): Boolean {
        if (isKnown(context, typed, locale, frequency)) return true
        // Ohne Autokorrektur gehört [offered] manchmal noch zum Wort ohne den letzten Buchstaben. Das reicht, um die Ähnlichkeit zu sehen.
        if (!typed.all { it.isLetter() } || !looksLikeTypo(typed, (0 until offered.size()).map { offered.getInfo(it) })) return true
        val word = typed.lowercase(locale)
        val count = (seen.remove(word) ?: 0) + 1
        seen[word] = count
        if (seen.size > MOST) seen.remove(seen.keys.first())
        return count >= NEEDED
    }

    @JvmStatic
    fun forget(typed: String) { seen.remove(typed.lowercase()) }
    fun forgetAll() = seen.clear()

    private fun isKnown(context: Context, word: String, locale: Locale, frequency: (String) -> Int): Boolean {
        val lower = word.lowercase(locale)
        return listOf(word, lower, lower.replaceFirstChar { it.titlecase(locale) }).any { frequency(it) >= 0 } || Colloquial.contains(word, locale)
            || Certainty.isVerbForm(word, locale, frequency) || isWanted(context, word)
    }

    /** Der Nutzer hat eine Verbesserung davon zurückgenommen, er meint es also so. */
    private fun isWanted(context: Context, word: String) = Typos.all(context)[word.lowercase()]?.let { it.to == null } == true

    /** Hat [to] mit [from] einen Tippfehler verbessert? Dann soll [from] auch wieder aus den gelernten Wörtern heraus. */
    @JvmStatic
    fun isFixed(context: Context, from: String, to: String): Boolean =
        !from.equals(to, true) && !isWanted(context, from) && Typos.distance(from.lowercase(), to.lowercase()) <= if (from.length <= 3) 1 else 2

    /** Gibt es ein bekanntes Wort, das höchstens zur Hälfte andere Buchstaben hat? */
    internal fun looksLikeTypo(word: String, offered: List<SuggestedWordInfo>) = offered.any {
        val other = it.mWord.lowercase()
        it.mSourceDict?.mDictType == Dictionary.TYPE_MAIN && !it.isEmoji && it.mScore >= SIMILAR && ' ' !in other && other != word.lowercase()
            && Certainty.distance(word.lowercase(), other) <= (word.length + 1) / 2
    }

    /**
     * Räumt einmal auf, was sich schon angesammelt hat. Was groß geschrieben und oft benutzt ist, bleibt, das sind meist Namen, ebenso alles Zurückgenommene.
     * [post] führt aus, wo auch sonst nach Vorschlägen gesucht wird. Je Wort einmal, damit das Tippen nie darauf wartet.
     */
    @JvmStatic
    fun tidy(context: Context, facilitator: DictionaryFacilitator, suggest: Suggest, keyboard: Keyboard?, post: (Runnable) -> Unit) {
        val prefs = context.prefs()
        if (prefs.getInt(TIDIED, 0) >= TIDY || keyboard == null || !keyboard.mId.element.isAlphabet || !facilitator.hasAtLeastOneInitializedMainDictionary()) return
        prefs.edit { putInt(TIDIED, TIDY) }
        val locale = facilitator.mainLocale
        val history = PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, locale)
        history.readAllWords { words ->
            words.map { it.mWord }.filter { it.length >= 2 && it.all { c -> c.isLetter() || c == '\'' || c == '-' } }.forEach { word ->
                post(Runnable {
                    if (!isKnown(context, word, locale, facilitator::getMainFrequency) && !facilitator.isValidSuggestionWord(word)
                        && !(word.first().isUpperCase() && facilitator.isOwnWord(word)) && looksLikeTypo(word, suggestions(word, suggest, keyboard)))
                        history.forgetWord(word) {}
                })
            }
        }
    }

    private fun suggestions(word: String, suggest: Suggest, keyboard: Keyboard): List<SuggestedWordInfo> {
        val letters = StringUtils.toCodePointArray(word.lowercase())
        val spots = keyboard.getCoordinates(letters)
        val composer = WordComposer()
        letters.forEachIndexed { i, letter ->
            composer.applyProcessedEvent(composer.processEvent(Event.createSoftwareKeypressEvent(letter, letter, 0, CoordinateUtils.xFromArray(spots, i), CoordinateUtils.yFromArray(spots, i), false)))
        }
        val found = suggest.getSuggestedWords(composer, NgramContext.EMPTY_PREV_WORDS_INFO, keyboard, SettingsValuesForSuggestion(false, false), true, SuggestedWords.INPUT_STYLE_TYPING, 0)
        return (0 until found.size()).map { found.getInfo(it) }
    }
}
