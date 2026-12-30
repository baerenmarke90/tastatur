// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import kotlinx.serialization.json.Json

/** Wer [from] tippt, bekommt [to]. */
data class Replacement(val from: String, val to: String)

/** Die Textersetzung: ersetzt sofort beim letzten Zeichen, ohne Leertaste. Eingebaut ist sie in InputLogic. */
object Replacements {
    const val MIN_LENGTH = 2 // ein einzelnes Zeichen ließe sich sonst nicht mehr tippen
    const val MAX_LENGTH = 20

    /** Zusatz am Eingabefeld, der die Ersetzung dort abschaltet. Davor steht der Paketname. */
    const val OFF_IN_FIELD = "noTextReplacement"

    internal const val ON = "text_replacement"
    internal const val ALL = "text_replacements"

    val standard = listOf(
        ":)" to "🙂", ":-)" to "🙂", ";)" to "😉", ";-)" to "😉", ":D" to "😃", ":-D" to "😃", "xD" to "😆", "XD" to "😆",
        ":(" to "🙁", ":-(" to "🙁", ":'(" to "😢", ":P" to "😛", ":p" to "😛", ":-P" to "😛", ":O" to "😮", ":*" to "😘", ":|" to "😐", ":/" to "😕", "<3" to "❤️",
    ).map { (from, to) -> Replacement(from, to) }

    private var read: Pair<String, List<Replacement>>? = null

    fun isOn(context: Context) = context.prefs().getBoolean(ON, true)

    fun setOn(context: Context, on: Boolean) = context.prefs().edit { putBoolean(ON, on) }

    /** Eigene Texte können persönlich sein. Darum liegen sie im Speicher, der erst nach dem Entsperren aufgeht. */
    fun all(context: Context): List<Replacement> {
        val text = context.protectedPrefs().getString(ALL, null) ?: return standard
        read?.let { (known, list) -> if (known == text) return list }
        val list = try {
            Json.decodeFromString<Map<String, String>>(text).map { Replacement(it.key, it.value) }
        } catch (_: IllegalArgumentException) {
            standard
        }
        read = text to list
        return list
    }

    fun save(context: Context, all: List<Replacement>) =
        context.protectedPrefs().edit { putString(ALL, Json.encodeToString(all.associate { it.from to it.to })) }

    fun reset(context: Context) = context.protectedPrefs().edit { remove(ALL) }

    /** Was ersetzt wird, wenn nach [before] das Zeichen [typed] kommt. Passen mehrere, gilt die längste. */
    @JvmStatic
    fun find(context: Context, before: CharSequence, typed: Int): Replacement? = try {
        if (isOn(context)) find(all(context), before.toString() + String(Character.toChars(typed))) else null
    } catch (_: Exception) { // Gerät noch gesperrt oder Einstellung kaputt: tippen geht vor
        null
    }

    /** Am Satzanfang schreibt die Tastatur von selbst groß. „mfg“ gilt darum auch als „Mfg“. Eingesetzt wird der Text genau so, wie er eingetragen ist. */
    fun find(all: List<Replacement>, text: String) = (all + all.map { it.copy(from = it.from.replaceFirstChar(Char::uppercaseChar)) })
        .filter { text.endsWith(it.from) && mayStartHere(text, it.from) }.maxByOrNull { it.from.length }

    /** Direkt nach einem Buchstaben oder einer Ziffer gelten nur reine Satzzeichen wie „:)“. Sonst träfe es auch „Re:Oma“, „x<30“ und „http:/“. */
    private fun mayStartHere(text: String, from: String): Boolean {
        val start = text.length - from.length
        if (start == 0 || !Character.isLetterOrDigit(text.codePointBefore(start))) return true
        return from.none { it.isLetterOrDigit() || it == '/' }
    }

    fun mayAdd(from: String, to: String, others: List<Replacement>) =
        from.length >= MIN_LENGTH && to.isNotBlank() && others.none { it.from == from } && inTheWayOf(from, others) == null

    /** Die Ersetzung, die [from] zuvorkommt: Wer „:)“ ersetzt, kommt nie bis „:))“. */
    fun inTheWayOf(from: String, others: List<Replacement>) = (1 until from.length).firstNotNullOfOrNull { find(others, from.take(it)) }
}
