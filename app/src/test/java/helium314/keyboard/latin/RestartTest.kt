// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.core.view.inputmethod.EditorInfoCompat
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.event.Event
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Chat-Apps leeren nach dem Senden das Feld und starten es neu. Jede Frage an die App wartet dann, bis diese Zeit hat.
 * Darum darf die Tastatur nichts fragen, was die App schon mitgeschickt hat.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowHandler::class,
])
class RestartTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val connection get() = latinIME.mInputLogic.mConnection

    @BeforeTest fun reset() {
        ShadowInputMethodService.reset()
        Queue.clear()
        latinIME.prefs().edit { clear() }
        start("", restarting = false)
    }

    /** [sent]: was die App beim Neustart mitschickt, null für nichts. [at]: wo sie den Cursor angibt. */
    private fun start(text: String, cursor: Int = text.length, restarting: Boolean = true, sent: String? = text, at: Int = cursor, type: Int = TEXT) {
        ShadowInputMethodService.text = text
        ShadowInputMethodService.selectionStart = cursor
        ShadowInputMethodService.selectionEnd = cursor
        ShadowInputMethodService.composingStart = -1
        ShadowInputMethodService.composingEnd = -1
        ShadowInputMethodService.currentInputType = type
        val info = EditorInfo().apply {
            inputType = type
            initialSelStart = at
            initialSelEnd = at
            if (sent != null) EditorInfoCompat.setInitialSurroundingText(this, sent)
        }
        ShadowInputMethodService.questions = 0
        latinIME.mHandler.onStartInput(info, restarting)
        latinIME.mHandler.onStartInputView(info, restarting)
    }

    private fun write(text: String) = text.forEach {
        latinIME.onEvent(Event.createEventForCodePointFromUnknownSource(it.code))
        Queue.work(latinIME)
    }

    private fun assertKnows(before: String) {
        assertEquals(before.length, connection.expectedSelectionStart)
        assertEquals(before.length, connection.expectedSelectionEnd)
        assertEquals(before, connection.getTextBeforeCursor(1000, 0).toString())
    }

    /** Geht die Tastatur in einem leeren Feld auf, ist der erste Buchstabe groß. */
    @Test fun der_erste_Buchstabe_ist_gross_auch_wenn_das_Feld_nicht_darum_bittet() {
        fun upper() = latinIME.currentAutoCapsState != 0
        val plain = InputType.TYPE_CLASS_TEXT
        listOf(plain, plain or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, plain or InputType.TYPE_TEXT_VARIATION_FILTER, plain or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, plain or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).forEach {
            start("", restarting = false, type = it)
            assertTrue(upper(), "leer, Art $it")
            start("Wetter", restarting = false, type = it)
            assertFalse(upper(), "mitten im Text, Art $it")
            start("Wetter morgen ", restarting = false, type = it)
            assertFalse(upper(), "zweites Wort, Art $it")
        }
        start("Los. ", restarting = false, type = plain)
        assertFalse(upper(), "nach dem Satz bestimmt weiter das Feld")
        listOf(plain or InputType.TYPE_TEXT_VARIATION_PASSWORD, plain or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, plain or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, plain or InputType.TYPE_TEXT_VARIATION_URI,
            plain or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, plain or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_NULL).forEach {
            start("", restarting = false, type = it)
            assertFalse(upper(), "Art $it")
        }
    }

    @Test fun nach_dem_Senden_wird_die_App_nichts_gefragt() {
        write("eins")
        start("")
        assertEquals(0, ShadowInputMethodService.questions, "beim Neustart")
        assertKnows("")
        latinIME.onEvent(Event.createEventForCodePointFromUnknownSource('z'.code))
        assertEquals(0, ShadowInputMethodService.questions, "beim ersten Buchstaben")
        Queue.work(latinIME)
        write("wei")
        assertEquals("zwei", ShadowInputMethodService.text)
        assertKnows("zwei")
    }

    @Test fun viele_Nachrichten_hintereinander() {
        repeat(20) {
            write("nummer$it")
            assertEquals("nummer$it", ShadowInputMethodService.text)
            start("")
            assertEquals(0, ShadowInputMethodService.questions)
        }
    }

    /** Oft meldet Android den geleerten Text schon, bevor das Feld neu startet. */
    @Test fun ein_geleertes_Feld_wird_nicht_nach_seinem_Text_gefragt() {
        write("eins")
        ShadowInputMethodService.reset()
        ShadowInputMethodService.currentInputType = TEXT
        latinIME.onUpdateSelection(4, 4, 0, 0, -1, -1)
        assertEquals(0, ShadowInputMethodService.questions)
        assertKnows("")
        Queue.work(latinIME)
        write("zwei")
        assertEquals("zwei", ShadowInputMethodService.text)
    }

    @Test fun Text_vor_und_nach_dem_Cursor_stimmt() {
        start("hello world", 6)
        assertEquals(0, ShadowInputMethodService.questions)
        assertKnows("hello ")
        assertEquals("world", connection.getTextAfterCursor(5, 0).toString())
        write("x")
        assertEquals("hello xworld", ShadowInputMethodService.text)
        // ab jetzt kann sich der Text dahinter geändert haben
        ShadowInputMethodService.text = "hello xmoon"
        assertEquals("moon", connection.getTextAfterCursor(5, 0).toString())
    }

    @Test fun langer_Text() {
        val long = "word ".repeat(1000)
        start(long)
        assertEquals(0, ShadowInputMethodService.questions)
        assertEquals(long.length, connection.expectedSelectionStart)
        assertEquals(long.takeLast(500), connection.getTextBeforeCursor(500, 0).toString())
    }

    @Test fun ohne_mitgeschickten_Text_wird_gefragt() {
        start("hello ", sent = null)
        assertTrue(ShadowInputMethodService.questions > 0)
        assertKnows("hello ")
    }

    /** Android gibt den Text von Passwortfeldern nie mit. */
    @Test fun Passwortfelder_werden_gefragt() {
        start("hunter", type = TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        start("hunter2", type = TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertTrue(ShadowInputMethodService.questions > 0)
        assertKnows("hunter2")
    }

    @Test fun unbrauchbare_Angaben_der_App_gelten_nicht() {
        start("hello ", at = -1)
        assertTrue(ShadowInputMethodService.questions > 0)
        assertKnows("hello ")
    }

    /** Geht die Tastatur im selben Feld nur wieder auf, bringt Android die alten Angaben noch einmal. */
    @Test fun beim_Oeffnen_gilt_nur_was_im_Feld_steht() {
        start("hello ", restarting = false, sent = "", at = 0)
        assertTrue(ShadowInputMethodService.questions > 0)
        assertKnows("hello ")
    }

    private companion object {
        const val TEXT = InputType.TYPE_CLASS_TEXT
    }
}
