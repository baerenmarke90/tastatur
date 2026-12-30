// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary

/** Names of installed apps are only offered. A typo never becomes the name of an app by itself, and names made of ordinary words change nothing. */
object AppNames {
    private val SuggestedWordInfo.isAppName get() = mSourceDict?.mDictType == Dictionary.TYPE_APPS

    /** Must come before anything looks at the first suggestion, because that is what the typed word is corrected to. */
    fun onlySuggest(suggestions: MutableList<SuggestedWordInfo>, typed: String) {
        if (suggestions.none { it.isAppName }) return
        // "Die Zeit" is an app, but "die" and "Zeit" are ordinary words
        val words = suggestions.filterNot { it.isAppName }.mapTo(HashSet()) { it.mWord.lowercase() }
        suggestions.removeAll { it.isAppName && it.mWord.lowercase() in words }
        val first = suggestions.firstOrNull { !it.mWord.equals(typed) } ?: return
        if (!first.isAppName || first.mWord.equals(typed, true)) return // only written differently, like "youtube" and "YouTube"
        val instead = suggestions.indexOfFirst { !it.isAppName && it.mWord != typed }
        if (instead >= 0) suggestions.add(suggestions.indexOf(first), suggestions.removeAt(instead))
    }

    /** If there is nothing but names of apps, the typed word stays. */
    fun forbidsCorrection(first: SuggestedWordInfo?, typed: String) = first != null && first.isAppName && !first.mWord.equals(typed, true)
}
