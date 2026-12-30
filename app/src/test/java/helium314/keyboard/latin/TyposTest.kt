// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import de.reiswienudel.tastatur.CorrectionStrength
import de.reiswienudel.tastatur.Typo
import de.reiswienudel.tastatur.TypoWatcher
import de.reiswienudel.tastatur.Typos
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Was die Tastatur aus den eigenen Verbesserungen lernt, und was sie auf keinen Fall lernen darf. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowHandler::class,
])
class TyposTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    @BeforeTest fun reset() {
        latinIME.prefs().edit { clear() }
        Typos.forgetAll(latinIME)
        open()
    }

    private fun open(options: Int = 0, type: Int = TEXT) {
        ShadowInputMethodService.reset()
        ShadowInputMethodService.currentInputType = type
        ShadowInputMethodService.currentImeOptions = options
        Queue.clear()
        val info = EditorInfo().apply { inputType = type; imeOptions = options }
        latinIME.mHandler.onStartInput(info, false)
        latinIME.mHandler.onStartInputView(info, false)
        Queue.work(latinIME)
        latinIME.mSettings.loadSettings(latinIME, java.util.Locale.ENGLISH, InputAttributes(info, false, latinIME.packageName))
    }

    private fun write(text: String) = text.forEach {
        latinIME.onEvent(Event.createEventForCodePointFromUnknownSource(it.code))
        Queue.work(latinIME)
    }

    private fun delete(times: Int) = repeat(times) {
        latinIME.onEvent(Event.createSoftwareKeypressEvent(Event.NOT_A_CODE_POINT, KeyCode.DELETE, 0, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false))
        Queue.work(latinIME)
    }

    private fun known() = Typos.all(latinIME).values.map { Triple(it.from, it.to, it.count) }

    @Test fun zweimal_verbessert_ist_gelernt() {
        write("hello wiso ")
        delete(5)
        write("wieso ")
        assertEquals("hello wieso ", ShadowInputMethodService.text)
        assertEquals(listOf(Triple("wiso", "wieso", 1)), known())
        assertNull(Typos.find("wiso"), "einmal kann Zufall sein")
        assertTrue(Typos.isTypo("Wiso"), "vorgeschlagen wird es trotzdem nicht mehr")
        assertFalse(Typos.isTypo("wieso"))
        write("wiso ")
        delete(5)
        write("wieso ")
        assertEquals("wieso", Typos.find("wiso")?.to)
        assertEquals("Wieso", Typos.find("Wiso")?.to, "am Satzanfang groß")
    }

    private fun correctTwice() = repeat(2) {
        write("wiso ")
        delete(5)
        write("wieso ")
    }

    /** Tippt mit dem Finger an eine Stelle im Text. */
    private fun cursorTo(position: Int) {
        val before = ShadowInputMethodService.selectionStart
        ShadowInputMethodService.selectionStart = position
        ShadowInputMethodService.selectionEnd = position
        latinIME.onUpdateSelection(before, before, position, position, ShadowInputMethodService.composingStart, ShadowInputMethodService.composingEnd)
        Queue.work(latinIME)
    }

    @Test fun mit_dem_Cursor_mitten_im_Wort_verbessert() {
        write("wiso hello ")
        cursorTo(2)
        write("e")
        cursorTo(12)
        assertEquals("wieso hello ", ShadowInputMethodService.text)
        assertEquals(listOf(Triple("wiso", "wieso", 1)), known())
        write("nixcht ")
        cursorTo(15)
        delete(1)
        cursorTo(18)
        assertEquals("wieso hello nicht ", ShadowInputMethodService.text)
        assertEquals(Triple("nixcht", "nicht", 1), known().last())
        cursorTo(8)
        cursorTo(18)
        assertEquals(2, known().size, "nur hineingesehen")
    }

    /** Alle Dateien der App, in denen das falsch geschriebene Wort steht. */
    private fun filesWithTypo(): List<String> {
        latinIME.protectedPrefs().edit(commit = true) {} // was noch unterwegs ist, erst schreiben
        latinIME.prefs().edit(commit = true) {}
        return File(latinIME.applicationInfo.dataDir).walk().filter { it.isFile && "wiso" in it.readBytes().toString(Charsets.ISO_8859_1) }.map { it.name }.toList()
    }

    /** Nicht nur die Anzeige zählt: In keiner Datei der App darf etwas davon stehen. */
    @Test fun aus_privaten_Feldern_und_Passwoertern_landet_nichts_in_einer_Datei() {
        listOf(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING to TEXT, 0 to (TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD), 0 to (TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)).forEach { (options, type) ->
            open(options, type)
            correctTwice()
            assertEquals(emptyList(), known(), "$type")
            assertEquals(emptyList(), filesWithTypo(), "$type")
        }
        // Gegenprobe: In einem gewöhnlichen Feld findet dieselbe Suche etwas
        open()
        correctTwice()
        assertEquals(1, filesWithTypo().size)
        Typos.forgetAll(latinIME)
        assertEquals(emptyList(), filesWithTypo(), "vergessen heißt auch aus der Datei")
    }

    @Test fun ausgeschaltetes_Lernen_macht_nur_Pause() {
        correctTwice()
        latinIME.prefs().edit { putBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, false) }
        open()
        assertEquals(listOf(Triple("wiso", "wieso", 2)), known(), "nichts gelöscht")
        write("acuh ")
        delete(5)
        write("auch ")
        assertEquals(1, known().size, "nichts dazu")
    }

    @Test fun die_naechste_Nachricht_ist_keine_Verbesserung() {
        write("wiso ")
        open()
        write("wieso ")
        assertEquals(emptyList(), known())
    }

    @Test fun zurueckgenommen_bleibt_wie_getippt_bis_man_es_selbst_verbessert() {
        Typos.leave(latinIME, "Nix")
        assertEquals(Typo("nix", null, 1, 0), Typos.find("nix")?.copy(time = 0))
        repeat(Typos.NEEDED) { Typos.corrected(latinIME, "nix", "nichts") }
        assertEquals("nichts", Typos.find("nix")?.to)
        Typos.forget(latinIME, Typos.find("nix")!!)
        assertNull(Typos.find("nix"))
    }

    private fun fixes(vararg to: String, days: Int = 0) = to.forEach { Typos.corrected(latinIME, "wri", it, START + days * DAY) }
    private fun result() = Typos.find("wri")?.to

    @Test fun ein_Ausreisser_wirft_nichts_um_eine_neue_Gewohnheit_schon() {
        fixes("wir", "wir", "wir")
        fixes("wird")
        assertEquals("wir", result(), "einmal anders")
        assertEquals(listOf("wird"), Typos.find("wri")!!.others.map { it.to })
        Typos.forgetAll(latinIME)
        repeat(20) { fixes("wir") }
        assertEquals(Typos.MOST, Typos.find("wri")!!.count)
        repeat(5) { fixes("wird") }
        assertEquals("wird", result(), "fünfmal anders gilt")
    }

    @Test fun abwechselnd_gilt_das_Haeufigste_und_Neueres_zaehlt_mehr() {
        fixes("wir", "wir", "wir", "wir", "wir", "wird", "wir")
        assertEquals("wir", result())
        Typos.forgetAll(latinIME)
        fixes("wir", "wir", "wir", "wir", "wir", "wir")
        fixes("wird", "wird", days = 365)
        assertEquals("wird", result(), "nach einem Jahr")
    }

    @Test fun was_die_Tastatur_selbst_verbessert_und_so_bleibt_zaehlt_mit() {
        correctTwice() // dass sie es dann wirklich tut, prüft DeviceTest, hier gibt es keine Vorschläge
        Typos.confirmed(latinIME, "Wiso", "Wieso")
        assertEquals(listOf(Triple("wiso", "wieso", 3)), known())
        Typos.confirmed(latinIME, "wiso", "wies")
        Typos.confirmed(latinIME, "neu", "nie")
        assertEquals(listOf(Triple("wiso", "wieso", 3)), known(), "nur was schon gelernt ist")
    }

    @Test fun lange_nicht_Benutztes_verblasst() {
        val today = System.currentTimeMillis() / 1000
        fun fixed(times: Int, daysAgo: Int) = repeat(times) { Typos.corrected(latinIME, "wri", "wir", today - daysAgo * DAY) }
        fun left(daysAgo: Int) = latinIME.protectedPrefs().edit { putString(Typos.ALL, Typos.write(listOf(Typo("nix", null, 1, today - daysAgo * DAY)))) }
        fixed(2, 170)
        assertEquals("wir", result())
        Typos.forgetAll(latinIME)
        fixed(2, 190)
        assertNull(result())
        Typos.forgetAll(latinIME)
        fixed(8, 350)
        assertEquals("wir", result(), "oft Verbessertes hält länger")
        left(280)
        assertNull(Typos.find("nix"))
        left(260)
        Typos.confirmed(latinIME, "Nix", "Nix")
        assertTrue(today - Typos.find("nix")!!.time < DAY, "wieder benutzt, also wieder frisch")
    }

    @Test fun mit_dem_Wort_geht_auch_die_Verbesserung_dorthin() {
        fixes("wir", "wir", "wir", "wird")
        Typos.corrected(latinIME, "acuh", "auch")
        Typos.leave(latinIME, "nix")
        assertEquals("wir", result())
        Typos.forgetTarget(latinIME, "WIR")
        assertEquals("wird", Typos.all(latinIME)["wri"]!!.to, "die andere rückt nach")
        assertEquals(3, known().size)
        Typos.forgetTarget(latinIME, null)
        assertEquals(listOf(Triple("nix", null, 1)), known())
    }

    private fun shift() = CorrectionStrength.shift(latinIME)

    @Test fun selbst_Verbessertes_macht_die_Autokorrektur_mutiger() {
        CorrectionStrength.reset(latinIME)
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTO_CORRECTION, true) }
        write("wiso ")
        delete(5)
        write("wieso ")
        val once = shift()
        assertTrue(once > 0, "$once")
        latinIME.prefs().edit { putBoolean(CorrectionStrength.ON, false) }
        write("nihct ")
        delete(6)
        write("nicht ")
        assertEquals(once, shift(), "ausgeschaltet")
        latinIME.prefs().edit { putBoolean(CorrectionStrength.ON, true) }
        open(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        write("acuh ")
        delete(5)
        write("auch ")
        assertEquals(once, shift(), "privat")
    }

    @Test fun die_Staerke_bleibt_in_Grenzen_und_findet_ein_Gleichgewicht() {
        CorrectionStrength.reset(latinIME)
        repeat(100) { CorrectionStrength.tooMuch(latinIME) }
        assertEquals(-CorrectionStrength.MOST, shift())
        assertEquals(0.25f, CorrectionStrength.confidence(0.6f, shift()), 0.001f)
        assertEquals(0.1f, CorrectionStrength.confidence(0.3f, shift()), 0.001f)
        assertEquals(0f, CorrectionStrength.confidence(0f, shift()), 0.001f, "nie mutiger als eingestellt, wenn sie vorsichtiger sein soll")
        repeat(100) { CorrectionStrength.tooLittle(latinIME) }
        assertEquals(0.79f, CorrectionStrength.confidence(0.6f, shift()), 0.001f)
        assertEquals(1f, CorrectionStrength.confidence(1f, shift()), 0.001f)
        CorrectionStrength.reset(latinIME)
        repeat(200) {
            CorrectionStrength.tooMuch(latinIME)
            repeat(2) { CorrectionStrength.tooLittle(latinIME) }
        }
        assertEquals(0f, shift(), 0.05f)
        CorrectionStrength.reset(latinIME)
        assertNull(CorrectionStrength.current(Settings.getValues()), "ohne Erfahrung gilt die Einstellung")
    }

    @Test fun nur_Aehnliches_ist_eine_Verbesserung() {
        listOf("wiso" to "wieso", "shcon" to "schon", "villeicht" to "vielleicht", "acuh" to "auch").forEach { (from, to) -> assertTrue(Typos.isCorrection(from, to), "$from $to") }
        listOf("tag" to "tage", "haus" to "Haus", "heute" to "morgen", "gut" to "rot", "ab" to "an", "abc1" to "abc2").forEach { (from, to) -> assertFalse(Typos.isCorrection(from, to), "$from $to") }
    }

    @Test fun beobachtet_wird_die_Stelle_im_Text() {
        val found = ArrayList<Pair<String, String>>()
        val wrong = ArrayList<String>()
        val watcher = TypoWatcher { from, to, byKeyboard ->
            found += from to to
            if (byKeyboard) wrong += from
        }
        watcher.onWord(0, "wiso", "wiso", false)
        watcher.onWord(5, "wieso", "wieso", false) // ein neues Wort daneben
        assertEquals(emptyList(), found)
        watcher.onEdited(2, "wieso") // Cursor ins erste gesetzt
        watcher.onWord(20, "nciht", "nicht", false) // hat die Autokorrektur gemacht
        assertEquals(listOf("wiso" to "wieso"), found)
        watcher.onWord(30, "wri", "wir", false) // falsch verbessert
        watcher.onWord(30, "wer", "wer", false)
        watcher.onWord(40, "vllt", "vielleicht", true) // zu weit weg
        watcher.onWord(60, "acuh", "auch", true) // aus den Vorschlägen
        assertEquals(listOf("wiso" to "wieso", "acuh" to "auch"), found) // „wri“ zu „wer“ sind zwei Fehler in drei Buchstaben
        assertEquals(emptyList(), wrong)
        watcher.onWord(70, "nihct", "nickt", false) // die Autokorrektur lag daneben
        watcher.onWord(70, "nicht", "nicht", false)
        assertEquals(listOf("nihct"), wrong)
    }

    @Test fun der_Speicher_uebersteht_Kaputtes_und_wird_nicht_endlos() {
        assertEquals(emptyMap(), Typos.parse("kaputt"))
        assertEquals(emptyMap(), Typos.parse("""{"a":"ohne Zahlen"}"""))
        val many = (1..1000).map { Typo("wort$it", "Wort", 2, it.toLong()) }
        val back = Typos.parse(Typos.write(many))
        assertEquals(300, back.size)
        assertEquals(many.last(), back["wort1000"])
        val several = Typo("wri", "wir", 5, 9, listOf(Typo("wri", "wird", 2, 8), Typo("wri", "wer", 1, 7)))
        assertEquals(several, Typos.parse(Typos.write(listOf(several)))["wri"])
        assertEquals(Typo("wiso", "wieso", 2, 5), Typos.parse("""{"wiso":"2\t5\twieso"}""")["wiso"], "aus Fassung 0.2.5")
    }

    private companion object {
        const val TEXT = InputType.TYPE_CLASS_TEXT
        const val START = 1_800_000_000L
        const val DAY = 24 * 60 * 60
    }
}
