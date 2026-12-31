// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import de.reiswienudel.tastatur.MixUps
import de.reiswienudel.tastatur.TouchSpots
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Gemerkt wird, welche Taste man oft statt welcher trifft, und sonst nichts. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class MixUpsTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    @BeforeTest fun reset() {
        latinIME.prefs().edit(commit = true) { clear() }
        MixUps.reset(latinIME)
        load()
    }

    private fun load() = Settings.getInstance().loadSettings(latinIME, Locale.GERMANY, InputAttributes(EditorInfo(), false, latinIME.packageName))
    private fun learn(typed: String, meant: String, times: Int = 1) = repeat(times) { MixUps.learn(latinIME, typed, meant) }
    private fun share(meant: Char, hit: Char) = MixUps.shares()?.invoke(meant, hit) ?: 0f

    @Test fun erst_mehrmals_ist_es_eine_Gewohnheit() {
        learn("nwbel", "Nebel", 2)
        assertEquals(0f, share('e', 'w'), "zweimal kann Zufall sein")
        learn("nwbel", "Nebel")
        assertTrue(share('e', 'w') > 0.1f, "${share('e', 'w')}")
        assertEquals(0f, share('w', 'e'), "umgekehrt nicht")
        assertEquals(0f, share('e', 'e'), "richtig getroffen ist keine Verwechslung")
    }

    @Test fun selten_ist_keine_Gewohnheit() {
        learn("nebel", "Nebel", 60)
        learn("nwbel", "Nebel", 3)
        assertEquals(0f, share('e', 'w'))
    }

    @Test fun nur_was_eindeutig_zusammenpasst_zaehlt() {
        learn("nwbl", "Nebel", 5) // andere Länge
        learn("xwyqk", "Nebel", 5) // fast alles falsch
        learn("nwb-l", "nebel", 5)
        assertEquals(null, MixUps.shares())
    }

    @Test fun neue_Gewohnheiten_verdraengen_alte() {
        learn("nwbel", "Nebel", 80)
        val before = share('e', 'w')
        learn("nrbel", "Nebel", 300)
        assertTrue(share('e', 'w') < before / 2, "vorher $before, jetzt ${share('e', 'w')}")
        assertTrue(share('e', 'r') > share('e', 'w'))
    }

    @Test fun gespeichert_sind_nur_Zaehler_je_Taste() {
        learn("nwbel", "Nebel", 4)
        MixUps.save(latinIME)
        latinIME.protectedPrefs().edit(commit = true) {}
        val stored = latinIME.protectedPrefs().getString(MixUps.ALL, null)!!
        assertFalse("nebel" in stored.lowercase() || "nwbel" in stored)
        val all = MixUps.parse(stored)
        assertEquals(mapOf('e' to 4, 'w' to 4), all['e'])
        assertEquals(all.keys.sorted(), all.keys.toList(), "nicht in der Reihenfolge, in der getippt wurde")
        assertEquals(emptyMap(), MixUps.parse("kaputt"))
        assertEquals(mapOf('e' to emptyMap()), MixUps.parse("""{"e":{"w":-3,"xy":4,"1":2},"ab":{"c":3}}"""))
    }

    @Test fun ausschalten_und_loeschen() {
        learn("nwbel", "Nebel", 5)
        MixUps.save(latinIME)
        MixUps.reset(latinIME)
        assertEquals(null, MixUps.shares())
        assertEquals(null, latinIME.protectedPrefs().getString(MixUps.ALL, null))
        latinIME.prefs().edit(commit = true) { putBoolean(TouchSpots.ON, false) }
        load()
        learn("nwbel", "Nebel", 5)
        assertEquals(null, MixUps.shares(), "derselbe Schalter wie bei den Fingern")
    }
}
