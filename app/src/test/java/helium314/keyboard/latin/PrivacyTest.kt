// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.latin

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.PersistableBundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.tastatur.AndroidBackup
import de.reiswienudel.tastatur.DictionaryChecksum
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.compat.ClipboardManagerCompat
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.emoji.RecentEmojis
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.dictionary.ContactsBinaryDictionary
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLog
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Das Versprechen der App: Nichts Getipptes verlässt das Gerät, steht im Protokoll oder wird aus Passwörtern gelernt. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowHandler::class,
    LearnedWords::class,
])
class PrivacyTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val context: Context = ApplicationProvider.getApplicationContext()

    @BeforeTest fun reset() {
        ShadowInputMethodService.reset()
        LearnedWords.all.clear()
        Queue.clear()
        latinIME.prefs().edit { clear() }
    }

    private fun open(type: Int, options: Int = 0) {
        ShadowInputMethodService.reset()
        ShadowInputMethodService.currentInputType = type
        ShadowInputMethodService.currentImeOptions = options
        val info = EditorInfo().apply {
            inputType = type
            imeOptions = options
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

    @Test fun gewoehnliche_Felder_lernen() {
        open(TEXT)
        write("hello ")
        assertEquals("hello ", ShadowInputMethodService.text)
        assertEquals(listOf("hello"), LearnedWords.all)
    }

    @Test fun Passwortfelder_lernen_nichts_schlagen_nichts_vor_und_vergroessern_nichts() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_POPUP_ON, true) }
        open(TEXT)
        assertTrue(Settings.getValues().mKeyPreviewPopupOn)
        PASSWORDS.forEach { type ->
            open(type)
            assertFalse(Settings.getValues().mKeyPreviewPopupOn, "Vergrößern bei $type")
            assertFalse(Settings.getValues().needsToLookupSuggestions(), "Vorschläge bei $type")
            assertTrue(Settings.getValues().mIncognitoModeEnabled, "Lernen bei $type")
            write("$SECRET ")
            assertEquals("$SECRET ", ShadowInputMethodService.text)
        }
        assertEquals(emptyList(), LearnedWords.all)
        open(TEXT)
        assertTrue(Settings.getValues().mKeyPreviewPopupOn, "danach wieder an")
    }

    /** Auch wenn jemand „Vorschläge immer zeigen“ einschaltet. */
    @Test fun immer_Vorschlaege_gilt_nicht_fuer_Passwoerter() {
        latinIME.prefs().edit {
            putBoolean(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS, true)
            putBoolean(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT, false)
        }
        PASSWORDS.forEach { type ->
            open(type)
            assertFalse(Settings.getValues().needsToLookupSuggestions(), "$type")
        }
    }

    @Test fun private_Fenster_lernen_nichts() {
        open(TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        write("hello ")
        assertEquals("hello ", ShadowInputMethodService.text)
        assertEquals(emptyList(), LearnedWords.all)
    }

    @Test fun Getipptes_steht_nie_im_Protokoll() {
        ShadowLog.clear()
        (PASSWORDS + TEXT).forEach { type ->
            open(type)
            write("$SECRET ")
        }
        Log.e("Test", "Wort $SECRET", IllegalStateException("Wort $SECRET"))
        Log.w("Test", SECRET)
        val lines = ShadowLog.getLogs().map { "${it.tag} ${it.msg} ${it.throwable}" }
        assertEquals(emptyList(), lines.filter { SECRET in it })
        assertTrue(lines.any { "IllegalStateException" in it }, "die Art eines Fehlers bleibt sichtbar")
    }

    @Test fun nur_harmlose_Berechtigungen_auch_durch_Bibliotheken() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        assertEquals(
            setOf(
                "android.permission.VIBRATE", "android.permission.READ_USER_DICTIONARY", "android.permission.WRITE_USER_DICTIONARY",
                "android.permission.READ_CONTACTS", // fragt erst der Schalter „Namen aus den Kontakten“
                // Kennung von AndroidX, gilt nur innerhalb der App und erlaubt nichts.
                "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            ),
            asked,
        )
    }

    @Test fun der_Code_geht_nicht_ins_Netz_und_nicht_am_Protokoll_vorbei() {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" || it.extension == "java" }.toList()
        assertTrue(sources.size > 300, "${sources.size}")
        fun users(vararg words: String) = sources.filter { file -> words.any { it in file.readText() } }.map { it.name }.sorted()
        assertEquals(listOf("Log.kt"), users("android.util.Log"))
        assertEquals(emptyList(), users("java.net.", "HttpURLConnection", "javax.net", "DownloadManager"))
        // MimeTypeMap ist nur eine Tabelle von Dateiendungen im Gerät, alles andere von dort könnte ins Netz.
        assertEquals(listOf("ClipboardDao.kt"), users("android.webkit"))
        assertEquals(emptyList(), sources.filter { "android.webkit" in it.readText().replace("android.webkit.MimeTypeMap", "") }.map { it.name })
        assertEquals(emptyList(), users("printStackTrace(", "getInstalledPackages", "getInstalledApplications", "logcat"))
        assertEquals(listOf("ContactsBinaryDictionary.java"), users("ContactsContract"))
        assertEquals(listOf("AppsBinaryDictionary.java"), users("queryIntentActivities")) // die Namen der Apps, nur mit Schalter
        assertEquals(listOf("JniUtils.java"), users("System.load"))
        // Ein SuggestionSpan gäbe der App auch die nicht gewählten Vorschläge, darunter Gelerntes. Hier bleibt nur einer ohne Inhalt.
        assertEquals(listOf("SuggestionSpanUtils.kt"), users(" SuggestionSpan("))
        assertTrue("SuggestionSpan(context, locale, arrayOf()," in sources.single { it.name == "SuggestionSpanUtils.kt" }.readText())
    }

    @Test fun Verlauf_der_Zwischenablage_ist_aus() {
        assertFalse(Defaults.PREF_ENABLE_CLIPBOARD_HISTORY)
        assertFalse(Defaults.PREF_SUGGEST_CLIPBOARD_CONTENT)
        open(TEXT)
        assertFalse(Settings.getValues().mClipboardHistoryEnabled)
        assertFalse(Settings.getValues().mUseContactsDictionary)
        assertFalse(Settings.getValues().mUseAppsDictionary)
    }

    @Test fun Namen_der_Apps_nur_auf_Wunsch() {
        assertFalse(Defaults.PREF_USE_APPS)
        val left = File(context.filesDir, "apps.de_DE.dict").apply { mkdirs() }
        latinIME.prefs().edit { putBoolean(Settings.PREF_USE_APPS, true) }
        open(TEXT)
        assertTrue(Settings.getValues().mUseAppsDictionary)
        latinIME.prefs().edit { putBoolean(Settings.PREF_USE_APPS, false) }
        open(PASSWORDS.first())
        open(TEXT)
        assertFalse(Settings.getValues().mUseAppsDictionary)
        assertFalse(left.exists(), "Rest nach dem Ausschalten")
    }

    /** Selbst mit erteilter Erlaubnis: Ohne den Schalter fragt die App nie nach Kontakten. Mit ihm nur nach dem Namen. */
    @Test fun Kontakte_nur_auf_Wunsch_und_nur_Namen() {
        val asked = mutableListOf<List<String>>()
        AskedContacts.onQuery = { asked += it }
        Robolectric.buildContentProvider(AskedContacts::class.java).create("com.android.contacts")
        assertFalse(Defaults.PREF_USE_CONTACTS)

        // eingeschaltet, aber ohne Erlaubnis: bleibt aus, auch wenn die Erlaubnis später kommt
        latinIME.prefs().edit { putBoolean(Settings.PREF_USE_CONTACTS, true) }
        open(TEXT)
        assertFalse(Settings.getValues().mUseContactsDictionary)
        shadowOf(context as Application).grantPermissions("android.permission.READ_CONTACTS")
        open(TEXT)
        write("hello ")
        assertFalse(Settings.getValues().mUseContactsDictionary)
        assertEquals(emptyList(), asked)

        latinIME.prefs().edit { putBoolean(Settings.PREF_USE_CONTACTS, true) }
        open(TEXT)
        assertTrue(Settings.getValues().mUseContactsDictionary)
        asked.clear()
        val read = ContactsBinaryDictionary::class.java.getDeclaredMethod("readNames", Context::class.java).apply { isAccessible = true }
        assertEquals(setOf("Zwirbelina Quastenflosser"), read.invoke(null, context))
        assertEquals(listOf(listOf("display_name")), asked)
    }

    /** Auch anders geschrieben ist es derselbe Name und wird nicht gelernt. */
    @Test fun Kontaktnamen_in_jeder_Schreibweise_erkannt() {
        val parts = ContactsBinaryDictionary.partsOf(listOf("Zwirbelina Quastenflosser", "John O’Xarnell", "Anna-Lena Müßig"))
        listOf("quastenflosser", "Quastenflossers", "Quastenflosser's", "Quastenflosser’s", "Zwirbelina-Quastenflosser", "O'Xarnell", "Xarnell", "MÜSSIG", "Anna", "Lenas")
            .forEach { assertTrue(ContactsBinaryDictionary.isPartOfName(it, parts), it) }
        listOf("geht's", "Haus", "Quaste", "o", "s", "").forEach { assertFalse(ContactsBinaryDictionary.isPartOfName(it, parts), it) }
    }

    /** Die C++-Bibliothek stürzt an vielen beschädigten Dateien ab, darum darf sie solche gar nicht erst öffnen. */
    @Test fun ein_beschaedigtes_Woerterbuch_faellt_auf() {
        val folder = File(context.cacheDir, "Test.dict").apply { mkdirs() }
        val body = File(folder, "Test.dict.body").apply { writeBytes(ByteArray(5000) { it.toByte() }) }
        assertTrue(DictionaryChecksum.matches(folder), "ohne Prüfsumme, etwa aus einer Sicherung")
        DictionaryChecksum.write(folder)
        assertTrue(DictionaryChecksum.matches(folder))
        body.writeBytes(body.readBytes().also { it[2500] = 1 })
        assertFalse(DictionaryChecksum.matches(folder))
        File(folder, "checksum").writeText("")
        assertTrue(DictionaryChecksum.matches(folder), "Prüfsumme selbst unlesbar")
    }

    /** Nichts ausgewählt: Die Vorlage kopierte dann das ganze Feld, auch ein Passwort. */
    @Test fun Kopieren_gibt_kein_Passwort_heraus() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        PASSWORDS.forEach { type ->
            clipboard.clearPrimaryClip()
            open(type)
            ShadowInputMethodService.text = SECRET
            ShadowInputMethodService.selectionStart = 0
            ShadowInputMethodService.selectionEnd = SECRET.length
            val visible = type == TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            assertEquals(visible, latinIME.mInputLogic.mConnection.mayCopy(), "$type")
            latinIME.mInputLogic.mConnection.copyText(true)
            val clip = clipboard.primaryClip
            if (visible) assertEquals(true, ClipboardManagerCompat.getClipSensitivity(clip!!.description), "als vertraulich markiert")
            else assertTrue(clip == null || clip.getItemAt(0).text.isNullOrEmpty(), "$type")
        }
    }

    /** Dieselbe Ansicht wird privat, sonst ändert sich nichts: Die Regeln müssen trotzdem neu gelten. */
    @Test fun Wechsel_zu_privat_im_selben_Feld_wird_bemerkt() {
        fun info(options: Int, type: Int = TEXT) = EditorInfo().apply {
            inputType = type
            imeOptions = options
        }
        val secret = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        val open = InputAttributes(info(0), false, "")
        assertTrue(open.isSameInputType(info(0)))
        assertFalse(open.isSameInputType(info(secret)))
        assertFalse(InputAttributes(info(secret), false, "").isSameInputType(info(0)))
        val searchForLearned = info(0).apply { packageName = "app"; privateImeOptions = "app.${InputAttributes.NO_LEARNING}" }
        assertTrue(InputAttributes(searchForLearned, false, "").mNoLearning, "das Suchfeld bei den gelernten Wörtern")
        assertTrue(InputAttributes(info(secret, InputType.TYPE_CLASS_NUMBER), false, "").mNoLearning, "auch bei Zahlen")
    }

    @Test fun Emojis_aus_privaten_Feldern_merkt_sich_niemand() {
        open(TEXT)
        RecentEmojis.clear()
        RecentEmojis.add("😀")
        open(TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        RecentEmojis.add("🎂")
        PASSWORDS.forEach {
            open(it)
            RecentEmojis.add("🎂")
        }
        assertEquals(listOf("😀"), RecentEmojis.get().toList())
    }

    /** Auch wer den Verlauf einschaltet: Was eine App als heikel markiert, etwa ein Passwort aus dem Passwortmanager, kommt nicht hinein. */
    @Test fun Heikles_kommt_nie_in_den_Verlauf_der_Zwischenablage() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true) }
        open(TEXT)
        fun copy(text: String, sensitive: Boolean) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text).apply {
            if (sensitive) description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        })
        copy("harmlos", false)
        copy(SECRET, true)
        assertEquals(listOf<String?>("harmlos"), ClipboardDao.getInstance(context)!!.getAll().map { it.text })
    }

    /** Android nimmt nur die eine Datei mit, die [AndroidBackup] schreibt. Was darin steht, prüft BackupTest. */
    @Test fun Android_sichert_nur_unsere_eine_Datei_und_zu_Google_nur_verschluesselt() {
        val only = listOf("<include domain=\"file\" path=\"${AndroidBackup.NAME}\" />")
        fun lines(text: String) = Regex("<(include|exclude)[^>]*>").findAll(text).map { it.value }.toList()
        val rules = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertEquals(only, lines(rules.substringAfter("<cloud-backup disableIfNoEncryptionCapabilities=\"true\">").substringBefore("</cloud-backup>")))
        assertEquals(only, lines(rules.substringAfter("<device-transfer>").substringBefore("</device-transfer>")))
        assertEquals(only, lines(File("src/main/res/xml/full_backup.xml").readText()))
    }

    private companion object {
        const val SECRET = "geheimnis"
        const val TEXT = InputType.TYPE_CLASS_TEXT
        val PASSWORDS = listOf(
            TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
        )
    }
}

internal class AskedContacts : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor {
        onQuery(columns.orEmpty().toList())
        return MatrixCursor(columns).apply {
            addRow(arrayOf("Zwirbelina Quastenflosser"))
            addRow(arrayOf("nur@adresse.example"))
        }
    }
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0

    companion object {
        var onQuery: (List<String>) -> Unit = {}
    }
}

/** Arbeitet ab, was [ShadowHandler] aus InputLogicTest gesammelt hat. Zwei verschiedene Nachbauten von Handler vertragen sich nicht in einem Lauf. */
internal object Queue {
    private const val UPDATE_STRIP = 2 // wie in InputLogicTest: wartet 500 ms und ist hier unwichtig

    fun clear() {
        messages.clear()
        delayedMessages.clear()
    }

    fun work(ime: LatinIME) {
        while (true) {
            val next = messages.removeFirstOrNull() ?: delayedMessages.removeFirstOrNull() ?: return
            if (next.what != UPDATE_STRIP) ime.mHandler.handleMessage(next)
        }
    }
}

@Implements(DictionaryFacilitatorImpl::class)
class LearnedWords {
    @Implementation
    fun addToUserHistory(suggestion: String, wasAutoCapitalized: Boolean, ngramContext: NgramContext, timeStampInSeconds: Long, blockPotentiallyOffensive: Boolean) {
        all += suggestion
    }

    companion object {
        val all = mutableListOf<String>()
    }
}
