// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Welche Emojis zu welchem Wort gehören, für eine Sprache. Je Zeile: Emoji, Name, Wörter dazu, getrennt durch Tabulator und „|“.
 * Die Listen erzeugt tools/emoji_woerter.py aus den Daten von Unicode.
 */
class EmojiWords(lines: Sequence<String>) {
    private class Entry(val emoji: String, val name: String, val words: List<String>)

    private val entries = lines.mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size < 3) null else Entry(parts[0], parts[1], (listOf(parts[1]) + parts[2].split('|')).map { it.lowercase() }.filter { it.isNotEmpty() }.distinct())
    }.toList()
    private val names = entries.associate { plain(it.emoji) to it.name }
    private val byWord = HashMap<String, MutableList<Entry>>().also { map ->
        entries.forEach { entry -> entry.words.forEach { map.getOrPut(it) { ArrayList(2) }.add(entry) } }
    }

    fun nameOf(emoji: String) = names[plain(emoji)]

    /** Beim Tippen: nur ganze Wörter. Zuerst, was genau so heißt, dann was es im Namen hat, dann was am wenigsten anderes bedeutet. */
    fun forWord(word: String): List<String> {
        val key = word.lowercase()
        if (key.length < 3 || key in everyday) return emptyList()
        return byWord[key].orEmpty().sortedWith(compareBy({ it.words.first() != key }, { key !in it.words.first() }, { it.words.size })).map { it.emoji }
    }

    /** In der Suche: Jedes Wort muss passen, der Anfang genügt. */
    fun search(text: String): List<String> {
        val terms = text.lowercase().split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        return entries.mapNotNull { entry ->
            val ranks = terms.map { term ->
                when {
                    entry.words.first() == term -> 0
                    entry.words.first().startsWith(term) -> 1
                    term in entry.words -> 2
                    entry.words.any { it.startsWith(term) } -> 3
                    entry.words.any { " $term" in it || "-$term" in it } -> 4
                    else -> return@mapNotNull null
                }
            }
            entry to ranks.sum()
        }.sortedBy { it.second }.map { it.first.emoji }
    }

    companion object {
        private const val FOLDER = "emoji_words"

        /** Wörter, die in jedem zweiten Satz stehen. Ein Emoji dazu würde nur stören, in der Suche gelten sie. */
        private val everyday = setOf(
            "alle", "auf", "aus", "bei", "das", "der", "die", "ein", "eine", "für", "ich", "ihr", "kein", "mag", "mal", "mit", "nach", "nicht", "noch", "oder", "ohne", "sehr", "sein", "sie", "und",
            "unter", "von", "vor", "war", "was", "wer", "wie", "wir", "wo", "zum", "zur", "über",
            "act", "all", "and", "ask", "back", "bit", "can", "down", "for", "from", "get", "got", "have", "his", "her", "how", "just", "not", "off", "out", "over", "that", "the", "this", "under",
            "very", "what", "when", "who", "why", "with", "you",
        )
        private val loaded = ConcurrentHashMap<String, EmojiWords>()
        private val loading = ConcurrentHashMap.newKeySet<String>()

        // Dasselbe Emoji gibt es mit und ohne den unsichtbaren Zusatz „bitte bunt“.
        private fun plain(emoji: String) = emoji.replace("\uFE0F", "")

        @JvmStatic
        fun exists(context: Context, language: String) = "$language.txt" in context.assets.list(FOLDER).orEmpty()

        /** Lädt im Hintergrund, damit das Tippen nie darauf wartet. */
        @JvmStatic
        fun prepare(context: Context, language: String) {
            if (loaded.containsKey(language) || !loading.add(language)) return
            val assets = context.applicationContext.assets
            ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
                try {
                    if ("$language.txt" in assets.list(FOLDER).orEmpty())
                        loaded[language] = assets.open("$FOLDER/$language.txt").bufferedReader().useLines { EmojiWords(it) }
                } catch (e: Exception) {
                    Log.e("EmojiWords", "can't load list", e)
                } finally {
                    loading -= language
                }
            }
        }

        /** null, solange noch geladen wird oder es für die Sprache keine Liste gibt. */
        @JvmStatic
        fun get(language: String): EmojiWords? = loaded[language]
    }
}
