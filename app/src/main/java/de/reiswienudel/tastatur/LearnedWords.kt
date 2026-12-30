// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import helium314.keyboard.latin.dictionary.ExpandableBinaryDictionary
import helium314.keyboard.latin.personalization.PersonalizationHelper
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/** Ein Wort, das sich die Tastatur beim Tippen gemerkt hat. [lastUsed] in Sekunden seit 1970. */
data class LearnedWord(val word: String, val locale: Locale, val lastUsed: Int)

/** Zugang zu den gelernten Wörtern. Sie liegen je Sprache in einem eigenen Wörterbuch auf diesem Gerät, die Sicherung durch Android nimmt sie mit, siehe [AndroidBackup]. */
object LearnedWords {
    private const val START = "UserHistoryDictionary."
    private const val END = ".dict"

    /** Auch Sprachen, die nicht mehr eingeschaltet sind: Ihre Wörter liegen ja noch da. */
    private fun locales(context: Context) = context.filesDir.list().orEmpty()
        .filter { it.startsWith(START) && it.endsWith(END) }
        .map { Locale.forLanguageTag(it.removePrefix(START).removeSuffix(END)) }
        .filter { it.language.isNotEmpty() }.distinct()

    // Dieselben Wörterbücher, die auch die Tastatur benutzt. Zwei nebeneinander würden sich gegenseitig überschreiben.
    private fun dictionary(context: Context, locale: Locale): ExpandableBinaryDictionary =
        PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, locale)

    /** Zuletzt Benutztes zuerst. */
    suspend fun read(context: Context) = locales(context).flatMap { locale ->
        suspendCoroutine { next ->
            dictionary(context, locale).readAllWords { words -> next.resume(words.map { LearnedWord(it.mWord, locale, it.mProbabilityInfo.mTimestamp) }) }
        }
    }.sortedWith(compareByDescending<LearnedWord> { it.lastUsed }.thenBy { it.word })

    /** Auch die Tippfehler, die zu diesem Wort verbessert wurden, sonst käme es darüber wieder herein. */
    suspend fun forget(context: Context, word: LearnedWord) = suspendCoroutine { next ->
        Typos.forgetTarget(context, word.word)
        TwoWords.forget(context, word.word)
        LearnedTypos.forget(word.word)
        dictionary(context, word.locale).forgetWord(word.word) { next.resume(Unit) }
    }

    fun forgetAll(context: Context) {
        Typos.forgetTarget(context, null)
        TwoWords.forget(context, null)
        LearnedTypos.forgetAll()
        locales(context).forEach { dictionary(context, it).clear() }
    }
}
