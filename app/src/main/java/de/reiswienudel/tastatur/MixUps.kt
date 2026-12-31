// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.protectedPrefs
import kotlinx.serialization.json.Json

/**
 * Welche Taste jemand oft statt welcher trifft. Wer beim „e“ ständig das „w“ erwischt, meint mit „lwswn“ ziemlich sicher „lesen“, auch wenn zwei Buchstaben falsch sind.
 * Gemerkt wird je Paar von Tasten nur, wie oft das vorkam, nie ein Wort. Gehört zu [TouchSpots] und hat denselben Schalter.
 * Die Zahlen sind mit tools/autokorrektur/Muster.java gemessen, dort steht dieselbe Regel.
 */
object MixUps {
    internal const val ALL = "mix_ups"

    /** Seltener ist es Zufall. */
    internal const val OFTEN = 3
    internal const val SHARE = 0.06f
    /** Bei wenigen Treffern zählt der Anteil weniger. */
    private const val DOUBT = 6
    /** Danach zählt alles Bisherige nur noch halb, denn man gewöhnt sich um. */
    internal const val MOST = 200

    private var text: String? = null
    private var changed = false
    /** gemeinter Buchstabe → getroffener Buchstabe → wie oft */
    private val counts = HashMap<Char, HashMap<Char, Int>>()

    private fun load(context: Context) {
        try {
            val stored = context.protectedPrefs().getString(ALL, null).orEmpty()
            if (stored == text) return
            text = stored
            changed = false
            counts.clear()
            parse(stored).forEach { (meant, hits) -> counts[meant] = HashMap(hits) }
        } catch (_: Exception) {
            // Gerät noch gesperrt: dann hilft es eben noch nicht
        }
    }

    internal fun parse(text: String): Map<Char, Map<Char, Int>> = if (text.isEmpty()) emptyMap() else try {
        Json.decodeFromString<Map<String, Map<String, Int>>>(text).filterKeys { it.isLetter() }.map { (meant, hits) ->
            meant.single() to hits.filter { (hit, count) -> hit.isLetter() && count in 1..MOST }.mapKeys { it.key.single() }
        }.toMap()
    } catch (_: IllegalArgumentException) {
        emptyMap()
    }

    private fun String.isLetter() = length == 1 && single().isLetter()

    /** Beim Verlassen des Textfelds, nicht bei jedem Wort. */
    @JvmStatic
    @Synchronized
    fun save(context: Context) {
        if (!changed) return
        try {
            val new = Json.encodeToString(counts.toSortedMap().map { (meant, hits) -> "$meant" to hits.toSortedMap().mapKeys { "${it.key}" } }.toMap())
            context.protectedPrefs().edit { putString(ALL, new) }
            text = new
            changed = false
        } catch (_: Exception) {
            // Gerät noch gesperrt: dann eben später
        }
    }

    @Synchronized
    fun reset(context: Context) {
        context.protectedPrefs().edit { remove(ALL) }
        counts.clear()
        text = ""
        changed = false
    }

    /** Getippt war [typed], gemeint [meant]. Nur bei gleicher Länge ist klar, welche Taste zu welchem Buchstaben gehört. */
    @JvmStatic
    @Synchronized
    fun learn(context: Context, typed: String, meant: String) {
        if (Settings.getValues()?.mAdaptTouch != true) return
        val from = typed.lowercase()
        val to = meant.lowercase()
        if (from.length < 2 || from.length != to.length || !(from + to).all { it.isLetter() } || from.indices.count { from[it] != to[it] } > maxOf(1, from.length / 2)) return
        load(context)
        for (i in to.indices) {
            val hits = counts.getOrPut(to[i]) { HashMap() }
            hits[from[i]] = (hits[from[i]] ?: 0) + 1
            if (hits.values.sum() > MOST) {
                hits.replaceAll { _, count -> count / 2 }
                hits.values.removeAll { it == 0 }
            }
        }
        changed = true
    }

    /** Wie oft statt des ersten Buchstabens der zweite kam, als Anteil. 0 heißt: kommt nicht oft genug vor. null, wenn noch gar nichts gelernt ist. */
    @Synchronized
    fun shares(): ((Char, Char) -> Float)? {
        load(Settings.getCurrentContext() ?: return null)
        val known = HashMap<Pair<Char, Char>, Float>()
        counts.forEach { (meant, hits) ->
            val all = hits.values.sum() + DOUBT
            hits.forEach { (hit, count) -> if (hit != meant && count >= OFTEN && count >= SHARE * all) known[meant to hit] = count / all.toFloat() }
        }
        return if (known.isEmpty()) null else { meant, hit -> known[meant to hit] ?: 0f }
    }
}
