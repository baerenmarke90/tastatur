// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard

import android.view.inputmethod.EditorInfo
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Was beim Gedrückthalten kommt, Taste für Taste. Die ganze Liste steht in docs/gedrueckt-halten.md. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class LongPressTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    private fun keys(locale: Locale, layout: String, element: KeyboardElement = KeyboardElement.ALPHABET): List<List<Key>> {
        val params = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any) = KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(params, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, layout, true)))
        set("keyboardWidth", 500)
        set("keyboardHeight", 300)
        // am fertigen Aufbau, denn doppelte Zeichen fallen erst dort weg
        val keyboard = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE)).load(KeyboardId(element, params)).build()
        return keyboard.sortedKeys.filterNot { it.isSpacer }.groupBy { it.y }.toSortedMap().values.map { row -> row.sortedBy { it.x } }
    }

    private fun Key.held() = popupKeys.orEmpty().map { it.mLabel ?: it.mIconName ?: "${it.mCode}" }
    private fun List<List<Key>>.key(label: String) = flatten().single { it.label == label }

    private val german by lazy { keys(Locale.GERMANY, "qwertz+") }
    private val english by lazy { keys(Locale.US, "qwerty") }

    /** ä, ö und ü haben eigene Tasten, also steht auf u und o die Ziffer. ß hat keine und kommt darum zuerst. */
    @Test fun Umlaute_stehen_nirgends_doppelt() {
        mapOf("a" to "@", "o" to "9", "u" to "7", "s" to "ß").forEach { (key, first) -> assertEquals(first, german.key(key).held().first(), key) }
        listOf("ä", "ö", "ü").forEach { umlaut -> assertTrue(german.flatten().none { umlaut in it.held() }, umlaut) }
        val without = keys(Locale.GERMANY, "qwertz")
        mapOf("a" to "ä", "o" to "ö", "u" to "ü", "s" to "ß").forEach { (key, first) -> assertEquals(first, without.key(key).held().first(), "ohne eigene Tasten $key") }
        listOf("ä", "ö", "ü").forEach { umlaut -> assertTrue(english.flatten().any { umlaut in it.held() }, umlaut) }
        assertTrue("ß" in english.key("s").held())
    }

    @Test fun die_oberste_Reihe_hat_die_Ziffern() {
        mapOf("Deutsch" to ("qwertzuiop" to german), "Englisch" to ("qwertyuiop" to english)).forEach { (language, row) ->
            row.first.forEachIndexed { index, letter ->
                val held = row.second.key("$letter").held()
                assertEquals("${(index + 1) % 10}", held.first(), "$language $letter: $held")
            }
        }
    }

    @Test fun Akzente_und_Euro_sind_erreichbar() {
        listOf(german, english).forEach { keys ->
            assertTrue(keys.key("e").held().containsAll(listOf("é", "è", "ê", "€")), "${keys.key("e").held()}")
            assertTrue(keys.key("n").held().contains("ñ") && keys.key("c").held().contains("ç"))
        }
    }

    /** Der kleine Hinweis zeigt genau das, was Halten und Loslassen schreibt. */
    @Test fun der_Hinweis_stimmt() = (german + english).flatten().filter { it.label?.length == 1 && it.label!![0].isLetter() && it.held().isNotEmpty() }.forEach {
        assertEquals(it.held().first(), it.hintLabel, "${it.label}")
    }

    @Test fun die_Liste_in_den_Unterlagen_stimmt() {
        val text = buildString {
            append("# Was beim Gedrückthalten kommt\n\nErzeugt von `LongPressTest`, ohne eigene Zahlenreihe. Das erste Zeichen steht klein auf der Taste. Halten und loslassen schreibt es, für die anderen rutscht der Finger hinüber.\n")
            listOf("Deutsch" to german, "Englisch" to english).forEach { (name, keys) ->
                append("\n## $name\n\n| Taste | Beim Halten |\n|---|---|\n")
                keys.flatten().filter { it.held().any(String::isNotBlank) }.forEach {
                    val shown = it.held().filter { label -> label.isNotBlank() }.joinToString(" ").replace("|", "\\|")
                    append("| ${it.label ?: it.iconName} | $shown |\n")
                }
            }
        }
        File("build/gedrueckt-halten.md").apply { parentFile!!.mkdirs() }.writeText(text)
        assertEquals(text, File("../docs/gedrueckt-halten.md").readText(), "neu erzeugt in app/build/gedrueckt-halten.md, nach docs/ kopieren")
    }
}
