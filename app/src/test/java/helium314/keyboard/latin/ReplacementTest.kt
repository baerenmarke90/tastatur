// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import de.reiswienudel.tastatur.Replacement
import de.reiswienudel.tastatur.Replacements
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Die Textersetzung beim Tippen: sofort beim letzten Zeichen, mit der Zurücktaste direkt danach wieder rückgängig. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowHandler::class,
    LearnedWords::class,
])
class ReplacementTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val text get() = ShadowInputMethodService.text

    @BeforeTest fun start() {
        LearnedWords.all.clear()
        Queue.clear()
        latinIME.prefs().edit { clear() }
        Replacements.reset(latinIME)
        open()
    }

    private fun open(type: Int = InputType.TYPE_CLASS_TEXT, fieldOptions: String? = null) {
        ShadowInputMethodService.reset()
        ShadowInputMethodService.currentInputType = type
        val info = EditorInfo().apply {
            inputType = type
            privateImeOptions = fieldOptions
        }
        latinIME.mHandler.onStartInput(info, false)
        latinIME.mHandler.onStartInputView(info, false)
        Queue.work(latinIME)
        latinIME.mSettings.loadSettings(latinIME, java.util.Locale.ENGLISH, InputAttributes(info, false, latinIME.packageName))
    }

    private fun write(text: String) = text.forEach {
        latinIME.onEvent(Event.createEventForCodePointFromUnknownSource(it.code))
        Queue.work(latinIME)
    }

    private fun back(repeat: Boolean = false) {
        latinIME.onEvent(Event.createSoftwareKeypressEvent(Event.NOT_A_CODE_POINT, KeyCode.DELETE, 0, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, repeat))
        Queue.work(latinIME)
    }

    @Test fun jeder_mitgelieferte_Smiley_kommt_sofort_und_geht_wieder_zurueck() = Replacements.standard.forEach { (from, to) ->
        open()
        write("hello ")
        write(from.dropLast(1))
        assertEquals("hello ${from.dropLast(1)}", text)
        write(from.takeLast(1))
        assertEquals("hello $to", text)
        back()
        assertEquals("hello $from", text)
        back()
        assertEquals("hello ${from.dropLast(1)}", text, "danach löscht die Taste wie immer")
    }

    @Test fun direkt_am_Wort_und_mehrmals_hintereinander() {
        write("hello:):D")
        assertEquals("hello🙂😃", text)
        back()
        assertEquals("hello🙂:D", text)
    }

    @Test fun nach_dem_Rueckgaengigmachen_bleibt_es_stehen() {
        write(":)")
        back()
        write(" ok")
        assertEquals(":) ok", text)
    }

    @Test fun nur_direkt_danach_geht_es_zurueck() {
        write(":)a")
        back()
        assertEquals("🙂", text)
        back()
        assertEquals("", text, "jetzt ist es ein gewöhnliches Emoji")
    }

    /** Wer die Taste gedrückt hält, will löschen. */
    @Test fun gehalten_loescht_die_Taste() {
        write("a:)")
        back(repeat = true)
        assertEquals("a", text)
    }

    @Test fun Adressen_und_Woerter_bleiben_heil() {
        write("http://a.de maxD x<30 Re:Oma ")
        assertEquals("http://a.de maxD x<30 Re:Oma ", text)
    }

    @Test fun eigene_Kuerzel() {
        Replacements.save(latinIME, listOf(Replacement("mfg", "Mit freundlichen Grüßen\nAnna")))
        write("mf")
        assertEquals("mf", text)
        write("g")
        assertEquals("Mit freundlichen Grüßen\nAnna", text)
        back()
        assertEquals("mfg", text)
        write(" :)")
        assertEquals("mfg :)", text, "die mitgelieferten sind weg")
        assertEquals(listOf<String>(), LearnedWords.all.filter { "Grüßen" in it })
    }

    @Test fun ausgeschaltet_passiert_nichts() {
        Replacements.setOn(latinIME, false)
        write(":)")
        assertEquals(":)", text)
    }

    /** Ein Passwort darf sich nie von selbst ändern, eine Adresse auch nicht. */
    @Test fun in_Feldern_fuer_Passwoerter_und_Adressen_nie() {
        listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI,
        ).forEach {
            open(InputType.TYPE_CLASS_TEXT or it)
            write("a:)")
            assertEquals("a:)", text, "$it")
        }
        open(fieldOptions = "${latinIME.packageName}.${Replacements.OFF_IN_FIELD}")
        write(":)")
        assertEquals(":)", text, "das Feld, in dem man Kürzel einträgt")
    }

    @Test fun das_laengste_Kuerzel_gilt_und_unerreichbare_fallen_auf() {
        val all = listOf(Replacement("-)", "a"), Replacement(":-)", "b"))
        assertEquals("b", Replacements.find(all, "x :-)")?.to)
        assertEquals(":)", Replacements.inTheWayOf(":))", Replacements.standard)?.from)
        val own = listOf(Replacement("lg", "liebe Grüße"), Replacement("mfg", "mit freundlichen Grüßen"), Replacement("Mfg", "genau so"))
        assertEquals(Replacement("Lg", "liebe Grüße"), Replacements.find(own, "Lg"), "großer Satzanfang")
        assertEquals("genau so", Replacements.find(own, "Mfg")?.to, "der eigene Eintrag geht vor")
        assertEquals(null, Replacements.find(own, "LG"))
        assertEquals(null, Replacements.inTheWayOf(":]", Replacements.standard))
    }

    /** Kein mitgeliefertes Kürzel steht einem anderen im Weg. */
    @Test fun alle_mitgelieferten_sind_erreichbar() = Replacements.standard.forEach {
        assertEquals(null, Replacements.inTheWayOf(it.from, Replacements.standard - it), it.from)
    }
}
