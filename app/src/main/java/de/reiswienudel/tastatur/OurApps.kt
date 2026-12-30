// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import helium314.keyboard.latin.R

/** Die anderen Apps von Reis wie Nudel. Nur Verweise in den Play Store: Ob eine davon installiert ist, fragt die Tastatur nicht. */
object OurApps {
    class App(val name: String, @StringRes val text: Int, val id: String, val color: Color)

    /** Nur, was im Play Store öffentlich ist. Neue Apps hier eintragen, sobald sie es sind. */
    val all = listOf(
        App("Dashi", R.string.our_money, "de.reiswienudel.dashi", Color(0xFF8A6A12)),
        App("Calyni", R.string.our_calendar, "de.reiswienudel.kalender", Color(0xFF1D6E78)),
        App("Notoli", R.string.our_notes, "de.reiswienudel.notizen", Color(0xFF98305C)),
        App("RWN-Mail", R.string.our_mail, "de.reiswienudel.mail", Color(0xFF2F60B0)),
        App("Kontakte", R.string.our_contacts, "de.reiswienudel.kontakte", Color(0xFF2F7D45)),
    )
    const val STORE = "https://play.google.com/store/apps/"
    const val EVERYTHING = STORE + "developer?id=Reis+wie+Nudel+%7C+Philipp+Reis"
}

@Composable
fun OurAppsScreen(onBack: () -> Unit) = SubPage(stringResource(R.string.our_apps_title), onBack) {
    val context = LocalContext.current
    Text(
        stringResource(R.string.our_apps_text), Modifier.padding(horizontal = 28.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(Modifier.height(16.dp))
    Segments(*OurApps.all.map<OurApps.App, @Composable () -> Unit> { app ->
        {
            Line(app.name, text = stringResource(app.text), start = { Initial(app) }, end = { Symbol(R.drawable.lucide_external_link, MaterialTheme.colorScheme.onSurfaceVariant) }) {
                context.openLink(OurApps.STORE + "details?id=" + app.id)
            }
        }
    }.toTypedArray())
    Spacer(Modifier.height(16.dp))
    Segments({ Line(stringResource(R.string.our_apps_all), end = { Symbol(R.drawable.lucide_external_link, MaterialTheme.colorScheme.onSurfaceVariant) }) { context.openLink(OurApps.EVERYTHING) } })
}

@Composable
private fun Initial(app: OurApps.App) = Box(Modifier.size(40.dp).background(app.color, CircleShape), Alignment.Center) {
    Text(app.name.take(1), Modifier.clearAndSetSemantics {}, Color.White, style = MaterialTheme.typography.titleMedium)
}

/** Ohne Browser und Play Store passiert nichts, statt abzustürzen. */
fun Context.openLink(url: String) = try {
    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
} catch (_: ActivityNotFoundException) {
}
