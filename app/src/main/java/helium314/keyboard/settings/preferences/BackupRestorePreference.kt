// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-30 for this app, see NOTICE.md.
package helium314.keyboard.settings.preferences

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import de.reiswienudel.tastatur.AndroidBackup
import de.reiswienudel.tastatur.CorrectionStrength
import de.reiswienudel.tastatur.DictionaryChecksum
import de.reiswienudel.tastatur.Replacements
import de.reiswienudel.tastatur.MixUps
import de.reiswienudel.tastatur.TouchSpots
import helium314.keyboard.dictionarypack.DictionaryPackConstants
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.emoji.SupportedEmojis
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.FileUtils
import helium314.keyboard.latin.database.Database
import helium314.keyboard.latin.personalization.PersonalizationHelper
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.protectedPrefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.InfoDialog
import helium314.keyboard.settings.filePicker
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import androidx.core.content.edit
import helium314.keyboard.latin.checkVersionUpgrade
import helium314.keyboard.latin.transferOldPinnedClips
import helium314.keyboard.latin.utils.IntentUtils

@Composable
fun BackupRestorePreference(setting: Setting) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val ctx = LocalContext.current
    val resources = LocalResources.current
    var error: String? by rememberSaveable { mutableStateOf(null) }
    val backupLauncher = backupLauncher { error = it }
    val restoreLauncher = restoreLauncher { error = it }
    Preference(name = setting.title, onClick = { showDialog = true }, description = setting.description, icon = R.drawable.page_backup)
    if (showDialog) {
        ConfirmationDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.backup_restore_title)) },
            content = { Text(stringResource(R.string.backup_restore_message)) },
            confirmButtonText = stringResource(R.string.button_backup),
            neutralButtonText = stringResource(R.string.button_restore),
            onNeutral = {
                showDialog = false
                val intent = IntentUtils.getResolvableTypeIntent(ctx, "application/zip")
                    .setAction(Intent.ACTION_OPEN_DOCUMENT)
                restoreLauncher.launch(intent)
            },
            onConfirmed = {
                val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Calendar.getInstance().time)
                val intent = IntentUtils.getResolvableTypeIntent(ctx, "application/zip")
                    .setAction(Intent.ACTION_CREATE_DOCUMENT)
                    .putExtra(
                        Intent.EXTRA_TITLE,
                        resources.getString(R.string.english_ime_name)
                            .replace(" ", "_") + "_backup_$currentDate.zip"
                    )
                backupLauncher.launch(intent)
            }
        )
    }
    if (error != null) {
        InfoDialog(
            if (error!!.startsWith("b"))
                stringResource(R.string.backup_error, error!!.drop(1))
            else stringResource(R.string.restore_error, error!!.drop(1))
        ) { error = null }
    }
}

@Composable
private fun backupLauncher(onError: (String) -> Unit): ManagedActivityResultLauncher<Intent, ActivityResult> {
    val ctx = LocalContext.current
    return filePicker { uri ->
        val wait = CountDownLatch(1)
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                ctx.contentResolver.openOutputStream(uri)!!.use { writeBackup(ctx, it) }
            } catch (t: Throwable) {
                onError("b" + t.message.orEmpty())
                Log.w("AdvancedScreen", "error during backup", t)
            } finally {
                wait.countDown()
            }
        }
        wait.await()
    }
}

@Composable
private fun restoreLauncher(onError: (String) -> Unit): ManagedActivityResultLauncher<Intent, ActivityResult> {
    val ctx = LocalContext.current
    val resources = LocalResources.current
    return filePicker { uri ->
        val wait = CountDownLatch(1)
        var restored = false
        Settings.getInstance().stopListener()
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                ctx.contentResolver.openInputStream(uri)!!.use { restoreBackup(ctx, it) }
                restored = true
            } catch (t: Throwable) {
                onError("r" + t.message.orEmpty())
                Log.w("AdvancedScreen", "error during restore", t)
            } finally {
                wait.countDown()
            }
        }
        wait.await()
        if (restored)
            Toast.makeText(ctx, resources.getString(R.string.backup_restored), Toast.LENGTH_LONG).show()
        checkVersionUpgrade(ctx)
        transferOldPinnedClips(ctx)
        Settings.getInstance().startListener()
        SubtypeSettings.reloadEnabledSubtypes(ctx)
        val newDictBroadcast = Intent(DictionaryPackConstants.NEW_DICTIONARY_INTENT_ACTION)
        ctx.getActivity()?.sendBroadcast(newDictBroadcast)
        LayoutUtilsCustom.onLayoutFileChanged()
        LayoutUtilsCustom.removeMissingLayouts(ctx)
        (ctx.getActivity() as? SettingsActivity)?.prefChanged()
        SupportedEmojis.load(ctx)
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }
}

/**
 *  Writes the typed words information, user-added dictionaries, clipboard and settings into a zip file. Nothing in there is encrypted.
 *  Images, fonts and dictionaries from the user are left out if not [big].
 */
internal fun writeBackup(ctx: Context, out: OutputStream, clipboard: Boolean = true, big: Boolean = true) {
    val patterns = backupFilePatterns - (if (clipboard) emptySet() else setOf(clipboardPattern)) - (if (big) emptySet() else bigFilePatterns)
    ZipOutputStream(out).use { zip ->
        fun add(name: String, file: File) {
            zip.putNextEntry(ZipEntry(name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        // Damaged learned words would be accepted when restoring, because the checksum is not in the backup. The keyboard starts anew with them anyway.
        fun addMatching(dir: File, prefix: String) = dir.walk().onEnter { DictionaryChecksum.matches(it) }.filter { it.isFile }.forEach { file ->
            val path = file.relativeTo(dir).path
            if (patterns.any { path.matches(it) })
                add(prefix + path, file)
        }
        addMatching(ctx.filesDir, "")
        addMatching(DeviceProtectedUtils.getFilesDir(ctx), UNPROTECTED)
        val dbFile = ctx.getDatabasePath(Database.NAME)
        if (clipboard && dbFile.exists())
            add(Database.NAME, dbFile)
        zip.putNextEntry(ZipEntry(PREFS_FILE_NAME))
        settingsToJsonStream(ctx.prefs().all, zip)
        zip.closeEntry()
        zip.putNextEntry(ZipEntry(PROTECTED_PREFS_FILE_NAME))
        settingsToJsonStream(ctx.protectedPrefs().all, zip)
        zip.closeEntry()
    }
}

/**
 *  Reads the whole backup before touching anything, so a broken or foreign file changes nothing.
 *  Only then current files and settings are exchanged. If that fails, everything is put back.
 */
internal fun restoreBackup(ctx: Context, input: InputStream) {
    val files = Exchange(ctx.filesDir)
    val deviceProtectedFiles = Exchange(DeviceProtectedUtils.getFilesDir(ctx))
    val restoredDb = ctx.getDatabasePath(Database.NAME + "_restored")
    var newPrefs: Map<String, Any>? = null
    var newProtectedPrefs: Map<String, Any>? = null
    try {
        restoredDb.delete()
        files.prepare()
        deviceProtectedFiles.prepare()
        ZipInputStream(input).use { zip ->
            while (true) {
                val name = (zip.nextEntry ?: break).name
                val inFiles = name.removePrefix(UNPROTECTED)
                if (name == Database.NAME)
                    FileUtils.copyStreamToNewFile(zip, restoredDb)
                else if (name == PREFS_FILE_NAME)
                    newPrefs = readSettings(zip)
                else if (name == PROTECTED_PREFS_FILE_NAME)
                    newProtectedPrefs = readSettings(zip)
                else if (backupFilePatterns.any { inFiles.matches(it) })
                    restoreEntryToDir(zip, (if (name == inFiles) files else deviceProtectedFiles).new, inFiles)
            }
        }
        // Both are always written, and last. ZipInputStream does not complain about a file that was cut off between two entries.
        if (newPrefs == null || newProtectedPrefs == null)
            throw IOException("the file is incomplete or not a backup of this keyboard")
        if ((newPrefs.orEmpty().entries + newProtectedPrefs.orEmpty().entries).any { (key, value) -> isWrongKind(key, value) })
            throw IOException("settings in the file are damaged")

        val oldPrefs = ctx.prefs().all.toMap()
        val oldProtectedPrefs = ctx.protectedPrefs().all.toMap()
        try {
            PersonalizationHelper.closeAllForExchange()
            files.exchange()
            deviceProtectedFiles.exchange()
            PersonalizationHelper.closeAllForExchange() // in case one was opened again in between
            newPrefs?.let { ctx.prefs().replaceAll(it.mapValues(::withinRange)) }
            newProtectedPrefs?.let { ctx.protectedPrefs().replaceAll(it.mapValues(::withinRange)) }
            tryNewSettings(ctx)
            Database.copyFromDb(restoredDb, ctx) // last, because it does everything or nothing
        } catch (t: Throwable) {
            files.undo()
            deviceProtectedFiles.undo()
            PersonalizationHelper.closeAllForExchange()
            ctx.prefs().replaceAll(oldPrefs)
            ctx.protectedPrefs().replaceAll(oldProtectedPrefs)
            throw t
        }
        File(ctx.filesDir, "clipboard").mkdirs() // expected by ClipboardDao, but only in the backup if there was something in it
        files.finish()
        deviceProtectedFiles.finish()
    } finally {
        files.new.deleteRecursively()
        deviceProtectedFiles.new.deleteRecursively()
        restoredDb.delete()
    }
}

/** If the app was stopped in the middle of [restoreBackup], the old files are still next to the current ones. Call before anything opens them. */
fun recoverFromInterruptedRestore(ctx: Context) = runCatching {
    listOf(ctx.filesDir, DeviceProtectedUtils.getFilesDir(ctx)).distinct().forEach { Exchange(it).recover() }
}

/** A folder and its successor, side by side so that exchanging them is only a matter of renaming. */
private class Exchange(private val current: File) {
    val new = File(current.path + "_new")
    val old = File(current.path + "2")
    private val done = File(current.path + "_done")
    private var moved = false

    fun prepare() {
        new.deleteRecursively()
        if (!new.mkdirs()) throw IOException("could not create folder")
    }

    fun exchange() {
        old.deleteRecursively()
        if (!current.renameTo(old)) throw IOException("could not move current files")
        moved = true
        if (!new.renameTo(current)) throw IOException("could not move restored files")
    }

    fun undo() {
        if (!moved) return
        current.deleteRecursively()
        old.renameTo(current)
    }

    /** Renamed first: as long as [old] exists, it is complete, see [recover]. */
    fun finish() {
        done.deleteRecursively()
        old.renameTo(done)
        done.deleteRecursively()
    }

    fun recover() {
        done.deleteRecursively()
        new.deleteRecursively()
        if (!old.exists()) return
        current.deleteRecursively()
        old.renameTo(current)
    }
}

@Suppress("UNCHECKED_CAST") // it is checked... but whatever (except string set, because can't check for that))
private fun settingsToJsonStream(settings: Map<String?, Any?>, out: OutputStream) {
    val booleans = settings.filter { it.key is String && it.value is Boolean } as Map<String, Boolean>
    val ints = settings.filter { it.key is String && it.value is Int } as Map<String, Int>
    val longs = settings.filter { it.key is String && it.value is Long } as Map<String, Long>
    val floats = settings.filter { it.key is String && it.value is Float } as Map<String, Float>
    val strings = settings.filter { it.key is String && it.value is String } as Map<String, String>
    val stringSets = settings.filter { it.key is String && it.value is Set<*> } as Map<String, Set<String>>
    // now write
    out.write("boolean settings\n".toByteArray())
    out.write(Json.encodeToString(booleans).toByteArray())
    out.write("\nint settings\n".toByteArray())
    out.write(Json.encodeToString(ints).toByteArray())
    out.write("\nlong settings\n".toByteArray())
    out.write(Json.encodeToString(longs).toByteArray())
    out.write("\nfloat settings\n".toByteArray())
    out.write(Json.encodeToString(floats).toByteArray())
    out.write("\nstring settings\n".toByteArray())
    out.write(Json.encodeToString(strings).toByteArray())
    out.write("\nstring set settings\n".toByteArray())
    out.write(Json.encodeToString(stringSets).toByteArray())
}

private fun readSettings(input: InputStream): Map<String, Any> {
    val i = input.readBytes().decodeToString().lines().iterator()
    val settings = mutableMapOf<String, Any>()
    try {
        while (i.hasNext()) {
            when (i.next()) {
                "boolean settings" -> settings += Json.decodeFromString<Map<String, Boolean>>(i.next())
                "int settings" -> settings += Json.decodeFromString<Map<String, Int>>(i.next())
                "long settings" -> settings += Json.decodeFromString<Map<String, Long>>(i.next())
                "float settings" -> settings += Json.decodeFromString<Map<String, Float>>(i.next())
                "string settings" -> settings += Json.decodeFromString<Map<String, String>>(i.next())
                "string set settings" -> settings += Json.decodeFromString<Map<String, Set<String>>>(i.next())
            }
        }
    } catch (_: Exception) { // the message could contain content of the file
        throw IOException("settings in the file are damaged")
    }
    return settings
}

/** Settings that are necessary for starting, but that [tryNewSettings] does not read, or only in some text fields, by night, in landscape or unfolded. */
private val otherSettings = mapOf(
    Boolean::class.javaObjectType to listOf(
        DebugSettings.PREF_DEBUG_MODE, DebugSettings.PREF_FORCE_NON_DISTINCT_MULTITOUCH, DebugSettings.PREF_SHOW_SUGGESTION_INFOS,
        Settings.PREF_ALWAYS_SHOW_SUGGESTIONS, Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT, Settings.PREF_AUTO_HIDE_TOOLBAR,
        Settings.PREF_SAVE_SUBTYPE_PER_APP, Settings.PREF_ONE_HANDED_MODE_PREFIX, Settings.PREF_FLOATING_ENABLED_PREFIX, Replacements.ON, AndroidBackup.ON, CorrectionStrength.ON, TouchSpots.ON,
        Settings.PREF_THEME_DAY_NIGHT, Settings.PREF_ENABLE_SPLIT_KEYBOARD, Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE, Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE,
    ),
    Int::class.javaObjectType to listOf(
        Settings.PREF_VERSION_CODE, Settings.PREF_ONE_HANDED_GRAVITY_PREFIX, Settings.PREF_FLOATING_HEIGHT_PREFIX, Settings.PREF_FLOATING_WIDTH_PREFIX,
        Settings.PREF_FLOATING_POS_X_PREFIX, Settings.PREF_FLOATING_POS_Y_PREFIX, Settings.PREF_USER_MORE_COLORS_PREFIX,
    ),
    Float::class.javaObjectType to listOf(
        Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, Settings.PREF_BOTTOM_ROW_SCALE_PREFIX,
        Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, Settings.PREF_SIDE_PADDING_SCALE_PREFIX, Settings.PREF_KEY_GAP_SCALE_PREFIX,
        Settings.PREF_ONE_HANDED_SCALE_PREFIX, CorrectionStrength.SHIFT,
    ),
    String::class.java to listOf(
        Settings.PREF_TOOLBAR_KEYS, Settings.PREF_PINNED_TOOLBAR_KEYS, Settings.PREF_CLIPBOARD_TOOLBAR_KEYS, Settings.PREF_ENABLED_SUBTYPES,
        Settings.PREF_EMOJI_SKIN_TONE, Settings.PREF_ICON_STYLE, Settings.PREF_THEME_COLORS_NIGHT, Settings.PREF_LAYOUT_PREFIX,
        Settings.PREF_SAVED_APP_SUBTYPE_PREFIX, Settings.PREF_USER_COLORS_PREFIX, Settings.PREF_USER_ALL_COLORS_PREFIX, Replacements.ALL, TouchSpots.ALL, MixUps.ALL,
    ),
)

/** Some names end with "_true_false" for orientation and folding, or with the width of the screen. */
private val perScreen = Regex("(_true|_false)+$|[0-9]+$")

private fun isWrongKind(key: String, value: Any): Boolean {
    val name = key.replace(perScreen, "")
    return otherSettings.any { (kind, names) -> !kind.isInstance(value) && names.any { name == it || it.endsWith("_") && key.startsWith(it) } }
}

/** What the sliders in the settings allow. With other numbers, such as a height of 0, there may be no usable keyboard. */
private val ranges = mapOf(
    Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX to 0.3f..1.5f,
    Settings.PREF_BOTTOM_ROW_SCALE_PREFIX to 0.5f..2f,
    Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX to 0f..5f,
    Settings.PREF_SIDE_PADDING_SCALE_PREFIX to 0f..3f,
    Settings.PREF_KEY_GAP_SCALE_PREFIX to 0.5f..2.5f,
    Settings.PREF_SPLIT_SPACER_SCALE_PREFIX to 0.5f..2f,
    Settings.PREF_ONE_HANDED_SCALE_PREFIX to 0.5f..2.5f,
    Settings.PREF_FONT_SCALE to 0.5f..1.5f,
    Settings.PREF_HINT_FONT_SCALE to 0.5f..1.5f,
    Settings.PREF_EMOJI_FONT_SCALE to 0.5f..1.5f,
    Settings.PREF_KEY_LONGPRESS_TIMEOUT to 100f..700f,
    Settings.PREF_LANGUAGE_SWIPE_DISTANCE to 2f..18f,
    Settings.PREF_TOUCHPAD_SENSITIVITY to 0f..100f,
    Settings.PREF_VIBRATION_DURATION_SETTINGS to -1f..100f,
    Settings.PREF_KEYPRESS_SOUND_VOLUME to -0.01f..1f,
    CorrectionStrength.SHIFT to -CorrectionStrength.MOST..CorrectionStrength.MOST,
)

private fun withinRange(setting: Map.Entry<String, Any>): Any {
    val range = ranges[setting.key.replace(perScreen, "")] ?: return setting.value
    return when (val value = setting.value) {
        is Float -> value.coerceIn(range)
        is Int -> value.coerceIn(range.start.toInt(), range.endInclusive.toInt())
        else -> value
    }
}

/** Settings with a wrong kind of value would crash the keyboard whenever it starts. So use them once while everything can still be put back. */
private fun tryNewSettings(ctx: Context) = try {
    SettingsValues(ctx, ctx.prefs(), ctx.resources, InputAttributes(EditorInfo(), false, ctx.packageName))
} catch (_: RuntimeException) { // the message could contain content of the file
    throw IOException("settings in the file are damaged")
}

private fun SharedPreferences.replaceAll(settings: Map<String, *>) = edit {
    clear()
    settings.forEach { (key, value) ->
        when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Boolean -> putBoolean(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
}

private fun restoreEntryToDir(zip: ZipInputStream, baseDir: File, entryName: String) {
    val file = File(baseDir, entryName)
    if (file.canonicalFile.startsWith(baseDir.canonicalFile))
        FileUtils.copyStreamToNewFile(zip, file)
    else Log.w("AdvancedScreen", "skipping unsafe backup entry")
}

/** Prefix of files from the storage that is available before the first unlock. */
private const val UNPROTECTED = "unprotected/"
private const val PREFS_FILE_NAME = "preferences.json"
private const val PROTECTED_PREFS_FILE_NAME = "protected_preferences.json"

private val clipboardPattern = "clipboard/.*".toRegex()

private val bigFilePatterns = setOf(
    "dicts${File.separator}.*${File.separator}.*user\\.dict".toRegex(),
    "custom_background_image.*".toRegex(),
    "custom_font".toRegex(),
    "custom_emoji_font".toRegex(),
)

private val backupFilePatterns by lazy { bigFilePatterns + clipboardPattern + listOf(
    "blacklists${File.separator}.*\\.txt".toRegex(),
    "layouts${File.separator}.*${LayoutUtilsCustom.CUSTOM_LAYOUT_PREFIX}+\\..{0,4}".toRegex(), // can't expect a period at the end, as this would break restoring older backups
    "UserHistoryDictionary.*${File.separator}UserHistoryDictionary.*\\.(body|header)".toRegex(),
) }
