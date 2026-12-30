// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.settings

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import android.app.backup.BackupAgent
import de.reiswienudel.tastatur.AndroidBackup
import de.reiswienudel.tastatur.DictionaryChecksum
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.database.Database
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.readFloatingWidth
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.preferences.recoverFromInterruptedRestore
import helium314.keyboard.settings.preferences.restoreBackup
import helium314.keyboard.settings.preferences.writeBackup
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Die Sicherung in eine Datei: Eine schlechte Datei darf nichts kosten, weder gelernte Wörter noch Belegungen, Schrift oder Einstellungen. */
@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val learned get() = File(context.filesDir, LEARNED)
    private val font get() = File(DeviceProtectedUtils.getFilesDir(context), "custom_font")

    @BeforeTest fun start() {
        forgetDatabase()
        write("alt")
    }

    @AfterTest fun forgetDatabase() = listOf(Database::class.java, ClipboardDao::class.java).forEach { type ->
        type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun write(text: String) {
        learned.apply { parentFile!!.mkdirs() }.writeText(text)
        font.writeText(text)
        context.prefs().edit { clear().putString("probe", text) }
        context.protectedPrefs().edit { clear().putString("probe", text) }
        ClipboardDao.getInstance(context)!!.apply { clear() }.insertNewEntry(1, true, text, null, null, null)
    }

    private fun stored(): List<String?> {
        val clips = context.openOrCreateDatabase(Database.NAME, Context.MODE_PRIVATE, null).use { db ->
            db.rawQuery("SELECT TEXT FROM CLIPBOARD", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        }
        return listOf(learned.readText(), font.readText(), context.prefs().getString("probe", null), context.protectedPrefs().getString("probe", null)) + clips
    }

    private fun assertNothingLeftOver() = listOf(context.filesDir, DeviceProtectedUtils.getFilesDir(context)).forEach {
        assertFalse(File(it.path + "2").exists())
        assertFalse(File(it.path + "_new").exists())
        assertFalse(File(it.path + "_done").exists())
    }

    private fun backup() = ByteArrayOutputStream().also { writeBackup(context, it) }.toByteArray()

    private fun zip(vararg entries: Pair<String, ByteArray>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    @Test fun Sichern_und_Wiederherstellen() {
        val file = backup()
        write("neu")
        assertEquals(List(5) { "neu" }, stored())
        restoreBackup(context, file.inputStream())
        assertEquals(List(5) { "alt" }, stored())
        assertNothingLeftOver()
    }

    /** Was hier steht, nennt auch der Hinweis vor dem Sichern. Kommt etwas dazu, muss er mit. */
    @Test fun in_der_Datei_steht_nur_was_der_Hinweis_nennt() {
        File(context.filesDir, "geheim.txt").writeText("x")
        val names = ZipInputStream(backup().inputStream()).use { zip -> generateSequence { zip.nextEntry?.name }.toSet() }
        assertEquals(setOf(LEARNED, "unprotected/custom_font", Database.NAME, "preferences.json", "protected_preferences.json"), names)
    }

    private fun names(file: ByteArray) = ZipInputStream(file.inputStream()).use { zip -> generateSequence { zip.nextEntry?.name }.toSet() }

    @Test fun Android_bekommt_alles_ausser_der_Zwischenablage() {
        File(context.filesDir, "clipboard").apply { mkdirs() }.resolve("bild").writeText("x")
        listOf(BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER).forEach { flag ->
            val file = AndroidBackup.content(context, flag, Long.MAX_VALUE)!!
            assertEquals(setOf(LEARNED, "unprotected/custom_font", "preferences.json", "protected_preferences.json"), names(file))
        }
        val file = AndroidBackup.content(context, BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, Long.MAX_VALUE)!!
        write("neu")
        restoreBackup(context, file.inputStream())
        assertEquals(List(4) { "alt" } + "neu", stored())
        assertNothingLeftOver()
    }

    @Test fun Android_bekommt_unverschluesselt_nichts_und_ausgeschaltet_etwas_Leeres() {
        assertEquals(null, AndroidBackup.content(context, 0, Long.MAX_VALUE))
        context.prefs().edit { putBoolean(AndroidBackup.ON, false) }
        listOf(0, BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER).forEach {
            assertEquals(0, AndroidBackup.content(context, it, Long.MAX_VALUE)!!.size)
        }
    }

    @Test fun grosse_Dateien_verhindern_die_Android_Sicherung_nicht() {
        font.writeBytes(ByteArray(500_000).also { java.util.Random(1).nextBytes(it) })
        val file = AndroidBackup.content(context, BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, 300_000)!!
        assertEquals(setOf(LEARNED, "preferences.json", "protected_preferences.json"), names(file))
        assertEquals(null, AndroidBackup.content(context, BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED, 1000))
    }

    @Test fun eine_unbrauchbare_Datei_aendert_nichts() {
        val good = backup()
        write("neu")
        val bad = mapOf(
            "leer" to ByteArray(0),
            "keine Sicherung" to "Hallo".toByteArray(),
            "fremd" to zip("bild.png" to ByteArray(9)),
            "kaputte Einstellungen" to zip(LEARNED to "alt".toByteArray(), "preferences.json" to "string settings\n{\"probe\": ".toByteArray(), PROTECTED),
        )
        bad.forEach { (name, file) ->
            assertFails(name) { restoreBackup(context, file.inputStream()) }
            assertEquals(List(5) { "neu" }, stored(), name)
            assertNothingLeftOver()
        }
    }

    /** Das Speichern oder Kopieren brach ab: mitten in einem Teil oder genau zwischen zweien, wo das Lesen von selbst keinen Fehler meldet. */
    @Test fun eine_abgebrochene_Datei_aendert_nichts() {
        val good = backup()
        write("neu")
        val starts = (0..good.size - 4).filter { good[it] == 'P'.code.toByte() && good[it + 1] == 'K'.code.toByte() && good[it + 2] == 3.toByte() && good[it + 3] == 4.toByte() }
        assertEquals(5, starts.size)
        (starts + starts.map { it + 10 } + starts.map { it + 60 } + (starts.last() - 5)).forEach { length ->
            assertFails("$length") { restoreBackup(context, good.copyOf(length).inputStream()) }
            assertEquals(List(5) { "neu" }, stored(), "$length")
            assertNothingLeftOver()
        }
    }

    /** Die Datei lässt sich lesen, aber der Tausch scheitert ganz am Ende an der Datenbank. */
    @Test fun scheitert_der_Tausch_kommt_alles_zurueck() {
        val other = File(context.cacheDir, "ohne_tabelle.db")
        SQLiteDatabase.openOrCreateDatabase(other, null).use {
            it.execSQL("CREATE TABLE ANDERE (ID INTEGER)")
            it.version = 3
        }
        val file = zip(
            LEARNED to "alt".toByteArray(), "unprotected/custom_font" to "alt".toByteArray(),
            "preferences.json" to "string settings\n{\"probe\": \"alt\"}".toByteArray(), PROTECTED, Database.NAME to other.readBytes(),
        )
        write("neu")
        assertFails { restoreBackup(context, file.inputStream()) }
        assertEquals(List(5) { "neu" }, stored())
        assertNothingLeftOver()
    }

    /** Das Handy geht mitten im Tausch aus: Beim nächsten Start liegt der alte Stand wieder da. Nach einem fertigen Tausch bleibt der neue. */
    @Test fun unterbrochenes_Wiederherstellen_wird_zurueckgenommen() {
        val folders = listOf(context.filesDir, DeviceProtectedUtils.getFilesDir(context))
        folders.forEach { it.renameTo(File(it.path + "2")) }
        folders.first().mkdirs()
        learned.apply { parentFile!!.mkdirs() }.writeText("halb")
        recoverFromInterruptedRestore(context)
        assertEquals("alt", learned.readText())
        assertEquals("alt", font.readText())
        assertNothingLeftOver()
        val file = backup()
        write("neu")
        restoreBackup(context, file.inputStream())
        recoverFromInterruptedRestore(context)
        assertEquals("alt", learned.readText())
    }

    /** Von Hand verändert: Ein unbekannter Wert fällt auf den Standard, ein Wert der falschen Art lässt alles, wie es war. */
    @Test fun veraenderte_Einstellungen_hindern_die_Tastatur_nicht_am_Starten() {
        restoreBackup(context, zip("preferences.json" to "string settings\n{\"toolbar_mode\": \"QUATSCH\"}".toByteArray(), PROTECTED).inputStream())
        assertEquals(ToolbarMode.EXPANDABLE, Settings.readToolbarMode(context.prefs()))
        write("neu")
        val broken = listOf("toolbar_mode", "toolbar_keys", "pinned_toolbar_keys", "clipboard_toolbar_keys", "enabled_subtypes", "emoji_skin_tone", "icon_style", "text_replacements",
            "keyboard_height_scale_true_true", "side_padding_scale_false_true_true", "floating_width1812", "layout_PHONE", "theme_colors_night")
            .map { "boolean settings\n{\"$it\": true}" } +
            listOf("auto_correction", "debug_mode", "force_non_distinct_multitouch", "show_suggestion_infos", "always_show_suggestions", "auto_hide_toolbar", "save_subtype_per_app", "version_code",
                "split_keyboard_landscape", "theme_auto_day_night")
                .map { "string settings\n{\"$it\": \"ja\"}" }
        broken.forEach { settings ->
            assertFails(settings) { restoreBackup(context, zip("preferences.json" to settings.toByteArray(), PROTECTED).inputStream()) }
            assertEquals(List(5) { "neu" }, stored(), settings)
        }
    }

    /** Von Hand verändert: Mit Höhe 0 erschiene gar keine Tastatur. Erlaubte Werte bleiben, wie sie sind. */
    @Test fun unsinnige_Zahlen_werden_begrenzt() {
        val floats = "float settings\n{\"keyboard_height_scale_false_false\": 0.0, \"bottom_row_scale_true_false\": -1.0, \"side_padding_scale_false_true_true\": 99.0, \"font_scale\": 1.2}"
        val ints = "int settings\n{\"key_longpress_timeout\": 0, \"floating_width${context.resources.displayMetrics.widthPixels}\": 0}"
        restoreBackup(context, zip("preferences.json" to "$floats\n$ints".toByteArray(), PROTECTED).inputStream())
        val prefs = context.prefs()
        assertEquals(0.3f, prefs.getFloat("keyboard_height_scale_false_false", 9f))
        assertEquals(0.5f, prefs.getFloat("bottom_row_scale_true_false", 9f))
        assertEquals(3f, prefs.getFloat("side_padding_scale_false_true_true", 9f))
        assertEquals(1.2f, prefs.getFloat("font_scale", 9f))
        assertEquals(100, prefs.getInt(Settings.PREF_KEY_LONGPRESS_TIMEOUT, 9))
        assertEquals(200, readFloatingWidth(context))
    }

    /** Die Prüfsumme kommt nicht mit in die Sicherung, darum muss eine beschädigte Datei schon vorher auffallen. */
    @Test fun beschaedigtes_Gelerntes_kommt_nicht_in_die_Sicherung() {
        fun names() = ZipInputStream(backup().inputStream()).use { zip -> generateSequence { zip.nextEntry?.name }.toSet() }
        DictionaryChecksum.write(learned.parentFile!!)
        assertTrue(LEARNED in names())
        learned.writeText("kaputt")
        assertFalse(LEARNED in names())
        assertTrue("unprotected/custom_font" in names())
    }

    /** Ein Name mit „..“ darf nicht aus dem Ordner hinausführen. */
    @Test fun eine_Datei_schreibt_nie_ausserhalb_des_Ordners() {
        restoreBackup(context, zip(LEARNED to "alt".toByteArray(), "clipboard/../../fremd" to "x".toByteArray(), "preferences.json" to ByteArray(0), PROTECTED).inputStream())
        assertEquals("alt", learned.readText())
        assertFalse(File(context.filesDir.parentFile, "fremd").exists())
    }

    private companion object {
        val PROTECTED = "protected_preferences.json" to "string settings\n{\"probe\": \"alt\"}".toByteArray()
        const val LEARNED = "UserHistoryDictionary.de.dict/UserHistoryDictionary.de.dict.body"
    }
}
