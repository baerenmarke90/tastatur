// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.protectedPrefs
import java.util.Locale

/**
 * Suggests the next two words at once, but only from what the user has written before, or from a set phrase.
 * Measured with 303 places in everyday sentences: from the dictionary alone both words were never right, from learned phrases in 3 of 4 cases.
 */
object TwoWords {
    const val ON = "two_words"
    const val ON_BY_DEFAULT = true
    private const val BLOCKED = "blocked_word_pairs"
    private const val MAX_BLOCKED = 200
    /** In the strip there is not enough room for more. */
    private const val MAX_LENGTH = 24
    /** Scores of learned words are the share of this word after the words before it, 255 is always. */
    private const val MIN_FIRST = 200
    private const val MIN_SECOND = 230
    /** Third place: the most likely single words stay where they were. */
    private const val PLACE = 2
    /** The middle of the strip, for a set phrase after a word that hardly leaves a choice, unless the user usually writes something else here. */
    private const val MIDDLE = 0

    /** [next] are the suggestions for the next word, [after] gives those for any other context. */
    fun add(suggestions: MutableList<SuggestedWordInfo>, next: Collection<SuggestedWordInfo>, context: NgramContext, locale: Locale, learned: Boolean,
            after: (NgramContext) -> Collection<SuggestedWordInfo>) {
        if (!context.isValid) return
        val blocked = blocked()
        fun SuggestedWordInfo.fits() = mWord.length <= MAX_LENGTH && mWord.lowercase(locale) !in blocked && suggestions.none { it.mWord.equals(mWord, true) }
        val pair = (if (learned) learned(next, context, after) else null)?.takeIf { it.fits() }
        if (pair != null) return suggestions.add(minOf(PLACE, suggestions.size), pair)
        val phrase = phrase(context, locale)?.let { info(it, Dictionary.DICTIONARY_HARDCODED) }?.takeIf { it.fits() } ?: return
        val habit = learned && suggestions.firstOrNull()?.let { it.isLearned && it.mScore >= MIN_FIRST } == true
        val expected = Phrases.isExpectedAfter(context.extractPrevWordsContextArray().last().lowercase(locale))
        suggestions.add(if (expected && !habit) MIDDLE else minOf(PLACE, suggestions.size), phrase)
    }

    private fun learned(next: Collection<SuggestedWordInfo>, context: NgramContext, after: (NgramContext) -> Collection<SuggestedWordInfo>) =
        next.filter { it.isLearned && it.mScore >= MIN_FIRST }.take(2).mapNotNull { first ->
            after(context.getNextNgramContext(NgramContext.WordInfo(first.mWord))).firstOrNull { it.isLearned && it.mScore >= MIN_SECOND }?.let { first to it }
        }.maxByOrNull { (first, second) -> first.mScore + second.mScore }?.let { (first, second) -> info("${first.mWord} ${second.mWord}", first.mSourceDict) }

    private val SuggestedWordInfo.isLearned get() = mSourceDict?.mDictType == Dictionary.TYPE_USER_HISTORY && ' ' !in mWord && !isEmoji

    internal fun phrase(context: NgramContext, locale: Locale): String? {
        // the last one is the word right before the cursor, "<S>" is the beginning of a sentence
        val before = context.extractPrevWordsContextArray().map { it.lowercase(locale) }
        return Phrases.after(before.filter { it != START }, NgramContext.BEGINNING_OF_SENTENCE_TAG.lowercase(locale) in before, locale)
    }
    private val START = NgramContext.BEGINNING_OF_SENTENCE_TAG.lowercase(Locale.ROOT)

    private fun info(words: String, from: Dictionary) = SuggestedWordInfo(words, "", 0, SuggestedWordInfo.KIND_PREDICTION, from,
        SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)

    private fun blocked(): Set<String> = try {
        Settings.getCurrentContext()?.protectedPrefs()?.getStringSet(BLOCKED, null).orEmpty()
    } catch (_: Exception) { // device still locked
        emptySet()
    }

    /** The user has removed this suggestion. */
    @JvmStatic
    fun block(context: Context, words: String) = context.protectedPrefs().edit { putStringSet(BLOCKED, (blocked().toList().takeLast(MAX_BLOCKED - 1) + words.lowercase()).toSet()) }

    /** Forgetting a word also forgets the pairs it is in, without a word all of them. */
    fun forget(context: Context, word: String?) = context.protectedPrefs().edit {
        val rest = if (word == null) emptySet() else blocked().filterNot { word.lowercase() in it.split(' ') }.toSet()
        if (rest.isEmpty()) remove(BLOCKED) else putStringSet(BLOCKED, rest)
    }
}
