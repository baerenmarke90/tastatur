// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.Context
import android.os.ParcelFileDescriptor
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.preferences.restoreBackup
import helium314.keyboard.settings.preferences.writeBackup
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Die Sicherung durch Android selbst: zu Google oder beim Umzug direkt auf ein neues Handy. Android bekommt eine einzige Datei, dieselbe wie bei
 * „Sichern und Wiederherstellen“, nur ohne den Verlauf der Zwischenablage. So gilt auch beim Zurückholen dieselbe Prüfung.
 */
class AndroidBackup : BackupAgent() {
    private val file get() = File(filesDir, NAME)

    /** Android ruft das zweimal auf, zuerst nur für die Größe. */
    override fun onFullBackup(data: FullBackupDataOutput) {
        val content = content(this, data.transportFlags, data.quota) ?: return
        try {
            fullBackupFile(file.apply { writeBytes(content) }, data)
        } finally {
            file.delete()
        }
    }

    override fun onRestoreFinished() {
        val file = file
        if (!file.exists()) return
        try {
            val content = file.readBytes() // ganz lesen, denn der Ordner darum herum wird gleich ausgetauscht
            file.delete()
            if (content.isEmpty()) return
            if (applicationContext !is App) App.prepare(this) // Android startet die App beim Sichern oft ohne ihre eigene Klasse
            Settings.getInstance().stopListener()
            restoreBackup(this, content.inputStream())
        } catch (t: Throwable) { // dann bleibt alles, wie es war
            Log.w("AndroidBackup", "could not restore: ${t.javaClass.simpleName}")
        } finally {
            file.delete()
        }
    }

    // nur für die alte Art der Sicherung, die hier niemand benutzt
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    companion object {
        const val ON = "android_backup"
        const val ON_BY_DEFAULT = true
        /**
         * Steht genauso in data_extraction_rules.xml und full_backup.xml. Dort muss die Datei selbst stehen, kein Ordner: In einer frisch installierten
         * App gibt es den noch nicht, und dann verwirft Android beim Zurückholen alles darin, ohne einen Fehler zu melden.
         */
        const val NAME = "android_backup.zip"
        private const val SPARE = 100_000L

        /**
         * Was Android mitnehmen darf. Ausgeschaltet ist es eine leere Datei, damit eine frühere Sicherung nicht liegen bleibt.
         * @return null, wenn gar nichts gesichert wird, weil es unverschlüsselt wäre. Dann bleibt eine frühere, verschlüsselte erhalten.
         */
        internal fun content(context: Context, flags: Int, quota: Long): ByteArray? {
            if (!context.prefs().getBoolean(ON, ON_BY_DEFAULT)) return ByteArray(0)
            if (flags and (FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED or FLAG_DEVICE_TO_DEVICE_TRANSFER) == 0) return null
            fun zip(big: Boolean) = ByteArrayOutputStream().also { writeBackup(context, it, clipboard = false, big = big) }.toByteArray()
            // Ein großes Hintergrundbild soll nicht verhindern, dass der Rest gesichert wird.
            return zip(true).takeIf { it.size + SPARE < quota } ?: zip(false).takeIf { it.size + SPARE < quota }
        }
    }
}
