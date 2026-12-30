// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.R

// Beides gibt es nur in Testfassungen, darum stehen die Texte hier und nicht bei den Übersetzungen.

/** Die Zeile auf der Hauptseite der Einstellungen. Dort sieht man auch, ob gerade mitgeschrieben wird. */
@Composable
fun TypingLogEntry(open: () -> Unit) {
    val on = TypingLog.isOn(LocalContext.current)
    Spacer(Modifier.height(12.dp))
    Segments({
        Line(
            TypingLog.TITLE, text = if (on) "Schreibt gerade mit" else "Nur in der Testfassung, zurzeit aus",
            start = { Symbol(if (on) R.drawable.lucide_triangle_exclamation_point else R.drawable.lucide_list_checks) }, onClick = open,
        )
    })
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TypingLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(TypingLog.isOn(context)) }
    var lines by remember { mutableStateOf(TypingLog.read(context)) }
    fun text() = (listOf("gut\t${TypingLog.good(context)}\t${BuildConfig.VERSION_NAME}") + lines).joinToString("\n")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) context.contentResolver.openOutputStream(uri)?.use { it.write(text().toByteArray()) }
    }
    SubPage(TypingLog.TITLE, onBack) {
        TextBlock("Schreibt mit, wenn die Autokorrektur ein Wort ersetzt, ein unbekanntes stehen lässt oder du etwas selbst verbesserst, dazu die Vorschläge und wo deine Finger lagen. " +
            "Das Wort davor steht nur dabei, wenn es ein Allerweltswort ist. Richtig getippte Wörter werden nur gezählt.\n\n" +
            "Mailadressen, Links, Zahlen und Codes bleiben draußen, ebenso Passwortfelder und private Fenster. Namen können vorkommen, darum sieh die Liste vor dem Speichern durch. " +
            "Jeder Eintrag verschwindet nach ${TypingLog.DAYS} Tagen. Ausschalten löscht alles.")
        Headline("Mitschreiben")
        Segments({ ToggleLine("Mitschreiben", on, { on = it; TypingLog.turn(context, it); lines = TypingLog.read(context) }) })
        if (!on) return@SubPage
        Headline("${lines.size} Einträge, ${TypingLog.good(context)} Wörter richtig getippt")
        if (lines.isEmpty()) return@SubPage
        TextBlock("In der Datei steht, was hier darunter steht, dazu die Punkte der Vorschläge, die Stärke und wo deine Finger lagen.")
        Row(Modifier.padding(horizontal = Look.edge, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            Button({
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text()), null))
            }) { Text("Teilen") }
            FilledTonalButton({ save.launch("tippprotokoll.txt") }) { Text("Als Datei speichern") }
        }
        Headline("Was darin steht, Neues zuerst")
        Segments(*lines.reversed().map<String, @Composable () -> Unit> { line ->
            {
                val parts = line.split('\t') + listOf("", "", "", "", "")
                Line(
                    if (parts[3] == parts[4]) parts[3] else "${parts[3]} → ${parts[4]}",
                    text = listOf(parts[1], if (parts[2] == NgramContext.BEGINNING_OF_SENTENCE_TAG) "Satzanfang" else parts[2], parts[5].split(' ').joinToString(", ") { it.substringBefore(':') }).filter { it.isNotEmpty() }.joinToString(" · "),
                    end = {
                        IconButton({ TypingLog.delete(context, line); lines = TypingLog.read(context) }, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(R.drawable.lucide_trash), "Eintrag löschen")
                        }
                    },
                )
            }
        }.toTypedArray())
    }
}
