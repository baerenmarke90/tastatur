// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.PopupKeysKeyboardView
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.dictionary.AppsBinaryDictionary
import helium314.keyboard.latin.dictionary.ContactsBinaryDictionary
import helium314.keyboard.latin.dictionary.DictionaryFactory
import helium314.keyboard.latin.inputlogic.InputLogic
import helium314.keyboard.latin.personalization.PersonalizationHelper
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils
import kotlinx.coroutines.runBlocking
import androidx.core.content.edit
import helium314.keyboard.latin.DictionaryFacilitator
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.common.StringUtils
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.SettingsValuesForSuggestion
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsDestination
import java.util.Locale
import helium314.keyboard.event.Event
import helium314.keyboard.latin.common.CoordinateUtils
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

/** Schreibt am Gerät wirklich mit der Tastatur: tippt mit dem Finger auf die Tasten. Der Test läuft im Prozess der App und kennt darum ihre Plätze. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val ui: UiAutomation = tools.uiAutomation
    private val context = tools.targetContext
    private val ime = "${context.packageName}/de.reiswienudel.tastatur.KeyboardService"
    private var before = ""

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().decodeToString().trim() }

    @Before fun choose() {
        ui.serviceInfo = ui.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        before = shell("settings get secure default_input_method")
        shell("ime enable $ime")
        shell("ime set $ime")
    }

    @After fun restore() {
        context.prefs().edit(commit = true) { remove(Settings.PREF_AUTO_CAP) }
        ui.setRotation(UiAutomation.ROTATION_FREEZE_0)
        ui.setRotation(UiAutomation.ROTATION_UNFREEZE)
        if (before.isNotEmpty() && before != "null") shell("ime set $before")
        shell("ime disable $ime")
    }

    /** Große Anfangsbuchstaben von selbst stören die meisten Tests nur, darum sind sie außer im Textfeld aus. */
    private fun open(field: String, activity: Class<*> = FieldsActivity::class.java, upperCase: Boolean = field == "text") {
        context.prefs().edit(commit = true) { putBoolean(Settings.PREF_AUTO_CAP, upperCase) }
        context.startActivity(Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("feld", field))
        val node = waitFor("Feld $field") { field(field) }
        SystemClock.sleep(500)
        val spot = Rect().also { node.refresh(); node.getBoundsInScreen(it) }
        fun touchField() = waitFor("Fenster für die Berührung") {
            // Während ein Fenster aufgeht, gibt es kurz keines, das eine Berührung annimmt. Dann abbrechen und noch einmal.
            val down = SystemClock.uptimeMillis()
            val taken = send(MotionEvent.ACTION_DOWN, spot.left + 60f, spot.exactCenterY(), down)
            send(if (taken) MotionEvent.ACTION_UP else MotionEvent.ACTION_CANCEL, spot.left + 60f, spot.exactCenterY(), down)
            true.takeIf { taken }
        }
        touchField()
        // Direkt nach dem Wechsel der Tastatur geht die erste Berührung manchmal noch an die alte
        val again = SystemClock.uptimeMillis() + 4000
        while (keyboard() == null && SystemClock.uptimeMillis() < again) SystemClock.sleep(100)
        if (keyboard() == null) touchField()
        waitFor("Tastatur") { keyboard() }
        SystemClock.sleep(600)
    }

    private fun <T : Any> waitFor(what: String, find: () -> T?): T {
        val end = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < end) {
            find()?.let { return it }
            SystemClock.sleep(100)
        }
        error("$what nicht gefunden")
    }

    private fun keyboard() = ui.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.root
    private fun field(name: String) = ui.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.firstNotNullOfOrNull { it.root?.find(name) }
    private fun text(name: String) = field(name)?.also { it.refresh() }?.let { if (it.isShowingHintText) "" else it.text?.toString().orEmpty() }.orEmpty()

    private fun AccessibilityNodeInfo.find(label: String): AccessibilityNodeInfo? {
        if (contentDescription?.toString() == label || className == "android.widget.TextView" && contentDescription == null && text?.toString() == label) return this
        for (i in 0 until childCount) getChild(i)?.find(label)?.let { return it }
        return null
    }

    /** Platz der Taste mit dieser Aufschrift oder diesem Code auf dem Bildschirm. */
    private fun placeOrNull(what: Any): Rect? {
        var found: Rect? = null
        tools.runOnMainSync {
            val view = KeyboardSwitcher.getInstance().mainKeyboardView ?: return@runOnMainSync
            if (!view.isShown) return@runOnMainSync
            val key = view.keyboard?.sortedKeys?.firstOrNull { if (what is Int) it.code == what else it.label == what || it.code == (what as String).codePointAt(0) && what.length == 1 } ?: return@runOnMainSync
            val at = IntArray(2).also(view::getLocationOnScreen)
            found = Rect(at[0] + key.x, at[1] + key.y, at[0] + key.x + key.width, at[1] + key.y + key.height)
        }
        return found
    }

    private fun place(what: Any): Rect = waitFor("Taste $what") { placeOrNull(what) }

    private fun event(action: Int, x: Float, y: Float, down: Long) = assertTrue(send(action, x, y, down))

    private fun send(action: Int, x: Float, y: Float, down: Long): Boolean {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        return ui.injectInputEvent(event, true).also { event.recycle() }
    }

    private fun touch(x: Float, y: Float, hold: Long = 0) {
        val down = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, x, y, down)
        if (hold > 0) SystemClock.sleep(hold)
        event(MotionEvent.ACTION_UP, x, y, down)
    }

    private fun tap(what: Any, hold: Long = 0) = place(what).let { touch(it.exactCenterX(), it.exactCenterY(), hold) }

    private fun assertText(expected: String, name: String) {
        val end = SystemClock.uptimeMillis() + 3000
        while (text(name) != expected && SystemClock.uptimeMillis() < end) SystemClock.sleep(50)
        assertEquals(expected, text(name))
    }

    private val language get() = RichInputMethodManager.getInstance().currentSubtypeLocale.language

    @Test fun gross_klein_Umlaute_und_scharfes_S() {
        open("text")
        "Gr".forEach { tap("$it") }
        tap("ü")
        tap("s", 600)
        "e ".forEach { tap("$it") }
        tap(KeyCode.SHIFT)
        tap("Ö")
        tap("l")
        assertText("Grüße Öl", "text")
    }

    /** Geht die Tastatur in einem leeren Feld auf, ist der erste Buchstabe groß, auch wenn das Feld nicht darum bittet. */
    @Test fun im_leeren_Suchfeld_ist_der_erste_Buchstabe_gross() {
        open("search", upperCase = true)
        tap("W")
        "o ist".forEach { tap("$it") }
        assertText("Wo ist", "search")
        repeat(6) { tap(KeyCode.DELETE) }
        assertText("", "search")
        tap("D")
        assertText("D", "search")
        open("visible", upperCase = true)
        tap("w")
        assertText("w", "visible")
    }

    /** Die Blase mit dem kleinen Zeichen sitzt mittig über der Taste und ist mindestens so breit wie sie. */
    @Test fun die_Blase_beim_Halten_sitzt_ueber_der_Taste() {
        open("text")
        listOf("M", "Y", "K").forEach { letter ->
            val key = place(letter)
            val down = SystemClock.uptimeMillis()
            event(MotionEvent.ACTION_DOWN, key.exactCenterX(), key.exactCenterY(), down)
            val panel = waitFor("Blase über $letter") { panel() }
            event(MotionEvent.ACTION_UP, key.exactCenterX(), key.exactCenterY(), down)
            assertTrue("$letter: Blase $panel, Taste $key", kotlin.math.abs(panel.exactCenterX() - key.exactCenterX()) <= 2 && panel.width() >= key.width() - 2 && panel.bottom <= key.top + 2 && panel.bottom >= key.top - key.height() / 4)
            tap(KeyCode.DELETE)
            SystemClock.sleep(300)
        }
    }

    /** Der sichtbare Teil der Blase auf dem Bildschirm, ohne ihren Schatten. */
    private fun panel(): Rect? {
        var found: Rect? = null
        tools.runOnMainSync {
            val view = KeyboardSwitcher.getInstance().mainKeyboardView?.rootView?.findViewById<PopupKeysKeyboardView>(R.id.popup_keys_keyboard_view)?.takeIf { it.isShown && it.width > 0 } ?: return@runOnMainSync
            val at = IntArray(2).also(view::getLocationOnScreen)
            found = Rect(at[0] + view.paddingLeft, at[1] + view.paddingTop, at[0] + view.width - view.paddingRight, at[1] + view.height - view.paddingBottom)
        }
        return found
    }

    /** Nur in der Testfassung: Was ersetzt wird, steht im Protokoll, Passwörter nie. */
    @Test fun Tippprotokoll() {
        fun log() = TypingLog.read(context).joinToString("\n")
        TypingLog.turn(context, false)
        try {
            open("send")
            "nihct ".forEach { tap("$it") }
            SystemClock.sleep(500)
            assertEquals("ab Werk aus", "", log())
            TypingLog.turn(context, true)
            open("send")
            "nihct ".forEach { tap("$it") }
            waitFor("Eintrag") { true.takeIf { "ersetzt" in log() && "nihct" in log() } }
            open("password", upperCase = false)
            "nihcts ".forEach { tap("$it") }
            SystemClock.sleep(500)
            assertTrue(log(), "nihcts" !in log())
            tools.sendStatus(0, android.os.Bundle().apply { putString("protokoll", log().take(400)) })
        } finally {
            TypingLog.turn(context, false)
        }
        assertEquals("", log())
    }

    /** Solange eine Taste gehalten wird, treten die anderen zurück, danach sieht alles aus wie vorher. */
    @Test fun beim_Halten_tritt_der_Rest_zurueck() {
        open("search")
        SystemClock.sleep(300)
        fun colors(what: Any): List<Int> = place(what).let { at ->
            val screen = ui.takeScreenshot()!!.copy(Bitmap.Config.ARGB_8888, false)
            (at.top + 8 until at.bottom - 8 step 3).map { screen.getPixel(at.centerX(), it) }
        }
        val before = colors("p")
        val spot = place("a")
        val down = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, spot.exactCenterX(), spot.exactCenterY(), down)
        SystemClock.sleep(900)
        val during = colors("p")
        event(MotionEvent.ACTION_UP, spot.exactCenterX(), spot.exactCenterY(), down)
        SystemClock.sleep(500)
        assertNotEquals(before, during)
        assertEquals(before, colors("p"))
    }

    /** Der Knopf für die Zwischenablage tat nichts oder fügte nur ein. Jetzt bietet er an, sich Kopiertes zu merken. */
    @Test fun Zwischenablage_einschalten_wo_man_sie_braucht() {
        fun view(id: Int): View? = KeyboardSwitcher.getInstance().mainKeyboardView?.rootView?.findViewById<View>(id)?.takeIf { it.isShown }
        fun seen(id: Int) = waitFor("Ansicht") { var found: View? = null; tools.runOnMainSync { found = view(id) }; found }
        fun press() = tools.runOnMainSync { ime().onEvent(Event.createSoftwareKeypressEvent(KeyCode.CLIPBOARD, 0, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)) }
        context.prefs().edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) }
        try {
            open("text")
            tools.runOnMainSync { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "Rezept")) }
            press()
            seen(R.id.clipboard_off_paste).let { tools.runOnMainSync { it.performClick() } }
            assertText("Rezept", "text")
            press()
            seen(R.id.clipboard_off_start).let { tools.runOnMainSync { it.performClick() } }
            assertTrue(context.prefs().getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false))
            waitFor("Kopiertes in der Liste") { true.takeIf { keyboard()?.find("Rezept") != null } }
            tools.runOnMainSync { assertNull(view(R.id.clipboard_off)) }
        } finally {
            context.prefs().edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) }
            tools.runOnMainSync { ClipboardDao.getInstance(context)?.clear() }
        }
    }

    /** Die Leiste bietet andere Wörter an, aber die App darf davon nichts erfahren. */
    @Test fun das_Feld_bekommt_nur_das_gewaehlte_Wort() {
        open("text")
        SystemClock.sleep(1500) // das Wörterbuch lädt beim ersten Mal
        FieldsActivity.committed.clear()
        FieldsActivity.extras.clear()
        "Das ist fslsch".forEach { tap("$it") }
        val offered = waitFor("Vorschläge") { offered().filter { it != "fslsch" }.takeIf { it.isNotEmpty() } }
        tap(" ")
        SystemClock.sleep(500)
        assertTrue("${FieldsActivity.committed}", FieldsActivity.committed.any { it == "ist" })
        assertEquals("angeboten waren $offered", emptyList<String>(), FieldsActivity.extras.toList())
        tap(KeyCode.DELETE) // auch nicht beim Zurücknehmen
        SystemClock.sleep(300)
        assertEquals(emptyList<String>(), FieldsActivity.extras.toList())
        tools.sendStatus(0, android.os.Bundle().apply { putString("angeboten", "$offered, bekommen: ${text("text")}") })
    }

    private fun offered(): List<String> {
        val ime = KeyboardSwitcher::class.java.getDeclaredField("mLatinIME").apply { isAccessible = true }.get(KeyboardSwitcher.getInstance()) as LatinIME
        val logic = LatinIME::class.java.getDeclaredField("mInputLogic").apply { isAccessible = true }.get(ime) as InputLogic
        return logic.mSuggestedWords.let { words -> (0 until words.size()).map { words.getWord(it) } }
    }

    @Test fun Smileys_und_eigene_Kuerzel() {
        val before = Replacements.all(tools.targetContext)
        try {
            Replacements.save(tools.targetContext, listOf(Replacement("mfg", "Mit freundlichen Grüßen"), Replacement(":)", "🙂")))
            open("search")
            "mf".forEach { tap("$it") }
            assertText("mf", "search")
            tap("g")
            assertText("Mit freundlichen Grüßen", "search")
            tap(KeyCode.DELETE)
            assertText("mfg", "search")
            tap(" ")
            tap(KeyCode.SYMBOL_ALPHA)
            tap(":")
            tap(")")
            assertText("mfg 🙂", "search")
            tap(KeyCode.DELETE)
            assertText("mfg :)", "search")
        } finally {
            Replacements.save(tools.targetContext, before)
        }
    }

    /** Halten und loslassen schreibt das kleine Zeichen auf der Taste. Kurz tippen löst es nie aus. */
    @Test fun Gedrueckt_halten() {
        assertEquals("de", language)
        open("search")
        listOf("a", "s", "e", "o").forEach {
            tap(it, 600)
            SystemClock.sleep(200)
        }
        assertText("@ß39", "search")
        listOf("a", "s", "e", "o").forEach { tap(it, 90) }
        assertText("@ß39aseo", "search")
    }

    @Test fun jede_Tastaturform_laesst_sich_waehlen_und_schreibt() {
        open("send")
        val before = KeyboardShape.current()
        var expected = ""
        try {
            KeyboardShape.entries.forEach { shape ->
                tools.runOnMainSync { KeyboardSwitcher.getInstance().setKeyboardShape(shape) }
                SystemClock.sleep(900)
                assertEquals(shape, KeyboardShape.current())
                listOf("q", "p", "m").forEach { tap(it) }
                expected += "qpm"
                assertText(expected, "send")
            }
        } finally {
            tools.runOnMainSync { KeyboardSwitcher.getInstance().setKeyboardShape(before) }
        }
    }

    /** Mitten im Wort zu- und wieder aufklappen. Das Gelenk bewegt tools/falten.sh von außen, darum läuft der Test nur damit. */
    @Test fun Falten_mitten_im_Wort() {
        assumeTrue(FoldableUtils.isFoldable && InstrumentationRegistry.getArguments().getString("falten") != null)
        fold(false)
        open("text")
        assertTrue("aufgeklappt geteilt", Settings.getValues().mIsSplitKeyboardEnabled)
        "Hal".forEach { tap("$it") }
        fold(true)
        assertTrue("zugeklappt ganz", !Settings.getValues().mIsSplitKeyboardEnabled)
        "lo".forEach { tap("$it") }
        assertText("Hallo", "text")
        fold(false)
        assertTrue("wieder geteilt", Settings.getValues().mIsSplitKeyboardEnabled)
        tap(KeyCode.DELETE)
        assertText("Hall", "text")
    }

    private fun fold(closed: Boolean) {
        shell("settings put global tastatur_falten ${if (closed) "zu" else "auf"}")
        waitFor("zugeklappt: $closed") { true.takeIf { FoldableUtils.isFolded == closed } }
        SystemClock.sleep(2500)
    }

    @Test fun schnelles_Tippen_verliert_nichts() {
        open("send")
        val word = "xqjxkvzpxwqj" // kein Wort, damit die Autokorrektur nichts ändert
        val spots = word.associateWith { place("$it") }
        val start = SystemClock.uptimeMillis()
        repeat(5) { word.forEach { c -> spots.getValue(c).let { touch(it.exactCenterX(), it.exactCenterY()) } } }
        val each = (SystemClock.uptimeMillis() - start) / (5.0 * word.length)
        assertText(word.repeat(5), "send")
        tools.sendStatus(0, android.os.Bundle().apply { putString("tempo", "$each ms je Zeichen") })
    }

    /** Sucht in allen Dateien der App, vor und nach der ersten Entsperrung, nicht nur in der Anzeige. */
    @Test fun Tippfehler_aus_Passwortfeldern_landen_in_keiner_Datei() {
        fun files() = listOf(File("/data/user/0/${context.packageName}"), File("/data/user_de/0/${context.packageName}"))
            .flatMap { it.walk().filter { file -> file.isFile && !file.path.contains("cache") && "qpwm" in file.readBytes().toString(Charsets.ISO_8859_1) } }.map { it.name }.distinct()
        fun correct(name: String) {
            open(name)
            repeat(2) {
                "qpwm".forEach { tap("$it") }
                tap(Constants.CODE_SPACE)
                repeat(5) { tap(KeyCode.DELETE) }
                "qpm".forEach { tap("$it") }
                tap(Constants.CODE_SPACE)
            }
            SystemClock.sleep(1000) // Einstellungen schreibt Android etwas später
        }
        Typos.forgetAll(context)
        try {
            listOf("password", "visible").forEach {
                correct(it)
                assertEquals(it, emptyList<String>(), files())
            }
            correct("send")
            assertTrue("Gegenprobe: hier muss die Suche etwas finden", files().isNotEmpty())
        } finally {
            Typos.forgetAll(context)
        }
    }

    /** Zieht den Finger von Taste zu Taste, in den Ecken etwas langsamer, wie ein Mensch. */
    private fun glide(word: String) {
        val spots = word.map { place("$it") }.map { it.exactCenterX() to it.exactCenterY() }
        val down = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, spots[0].first, spots[0].second, down)
        spots.zipWithNext().forEach { (from, to) ->
            for (i in 1..12) {
                val t = i / 12f
                val eased = t * t * (3 - 2 * t)
                SystemClock.sleep(6)
                event(MotionEvent.ACTION_MOVE, from.first + (to.first - from.first) * eased, from.second + (to.second - from.second) * eased, down)
            }
        }
        event(MotionEvent.ACTION_UP, spots.last().first, spots.last().second, down)
    }

    @Test fun ueber_die_Buchstaben_wischen() {
        open("send")
        SystemClock.sleep(4000) // Netz und Wörter laden
        val words = listOf("morgen", "heute", "vielleicht", "schreiben", "danke", "wieder", "arbeit", "nicht")
        val written = words.map { word ->
            val before = text("send")
            glide(word)
            val end = SystemClock.uptimeMillis() + 3000
            while (text("send") == before && SystemClock.uptimeMillis() < end) SystemClock.sleep(50)
            SystemClock.sleep(400)
            text("send").removePrefix(before)
        }
        val right = words.zip(written).count { (word, got) -> got.trim().equals(word, true) }
        tools.sendStatus(0, android.os.Bundle().apply { putString("gewischt", "$right von ${words.size} richtig: $written") })
        assertTrue("$right von ${words.size} richtig: $written", right >= 6)
        assertTrue("danke ist kein englisches same: $written", written[4].trim().equals("danke", true))
        assertTrue("Leerzeichen dazwischen: ${text("send")}", text("send").trim().count { it == ' ' } == words.size - 1)
        tap(Constants.CODE_SPACE)
        "vkx".forEach { tap("$it") } // Tippen geht danach wie immer. Ein eigenes Kunstwort, denn sie lernt es
        assertTrue(text("send"), text("send").endsWith("vkx"))
    }

    /** Zweimal selbst verbessert, dann macht es die Tastatur. Zurückgenommen, dann lässt sie es. */
    @Test fun eigene_Tippfehler_lernen() {
        Typos.forgetAll(context)
        try {
            open("send")
            var expected = ""
            // ganz von vorn: Das richtige Wort darf nicht schon aus einem anderen Test bekannt sein
            PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, RichInputMethodManager.getInstance().currentSubtypeLocale).clear()
            repeat(2) {
                "qpwm".forEach { tap("$it") }
                tap(Constants.CODE_SPACE)
                assertText(expected + "qpwm ", "send")
                repeat(5) { tap(KeyCode.DELETE) }
                assertText(expected, "send")
                "qpm".forEach { tap("$it") }
                tap(Constants.CODE_SPACE)
                expected += "qpm "
                assertText(expected, "send")
            }
            assertEquals("qpm", Typos.find("qpwm")?.to)
            "qpwm".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertText(expected + "qpm ", "send") // jetzt von selbst
            assertEquals("Stehenlassen bestätigt", 3, Typos.find("qpwm")!!.count)
            tap(KeyCode.DELETE) // zurückgenommen
            assertText(expected + "qpwm", "send")
            tap(Constants.CODE_SPACE)
            "qpwm".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertText(expected + "qpwm qpwm ", "send")
            assertEquals(null, Typos.find("qpwm")!!.to)
            // Wer ein richtig verbessertes Wort ganz löscht, meint nicht die Verbesserung
            repeat(2) { Typos.corrected(context, "qpwm", "qpm") }
            "qpwm".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertText(expected + "qpwm qpwm qpm ", "send")
            repeat(5) { tap(KeyCode.DELETE) }
            assertText(expected + "qpwm qpwm ", "send")
            "qp".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertEquals("qpm", Typos.find("qpwm")?.to)
        } finally {
            Typos.forgetAll(context)
        }
    }

    /** Ein Wort, das in keinem Wörterbuch steht, aber oft geschrieben wird, lässt die Autokorrektur in Ruhe. */
    @Test fun oft_geschriebene_eigene_Woerter_bleiben() {
        Typos.forgetAll(context)
        val history = PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, RichInputMethodManager.getInstance().currentSubtypeLocale)
        history.clear()
        try {
            open("send")
            "hsus".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertText("Haus ", "send") // Gegenprobe: das verbessert sie
            repeat(4) { history.updateEntriesForWord(NgramContext.EMPTY_PREV_WORDS_INFO, "hsus", false, 1, (System.currentTimeMillis() / 1000).toInt()) }
            SystemClock.sleep(1000)
            "hsus".forEach { tap("$it") }
            tap(Constants.CODE_SPACE)
            assertText("Haus hsus ", "send")
        } finally {
            history.clear()
            Typos.forgetAll(context)
        }
    }

    /** Vorher Gelerntes wird einmal aufgeräumt, Namen bleiben. Und ein Vertipper, den man verbessert, bleibt auch nicht hängen. */
    @Test fun Tippfehler_landen_nicht_in_den_gelernten_Woertern() {
        fun learned() = runBlocking { LearnedWords.read(context) }.map { it.word }
        val history = PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, RichInputMethodManager.getInstance().currentSubtypeLocale)
        Typos.forgetAll(context)
        history.clear()
        try {
            open("send")
            fun add(word: String, times: Int) = repeat(times) { history.updateEntriesForWord(NgramContext.EMPTY_PREV_WORDS_INFO, word, false, 1, (System.currentTimeMillis() / 1000).toInt()) }
            val words = listOf("gsrten", "schmle", "quarzplumps", "Gartin")
            context.prefs().edit(commit = true) { putInt("learned_words_tidied", 1) } // erst nachher
            words.forEach { add(it, 5) }
            history.onFinishInput() // die Liste sieht nur Sprachen, zu denen es schon eine Datei gibt
            waitFor("gelernt") { true.takeIf { learned().containsAll(words) } }
            context.prefs().edit(commit = true) { remove("learned_words_tidied") }
            open("send")
            waitFor("Aufgeräumtes") { learned().filter { it in words }.takeIf { it.toSet() == setOf("quarzplumps", "Gartin") } }
            context.prefs().edit(commit = true) { putBoolean(Settings.PREF_AUTO_CORRECTION, false) } // damit er stehen bleibt
            open("send")
            listOf("gsrten ", "schmle ", "gsrten ").forEach { word -> // schnell getippt sind die Vorschläge noch unterwegs, darum mehrmals
                word.forEach { tap("$it") }
                SystemClock.sleep(300)
            }
            SystemClock.sleep(500)
            assertTrue("${learned()}", learned().none { it == "gsrten" || it == "schmle" })
        } finally {
            context.prefs().edit(commit = true) { remove(Settings.PREF_AUTO_CORRECTION) }
            history.clear()
            Typos.forgetAll(context)
        }
    }

    /** Was ein Passwortmanager anbietet, muss man sehen und antippen können. In Passwortfeldern lag die Werkzeugleiste darüber. */
    @Test fun Vorschlaege_vom_Passwortmanager() {
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 30)
        fun View.search(): View? = if (javaClass.name == "android.widget.inline.InlineContentView") this else (this as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).search() } }
        var why = ""
        fun chip(): Rect? {
            var found: Rect? = null
            tools.runOnMainSync {
                val view = KeyboardSwitcher.getInstance().mainKeyboardView?.rootView?.search()
                why = if (view == null) "gar nicht da" else "da, sichtbar ${view.isShown}, ${view.width}x${view.height}, " + generateSequence(view.parent as? View) { it.parent as? View }.filter { it.visibility != View.VISIBLE }.map { it.javaClass.simpleName }.toList()
                if (view != null && view.isShown && view.width > 0 && view.height > 0) {
                    val at = IntArray(2).also(view::getLocationOnScreen)
                    found = Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
                }
            }
            return found
        }
        val service = shell("settings get secure autofill_service")
        shell("settings put secure autofill_service ${context.packageName}/de.reiswienudel.tastatur.TestAutofillService")
        try {
            // Android schaltet den Dienst erst nach und nach ein, das erste Feld bekommt manchmal noch nichts angeboten.
            for (i in 1..4) if (runCatching { open("text"); waitFor("erster Vorschlag") { chip() } }.isSuccess) break
            val wrong = listOf("password", "login", "visible", "text", "email").mapNotNull { field ->
                runCatching {
                    open(field)
                    waitFor("Vorschlag") { chip() }
                    repeat(3) {
                        tools.runOnMainSync { FieldsActivity.restartInput() }
                        SystemClock.sleep(300)
                    }
                    SystemClock.sleep(700)
                    val chip = checkNotNull(chip()) { "nach dem neuen Anmelden weg" }
                    touch(chip.left + minOf(chip.width() / 2f, 80f), chip.exactCenterY())
                    waitFor("Eingesetztes") { true.takeIf { text(field).length == TestAutofillService.VALUE.length } }
                }.exceptionOrNull()?.let { "$field: ${it.message}, Vorschlag $why" }
            }
            assertTrue("$wrong", wrong.isEmpty())
        } finally {
            shell(if (service.isEmpty() || service == "null") "settings delete secure autofill_service" else "settings put secure autofill_service $service")
        }
    }

    /** Wer beim „e“ immer das „w“ erwischt und beim „n“ das „b“, wird auch dann verstanden, wenn das halbe Wort falsch ist. */
    @Test fun gewohnte_Vertipper_werden_verstanden() {
        fun written(): String {
            open("send")
            "bwkwbnwb ".forEach { tap("$it") }
            SystemClock.sleep(900)
            return text("send").trim()
        }
        try {
            MixUps.reset(context)
            assertEquals("ohne Gewohnheiten", "bwkwbnwb", written())
            repeat(5) { listOf("lwben" to "leben", "lebwn" to "leben", "nwbel" to "nebel", "webn" to "wenn", "bebel" to "nebel", "leseb" to "lesen").forEach { (typed, meant) -> MixUps.learn(context, typed, meant) } }
            assertEquals("mit Gewohnheiten", "bekennen", written())
        } finally {
            MixUps.reset(context)
        }
    }

    /** Neben der Leertaste lag bei den Zeichen eine Taste für Pfeile, auf die man viel zu oft kam. */
    @Test fun bei_den_Zeichen_liegt_nur_die_Leertaste_in_der_Mitte() {
        open("send")
        tap(KeyCode.SYMBOL_ALPHA)
        waitFor("Zeichen") { placeOrNull("1") }
        assertNull("Pfeiltaste", placeOrNull(KeyCode.DPAD))
        val space = place(Constants.CODE_SPACE)
        assertTrue("Leertaste $space neben dem Punkt ${place(".")}", place(".").left - space.right < place(".").width() / 2)
    }

    /** Kein Test: Nimmt die Bilder für den Store auf, nur mit „-e bilder satz,wischen“. Aufgerufen von docs/store/bilder.py, das auch Größe, Sprache und hell oder dunkel einstellt. */
    @Test fun Bilder_fuer_den_Store() {
        val given = InstrumentationRegistry.getArguments()
        val names = given.getString("bilder")?.split(",").orEmpty()
        assumeTrue(names.isNotEmpty())
        val german = given.getString("sprache") == "de"
        val tablet = given.getString("tablet") == "ja"
        val folder = File(context.filesDir, "bilder").apply { mkdirs() }
        fun picture(name: String) {
            SystemClock.sleep(700)
            File(folder, "$name.png").outputStream().use { ui.takeScreenshot()!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        fun type(text: String) = text.forEach { letter ->
            waitFor("Taste $letter") { placeOrNull("$letter") ?: placeOrNull(letter.uppercase()) }.let { touch(it.exactCenterX(), it.exactCenterY()) }
            SystemClock.sleep(60)
        }
        fun talk(vararg lines: String) {
            context.prefs().edit(commit = true) { putBoolean(Settings.PREF_AUTO_CAP, true) }
            context.startActivity(Intent(context, MessageActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("texte", lines))
            waitFor("Feld") { field("nachricht") }
            SystemClock.sleep(800)
            val at = Rect().also { field("nachricht")!!.getBoundsInScreen(it) }
            for (i in 1..6) { // gleich nach dem Start des Emulators braucht die Tastatur länger
                if (keyboard() != null) break
                touch(at.exactCenterX(), at.exactCenterY())
                SystemClock.sleep(2500)
            }
            waitFor("Tastatur") { keyboard() }
            tools.runOnMainSync {
                val switcher = KeyboardSwitcher.getInstance()
                SubtypeSettings.getResourceSubtypesForLocale(if (german) Locale.GERMANY else Locale.US).ifEmpty { SubtypeSettings.getResourceSubtypesForLocale(Locale.GERMAN) }.first().let(switcher::switchToSubtype)
                switcher.setKeyboardShape(if (tablet) KeyboardShape.SPLIT else KeyboardShape.FULL)
            }
            SystemClock.sleep(4000) // Wörter und Netz laden
        }
        if ("satz" in names) {
            if (german) talk("Kommst du heute Abend?", "Ja, ich bin um sieben da") else talk("Are you coming tonight?", "Yes, I will be there at seven")
            type(if (german) "Super, bis spätre" else "Great, see you tomorow")
            picture("satz")
        }
        if ("wischen" in names) {
            if (german) talk("Wann wollen wir los?") else talk("When do we leave?")
            val points = (if (german) "morgen" else "morning").map { letter -> waitFor("$letter") { placeOrNull("$letter") ?: placeOrNull(letter.uppercase()) } }
            val down = SystemClock.uptimeMillis()
            event(MotionEvent.ACTION_DOWN, points[0].exactCenterX(), points[0].exactCenterY(), down)
            points.zipWithNext { from, to ->
                for (step in 1..4) {
                    SystemClock.sleep(3)
                    event(MotionEvent.ACTION_MOVE, from.exactCenterX() + (to.exactCenterX() - from.exactCenterX()) * step / 4, from.exactCenterY() + (to.exactCenterY() - from.exactCenterY()) * step / 4, down)
                }
            }
            val screen = ui.takeScreenshot()!! // sofort, die Spur verblasst
            event(MotionEvent.ACTION_UP, points.last().exactCenterX(), points.last().exactCenterY(), down)
            File(folder, "wischen.png").outputStream().use { screen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        if ("emoji" in names) {
            if (german) talk("Was soll ich mitbringen?") else talk("What should I bring?")
            type(if (german) "Kaffee" else "Coffee")
            picture("emoji")
        }
        if ("daten" in names) {
            context.startActivity(Intent(context, helium314.keyboard.settings.SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            SystemClock.sleep(2500)
            tools.runOnMainSync { SettingsDestination.navigateTo(SettingsDestination.About) }
            SystemClock.sleep(1500)
            picture("daten")
        }
    }

    /** Halten macht die Tastatur zum Touchpad. Danach steht kein Leerzeichen da, und am Rand des Textes springt nichts ins nächste Feld. */
    @Test fun Leertaste_halten_bewegt_den_Cursor() {
        open("send")
        "qpm".forEach { tap("$it") }
        assertText("qpm", "send")
        val space = place(Constants.CODE_SPACE)
        fun drag(dx: Float) {
            val down = SystemClock.uptimeMillis()
            var x = space.exactCenterX()
            val y = space.exactCenterY()
            event(MotionEvent.ACTION_DOWN, x, y, down)
            SystemClock.sleep(900)
            repeat(20) {
                x += dx / 20
                event(MotionEvent.ACTION_MOVE, x, y, down)
                SystemClock.sleep(16)
            }
            event(MotionEvent.ACTION_UP, x, y, down)
            SystemClock.sleep(500)
        }
        drag(-place("q").width() * 3f) // weit genug für den Anfang des Textes
        assertText("qpm", "send")
        tap("x")
        assertText("xqpm", "send")
        drag(place("q").width() * 3f)
        tap("y")
        assertText("xqpmy", "send")
        assertEquals("die Tastatur ist wieder voll zu sehen", 1f, KeyboardSwitcher.getInstance().mainKeyboardView!!.alpha)
        tap(Constants.CODE_SPACE)
        assertText("xqpmy ", "send") // ein kurzer Druck bleibt ein Leerzeichen
    }

    /** Die App hat nach dem Senden zu tun. Die Tastatur darf trotzdem nicht stehen bleiben. */
    @Test fun nach_dem_Senden_geht_es_sofort_weiter() {
        open("chat", ChatActivity::class.java)
        val word = "xqjxk"
        val spots = word.associateWith { place("$it") }
        val send = Rect().also { waitFor("Senden") { field("senden") }.getBoundsInScreen(it) }
        fun type(letters: String) = letters.forEach { c -> spots.getValue(c).let { touch(it.exactCenterX(), it.exactCenterY()) } }
        type(word.take(1))
        val waits = java.util.concurrent.ConcurrentHashMap<String, Int>()
        var watching = false
        val watcher = kotlin.concurrent.thread { // woran die Tastatur hängt, alle 10 ms nachgesehen
            while (!Thread.interrupted()) try {
                if (watching) Looper.getMainLooper().thread.stackTrace.filter { it.className.startsWith("helium314") }.take(4).takeIf { it.isNotEmpty() }
                    ?.let { steps -> waits.merge(steps.joinToString(" < ") { "${it.methodName}:${it.lineNumber}" }, 1, Int::plus) }
                Thread.sleep(10)
            } catch (_: InterruptedException) { break }
        }
        val pauses = (1..10).map {
            type(word.drop(1))
            SystemClock.sleep(300) // der letzte Buchstabe soll noch ankommen, darum geht es hier nicht
            touch(send.exactCenterX(), send.exactCenterY())
            watching = true
            val restart = longestPause(150)
            val first = measureTimeMillis { type(word.take(1)) } // kommt erst zurück, wenn die Tastatur ihn verarbeitet hat
            maxOf(restart, first, longestPause(700)).also { watching = false; SystemClock.sleep(300) }
        }
        watcher.interrupt()
        val busy = waits.entries.sortedByDescending { it.value }.take(5).joinToString { "${it.key} ${it.value}×" }
        tools.sendStatus(0, android.os.Bundle().apply { putString("pause", "längste Pause nach dem Senden in ms: $pauses, beschäftigt mit $busy") })
        assertEquals("$word|".repeat(10), text("sent"))
        assertText(word.take(1), "chat")
        assertTrue("Die Tastatur stand still: $pauses ms, $busy", pauses.sorted()[pauses.size / 2] < 2 * ChatActivity.PIECE)
    }

    /** Wie lange die Tastatur am Stück auf nichts reagiert. Der Test läuft in ihrem Prozess und fragt ihren Haupt-Thread. */
    private fun longestPause(duration: Long): Long {
        var longest = 0L
        val end = SystemClock.uptimeMillis() + duration
        while (SystemClock.uptimeMillis() < end) {
            val asked = SystemClock.uptimeMillis()
            tools.runOnMainSync {}
            longest = maxOf(longest, SystemClock.uptimeMillis() - asked)
            SystemClock.sleep(5)
        }
        return longest
    }

    /** Wie oft die Autokorrektur eingreift, wo sie soll, und wo sie es besser ließe. Die Buchstaben gelten als genau getroffen, das ist der schwerste Fall. */
    @Test fun wie_gut_die_Autokorrektur_trifft() {
        open("send") // ohne großen Anfangsbuchstaben, denn auf der Tastatur mit Großbuchstaben hätten die kleinen keinen Platz
        val ime = KeyboardSwitcher::class.java.getDeclaredField("mLatinIME").apply { isAccessible = true }.get(KeyboardSwitcher.getInstance()) as LatinIME
        val suggest = (LatinIME::class.java.getDeclaredField("mInputLogic").apply { isAccessible = true }.get(ime) as InputLogic).mSuggest
        val keyboard = KeyboardSwitcher.getInstance().mainKeyboardView!!.keyboard!!
        val cases = tools.context.assets.open("tippfehler_de.tsv").bufferedReader().readLines().filterNot { it.startsWith("#") }.map { it.split("\t") }
        val field = EditorInfo().apply { inputType = FieldsActivity.FIELDS.getValue("text").first }
        val prefs = context.prefs()
        val report = StringBuilder()
        var fixed = 0
        var spoiled = 0
        var wrong = 0
        try {
            for (strength in listOf(0.4f, 0.75f, Defaults.PREF_AUTO_CORRECT_CONFIDENCE)) {
                prefs.edit(commit = true) { putFloat(Settings.PREF_AUTO_CORRECT_CONFIDENCE, strength) }
                Settings.getInstance().loadSettings(context, Locale.GERMANY, InputAttributes(field, false, context.packageName))
                suggest.setAutoCorrectionThreshold(Settings.getValues().mAutoCorrectionThreshold)
                val examples = ArrayList<String>()
                val results = cases.map { (kind, typed, meant) ->
                    val letters = StringUtils.toCodePointArray(typed)
                    val spots = keyboard.getCoordinates(letters)
                    assertTrue("kein Platz für $typed", spots.none { it < 0 } || typed.any { !it.isLetter() || it == 'ß' })
                    val word = WordComposer() // Buchstabe für Buchstabe, denn wieder aufgenommene Wörter korrigiert die Tastatur nie
                    letters.forEachIndexed { i, letter -> word.applyProcessedEvent(word.processEvent(Event.createSoftwareKeypressEvent(letter, letter, 0, CoordinateUtils.xFromArray(spots, i), CoordinateUtils.yFromArray(spots, i), false))) }
                    val found = suggest.getSuggestedWords(word, NgramContext.EMPTY_PREV_WORDS_INFO, keyboard, SettingsValuesForSuggestion(false, false), true, SuggestedWords.INPUT_STYLE_TYPING, 0)
                    val written = if (found.mWillAutoCorrect) found.getWord(SuggestedWords.INDEX_OF_AUTO_CORRECTION) else typed
                    if (kind != "falsch" && !written.equals(meant, true)) examples += "$typed→$written"
                    Triple(kind, written.equals(meant, true), written == typed)
                }
                fun percent(kind: String, right: (Triple<String, Boolean, Boolean>) -> Boolean) = results.filter { it.first == kind }.let { all -> 100 * all.count(right) / all.size }
                fixed = percent("falsch") { it.second }
                spoiled = percent("richtig") { !it.second }
                wrong = percent("falsch") { !it.second && !it.third }
                report.append("\nStärke $strength: Tippfehler richtig $fixed %, falsch ersetzt ${percent("falsch") { !it.second && !it.third }} %, seltene Wörter verdorben $spoiled %, eigene verdorben ${percent("eigen") { !it.second }} %, z. B. ${examples.take(8)}")
            }
        } finally {
            prefs.edit(commit = true) { remove(Settings.PREF_AUTO_CORRECT_CONFIDENCE) }
        }
        tools.sendStatus(0, android.os.Bundle().apply { putString("autokorrektur", report.toString()) })
        assertTrue(report.toString(), fixed >= 84 && spoiled <= 1 && wrong <= 5)
    }

    /** Wie lange die Vorschläge je Tastendruck brauchen, im Ganzen und nur das Wörterbuch. Lange und unbekannte Wörter sind der schwerste Fall. */
    @Test fun Vorschlaege_kommen_schnell() {
        open("send")
        SystemClock.sleep(3000) // die Wortfolgen laden beim ersten Mal
        val suggest = (LatinIME::class.java.getDeclaredField("mInputLogic").apply { isAccessible = true }.get(ime()) as InputLogic).mSuggest
        val facilitator = LatinIME::class.java.getDeclaredField("mDictionaryFacilitator").apply { isAccessible = true }.get(ime()) as DictionaryFacilitator
        val keyboard = KeyboardSwitcher.getInstance().mainKeyboardView!!.keyboard!!
        val settings = SettingsValuesForSuggestion(false, false)
        val all = ArrayList<Double>()
        val dictionary = ArrayList<Double>()
        repeat(3) { round ->
            for (typed in listOf("herunterladen", "fürbdiesen", "wissenschaftlicb", "verbindungsmann", "milchnstillt", "nicht", "zusammenvgebaut", "haus")) {
                val word = WordComposer()
                for (letter in typed) {
                    val key = keyboard.getKey(letter.code)!!
                    word.applyProcessedEvent(word.processEvent(Event.createSoftwareKeypressEvent(letter.code, letter.code, 0, key.x + key.width / 2, key.y + key.height * 3 / 4, false)))
                    val start = System.nanoTime()
                    facilitator.getSuggestionResults(word.composedDataSnapshot, NgramContext.BEGINNING_OF_SENTENCE, keyboard, settings, 0, SuggestedWords.INPUT_STYLE_TYPING)
                    val middle = System.nanoTime()
                    suggest.getSuggestedWords(word, NgramContext.BEGINNING_OF_SENTENCE, keyboard, settings, true, SuggestedWords.INPUT_STYLE_TYPING, 0)
                    if (round > 0) {
                        dictionary += (middle - start) / 1e6
                        all += (System.nanoTime() - middle) / 1e6
                    }
                }
            }
        }
        fun List<Double>.numbers() = sorted().let { "Mitte %.1f ms, 95 %% unter %.1f ms, längste %.1f ms".format(it[it.size / 2], it[it.size * 95 / 100], it.last()) }
        tools.sendStatus(0, android.os.Bundle().apply { putString("vorschlagszeit", "im Ganzen ${all.numbers()} | nur das Wörterbuch ${dictionary.numbers()}") })
        assertTrue(all.numbers(), all.sorted()[all.size / 2] < 40)
    }

    @Test fun Autokorrektur_und_Vorschlaege_auf_Deutsch() {
        assertEquals("de", language)
        open("text")
        SystemClock.sleep(1500) // das Wörterbuch lädt beim ersten Mal
        "Ich bin mude ".forEach { tap("$it") }
        assertText("Ich bin müde ", "text")
        tap(KeyCode.DELETE)
        SystemClock.sleep(500)
        assertEquals("Ich bin mude", text("text").trim())
    }

    /** Dreher und ss statt ß werden verbessert, aber wo ss richtig ist, bleibt es. */
    /** Das Wort davor entscheidet: „das wetter“ wird groß, „wir essen“ bleibt klein. */
    @Test fun Hauptwoerter_gross_wenn_es_passt() {
        open("send")
        SystemClock.sleep(1500) // die Wortpaare laden beim ersten Mal
        "das wetter ".forEach { tap("$it") }
        assertText("das Wetter ", "send")
        open("send") // in Suchfeldern verbessert die Tastatur nicht von selbst
        "wir gehen nach hause ".forEach { tap("$it") }
        assertText("wir gehen nach Hause ", "send")
        open("send")
        "wir essen gut ".forEach { tap("$it") }
        assertText("wir essen gut ", "send")
        open("send")
        "ich weiss, ".forEach { tap("$it") }
        place("s").let { touch(it.right - it.width() * 0.1f, it.exactCenterY()) } // am Rand zum d
        "ass ".forEach { tap("$it") }
        assertText("ich weiß, dass ", "send")
        open("send")
        "usw evtl ".forEach { tap("$it") }
        assertText("usw evtl ", "send")
    }

    @Test fun Buchstabendreher_und_scharfes_S() {
        listOf("bsit" to "bist", "gross" to "groß", "heiss" to "heiß", "nihct" to "nicht", "dass" to "dass", "muss" to "muss", "wusste" to "wusste", "gehts" to "gehts", "bistdu" to "bist du", "würfde" to "würde", "sorry" to "sorry", "diessen" to "diesen").forEach { (typed, expected) ->
            open("send")
            SystemClock.sleep(500)
            "$typed ".forEach { tap("$it") }
            assertText("$expected ", "send")
        }
    }

    /** Genau getippt bleibt genau so, auch mit dem großen Anfangsbuchstaben. Bis 0.2.20 wurde aus „Sie“ „Sei“. Echte Vertipper werden weiter verbessert. */
    @Test fun am_Satzanfang_bleibt_Richtiges_und_Falsches_wird_verbessert() {
        open("text")
        (LatinIME::class.java.getDeclaredField("mDictionaryFacilitator").apply { isAccessible = true }.get(ime()) as DictionaryFacilitator).clearUserHistoryDictionary(context) // wer ein Wort schon gelernt hat, sieht den Fehler nicht
        val right = listOf("Sie", "Mach", "Na", "Ach", "Geh", "Sag", "Gib", "Hör", "Denk", "Zeig", "Nehme", "Warm", "Englisch")
        val wrong = listOf("Nihct" to "Nicht", "Abet" to "Aber", "Heite" to "Heute", "Morgeb" to "Morgen", "Vielleivht" to "Vielleicht", "Biite" to "Bitte")
        for ((typed, expected) in right.map { it to it } + wrong) {
            open("text")
            SystemClock.sleep(400)
            "$typed ".forEach { tap("$it") } // die erste Taste zeigt hier von selbst den großen Buchstaben
            assertText("$expected ", "text")
        }
    }

    /** Englisch gehört bei Deutsch ab Werk dazu. Deutsche Hauptwörter bleiben trotzdem groß. */
    @Test fun Englisch_mitten_im_Deutschen() {
        open("send")
        SystemClock.sleep(3000) // beide Wörterbücher und die Wortfolgen laden beim ersten Mal
        val facilitator = LatinIME::class.java.getDeclaredField("mDictionaryFacilitator").apply { isAccessible = true }.get(ime()) as DictionaryFacilitator
        facilitator.clearUserHistoryDictionary(context)
        val wrong = ArrayList<String>()
        for ((typed, expected) in listOf(
            "das meeting ist nice" to "das Meeting ist nice", "good morning zusammen" to "good morning zusammen", "das ist standard" to "das ist Standard",
            "my name is anna" to "my name is Anna", "thank you very much for your help" to "thank you very much for your help", "what are you doing tomorrow" to "what are you doing tomorrow",
            "i have no idea where she is" to "I have no idea where she is", "sorry i am late" to "sorry I am late", "des hob i" to "des hob i", "das hast du gut gemahct" to "das hast du gut gemacht")) {
            open("send")
            SystemClock.sleep(300)
            "$typed ".forEach { tap("$it") }
            val now = text("send")
            if (now != "$expected ") wrong += "$typed → $now"
        }
        assertEquals(emptyList<String>(), wrong)
        assertEquals("de", facilitator.mainLocale.language)
    }

    /** Der schmale Streifen zwischen der obersten Reihe und den Vorschlägen gehört den Tasten. Bis 0.2.20 wählte er einen Vorschlag, aus „Antwort“ wurde „ä Wort“. */
    @Test fun knapp_ueber_der_obersten_Reihe_trifft_die_Taste() {
        open("send")
        val top = IntArray(2).also { at -> tools.runOnMainSync { KeyboardSwitcher.getInstance().mainKeyboardView!!.getLocationOnScreen(at) } }[1]
        "ant".forEach { tap("$it") }
        assertText("ant", "send")
        for (letter in "wtuz") touch(place("$letter").exactCenterX(), top + 1f)
        assertText("antwtuz", "send")
    }

    /** Eine feste Wendung und eine selbst geschriebene. Angetippt stehen beide Wörter da. */
    @Test fun zwei_Woerter_auf_einmal() {
        open("text")
        "Vielen ".forEach { tap("$it") }
        waitFor("Wendung, angeboten ${offered()}") { true.takeIf { "Dank für" in offered() } }
        pick("Dank für")
        assertText("Vielen Dank für", "text")
        open("send")
        repeat(3) { "wir backen heute kuchen ".forEach { tap("$it") } }
        SystemClock.sleep(800)
        open("search")
        "wir backen ".forEach { tap("$it") }
        waitFor("Gelerntes, angeboten ${offered()}") { offered().firstOrNull { it.equals("heute Kuchen", true) } }
    }

    private fun ime() = KeyboardSwitcher::class.java.getDeclaredField("mLatinIME").apply { isAccessible = true }.get(KeyboardSwitcher.getInstance()) as LatinIME

    private fun pick(words: String) {
        tools.runOnMainSync {
            val ime = ime()
            val logic = LatinIME::class.java.getDeclaredField("mInputLogic").apply { isAccessible = true }.get(ime) as InputLogic
            ime.pickSuggestionManually(logic.mSuggestedWords.let { all -> (0 until all.size()).map { all.getInfo(it) } }.first { it.mWord == words })
        }
    }

    @Test fun Emojis_ganz_loeschen() {
        open("text")
        val family = "👨‍👩‍👧‍👦"
        val arguments = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "A$family") }
        assertTrue(field("text")!!.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))
        assertText("A$family", "text")
        SystemClock.sleep(500)
        tap(KeyCode.DELETE)
        assertText("A", "text")
    }

    @Test fun Passwort_und_PIN() {
        open("password")
        tap("a")
        tap(KeyCode.SHIFT)
        tap("B")
        assertText("••", "password")
        assertTrue(Settings.getValues().mIncognitoModeEnabled)
        assertTrue(!Settings.getValues().mKeyPreviewPopupOn)
        open("visible")
        "geheim".forEach { tap("$it") }
        assertText("geheim", "visible")
        open("pin")
        "4711".forEach { tap("$it") }
        assertText("••••", "pin")
        assertTrue("keine Buchstaben", placeOrNull("a") == null)
    }

    @Test fun Gelerntes_ansehen_und_endgueltig_vergessen() {
        fun learned() = runBlocking { LearnedWords.read(tools.targetContext) }.map { it.word.lowercase() }
        val word = "quarzplumps"
        open("search")
        repeat(3) { "$word ".forEach { tap("$it") } }
        waitFor("gelerntes Wort") { learned().find { it == word } }
        open("password") // schließt das Feld davor ab, damit alles in der Datei steht
        "$word ".forEach { tap("$it") }
        runBlocking { LearnedWords.read(tools.targetContext).filter { it.word.lowercase() == word }.forEach { LearnedWords.forget(tools.targetContext, it) } }
        assertTrue(word !in learned())
        val files = tools.targetContext.filesDir.walk().filter { it.isFile && "UserHistoryDictionary" in it.path }.toList()
        assertTrue("$files", files.isNotEmpty())
        files.forEach { assertTrue(it.name, word !in it.readBytes().toString(Charsets.ISO_8859_1)) }
        LearnedWords.forgetAll(tools.targetContext)
        assertEquals(emptyList<String>(), learned())
    }

    /**
     * In der Vorlage blieben die Buchstaben eines vergessenen Wortes in der Datei, wenn daneben ein Wort mit Verzweigungen steht („quant“ und „quals“
     * neben „quarompf“). Welches daneben liegt, hängt von der Reihenfolge ab, darum stehen Verzweigungen vor und nach jedem Wort, das weg soll.
     */
    @Test fun Vergessenes_steht_nicht_mehr_in_der_Datei() {
        val context = tools.targetContext
        val locale = java.util.Locale.forLanguageTag("de-AT") // nicht das Wörterbuch, mit dem hier sonst getippt wird
        val dictionary = PersonalizationHelper.getUserHistoryDictionary(context.applicationContext, locale)
        val now = (System.currentTimeMillis() / 1000).toInt()
        val starts = listOf("qu", "zw", "xo")
        val ends = listOf("ant", "als", "rompf", "ent", "els", "kwutz", "int", "ils", "gnarf", "ont", "ols")
        val forget = starts.flatMap { start -> listOf("rompf", "kwutz", "gnarf").map { start + it } }
        val words = starts.flatMap { start -> ends.map { start + it } }
        fun learned() = runBlocking { LearnedWords.read(context) }.filter { it.locale == locale }
        fun letters() = File(context.filesDir, "UserHistoryDictionary.de-AT.dict").walk().filter { it.isFile }.joinToString("") { it.readBytes().toString(Charsets.ISO_8859_1) }
        try {
            SystemClock.sleep(1000) // es wird nebenher angelegt, vorher Eingetragenes ginge verloren
            words.forEach { dictionary.addUnigramEntry(it, 120, null, 0, false, false, now) }
            dictionary.onFinishInput() // schreibt die Datei, denn die Liste sieht nur Sprachen, zu denen es schon eine gibt
            try {
                waitFor("alle gelernt") { true.takeIf { learned().map { it.word }.containsAll(words) } }
            } catch (e: IllegalStateException) {
                throw AssertionError("gelernt: ${learned().map { it.word }}, Dateien: ${context.filesDir.list()?.toList()}, darin: ${File(context.filesDir, "UserHistoryDictionary.de-AT.dict").list()?.toList()}", e)
            }
            listOf("rompf", "kwutz", "gnarf").forEach { assertTrue("$it steht so nicht in der Datei, der Test sähe nichts", it in letters()) }
            learned().filter { it.word in forget }.forEach { runBlocking { LearnedWords.forget(context, it) } }
            assertEquals((words - forget.toSet()).toSet(), learned().map { it.word }.toSet())
            assertEquals("noch in der Datei", emptyList<String>(), listOf("rompf", "kwutz", "gnarf").filter { it in letters() })
        } finally {
            dictionary.clear()
        }
    }

    /** Nur mit einem erfundenen Kontakt auf dem Emulator. Nach dem Schließen darf kein Name in einer Datei stehen. */
    @Test fun Namen_aus_Kontakten_hinterlassen_nichts() {
        val context = tools.targetContext
        shell("pm grant ${context.packageName} android.permission.READ_CONTACTS")
        shell("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:s:test --bind account_name:s:test")
        val id = Regex("_id=(\\d+)").findAll(shell("content query --uri content://com.android.contacts/raw_contacts --projection _id")).last().groupValues[1]
        try {
            shell("content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Zwirbelina")
            fun files() = context.filesDir.walk().filter { it.isFile && it.path.contains("contacts.") }.toList()
            val names = ContactsBinaryDictionary.getDictionary(context, java.util.Locale.GERMANY, null, "")
            waitFor("Name im Wörterbuch") { true.takeIf { names.isInDictionary("Zwirbelina") } }
            listOf("zwirbelina", "Zwirbelinas").forEach { assertTrue("$it würde gelernt", names.mayBeName(it)) }
            assertTrue(!names.mayBeName("Kaffee"))
            names.close()
            waitFor("keine Datei mehr") { true.takeIf { files().isEmpty() } }
        } finally {
            shell("content delete --uri content://com.android.contacts/raw_contacts/$id")
        }
    }

    /** Mit dem Schalter kommen App-Namen in die Leiste, ohne ihn nicht, und danach liegt keine Datei mehr da. */
    @Test fun Namen_der_Apps_nur_mit_Schalter() {
        fun files() = context.filesDir.walk().filter { it.isFile && it.path.contains("/apps.") }.toList()
        val main = DictionaryFactory.createMainDictionaryCollection(context, Locale.GERMANY, false)
        val name = AppsBinaryDictionary.readNames(context).flatMap { it.split(" ") }
            .firstOrNull { name -> name.length >= 6 && name.all { it in 'a'..'z' || it in 'A'..'Z' } && !main.isValidWord(name) && !main.isValidWord(name.lowercase()) }
        main.close()
        assumeTrue("keine passende App auf diesem Gerät", name != null)
        val start = name!!.lowercase().dropLast(1)
        try {
            for (on in listOf(true, false)) {
                context.prefs().edit(commit = true) { putBoolean(Settings.PREF_USE_APPS, on) }
                open("send")
                if (on) waitFor("Namen der Apps") { true.takeIf { files().isNotEmpty() } }
                SystemClock.sleep(1000)
                start.forEach { tap("$it") }
                SystemClock.sleep(500)
                assertEquals("$name bei „$start“, Schalter $on: ${offered()}", on, name in offered())
                tap(Constants.CODE_SPACE)
                SystemClock.sleep(300)
                assertTrue("wurde von selbst zu $name", !text("send").contains(name))
            }
            assertEquals(emptyList<File>(), files())
        } finally {
            context.prefs().edit(commit = true) { remove(Settings.PREF_USE_APPS) }
        }
    }

    /** Schwarz in Aufnahmen, und die getippte Taste leuchtet nicht auf. Danach ist beides wieder wie immer. */
    @Test fun Passwortfelder_lassen_niemanden_mitlesen() {
        listOf("password" to true, "text" to false, "pin" to true, "text" to false).forEach { (name, hidden) ->
            open(name)
            assertEquals(name, hidden, secure())
            assertEquals(name, !hidden, lightsUp(when (name) { "pin" -> "4"; "text" -> "S"; else -> "s" })) // am Satzanfang groß
            assertTrue("Löschen leuchtet immer", lightsUp(KeyCode.DELETE))
        }
    }

    private fun secure(): Boolean {
        var flags = 0
        tools.runOnMainSync { flags = (KeyboardSwitcher.getInstance().mainKeyboardView!!.rootView.layoutParams as WindowManager.LayoutParams).flags }
        return flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    private fun lightsUp(what: Any): Boolean {
        val spot = place(what)
        val down = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, spot.exactCenterX(), spot.exactCenterY(), down)
        SystemClock.sleep(80)
        val pressed = Key::class.java.getDeclaredField("mPressed").apply { isAccessible = true }
        var lit = false
        tools.runOnMainSync { lit = KeyboardSwitcher.getInstance().mainKeyboardView!!.keyboard!!.sortedKeys.any { pressed.getBoolean(it) } }
        event(MotionEvent.ACTION_UP, spot.exactCenterX(), spot.exactCenterY(), down)
        SystemClock.sleep(200)
        return lit
    }

    @Test fun Ziffern_Telefon_und_Datum() {
        open("number")
        "12".forEach { tap("$it") }
        assertText("12", "number")
        open("phone")
        "49".forEach { tap("$it") }
        assertText("49", "phone")
        open("date")
        "29".forEach { tap("$it") }
        assertText("29", "date")
    }

    @Test fun Eingabetaste_passt_zum_Feld() {
        open("search")
        tap("a")
        tap(Constants.CODE_ENTER)
        assertText("${EditorInfo.IME_ACTION_SEARCH}", "action")
        open("send")
        tap("a")
        tap(Constants.CODE_ENTER)
        assertText("${EditorInfo.IME_ACTION_SEND}", "action")
        open("text")
        tap("A")
        tap(Constants.CODE_ENTER)
        tap("B")
        assertText("A\nB", "text")
    }

    @Test fun Drehen_mitten_im_Schreiben() {
        open("text")
        "Hal".forEach { tap("$it") }
        val upright = place("l").width()
        turn(UiAutomation.ROTATION_FREEZE_90)
        assertTrue("Tasten sind breiter", place("l").width() > upright)
        "lo".forEach { tap("$it") }
        assertText("Hallo", "text")
        turn(UiAutomation.ROTATION_FREEZE_0)
        tap(KeyCode.DELETE)
        assertText("Hall", "text")
    }

    private fun turn(rotation: Int) {
        ui.setRotation(rotation)
        SystemClock.sleep(2500)
        if (placeOrNull("l") == null) field("text")!!.let { val spot = Rect().also(it::getBoundsInScreen); touch(spot.left + 60f, spot.exactCenterY()) }
        waitFor("Tastatur nach dem Drehen") { placeOrNull("l") }
        SystemClock.sleep(800)
    }

    @Test fun nichts_davon_steht_im_Protokoll() {
        shell("logcat -c")
        open("password")
        "qwertzuq".forEach { tap("$it") }
        open("text")
        "Qwertzuq ".forEach { tap("$it") }
        SystemClock.sleep(500)
        assertTrue("qwertzuq" !in shell("logcat -d").lowercase())
    }
}
