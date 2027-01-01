// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog

/**
 * „Problem melden“: Die App zeigt den ganzen Text, dann öffnet sie die Mail-App. Abschicken tut der Mensch selbst.
 * Hier darf nie etwas Getipptes, Gelerntes oder aus der Zwischenablage hinein, auch nicht der Name einer eigenen Belegung.
 */
object ProblemReport {
    const val ADDRESS = "kontakt@reiswienudel.de"

    fun subject(context: Context) = context.getString(R.string.report_subject, BuildConfig.VERSION_NAME)

    fun text(context: Context): String {
        val language = SubtypeSettings.getSelectedSubtype(context.prefs()).locale()
        val device = Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL
        return context.getString(R.string.report_body, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, device, language.getDisplayName(context.resources.configuration.locales[0]))
    }

    /** `false`, wenn es keine Mail-App gibt. */
    fun openMail(context: Context) = try {
        context.startActivity(
            Intent(Intent.ACTION_SENDTO, "mailto:$ADDRESS".toUri())
                .putExtra(Intent.EXTRA_SUBJECT, subject(context))
                .putExtra(Intent.EXTRA_TEXT, text(context))
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    fun everything(context: Context) = ADDRESS + "\n" + subject(context) + "\n\n" + text(context)

    fun copy(context: Context) =
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(subject(context), everything(context)))
}

@Composable
fun ProblemReportDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var noMail by rememberSaveable { mutableStateOf(false) }
    // Der Dialog schließt sich nach jeder Bestätigung selbst. Fehlt die Mail-App, bleibt er offen und bietet das Kopieren an.
    var stay = false
    ThreeButtonAlertDialog(
        onDismissRequest = { if (stay) stay = false else onClose() },
        onConfirmed = {
            if (noMail) ProblemReport.copy(context)
            else if (!ProblemReport.openMail(context)) {
                noMail = true
                stay = true
            }
        },
        title = { Text(stringResource(if (noMail) R.string.report_no_mail else R.string.report_title)) },
        content = {
            Text(
                if (noMail) stringResource(R.string.report_no_mail_text) + "\n\n" + ProblemReport.everything(context)
                else stringResource(R.string.report_explain) + "\n\n" + ProblemReport.text(context)
            )
        },
        scrollContent = true,
        // Manche Mail-Apps übernehmen nur die Adresse und lassen den Text weg
        onNeutral = { ProblemReport.copy(context) },
        neutralButtonText = if (noMail) null else stringResource(R.string.report_copy_text),
        confirmButtonText = stringResource(if (noMail) R.string.report_copy else R.string.report_open_mail),
    )
}
