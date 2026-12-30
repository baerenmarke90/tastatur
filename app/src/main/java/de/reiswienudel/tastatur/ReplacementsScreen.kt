// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog

/** Die Seite „Textersetzung“: an und aus, ausprobieren, eigene Kürzel. */
@Composable
fun ReplacementsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Replacements.isOn(context)) }
    var all by remember { mutableStateOf(Replacements.all(context)) }
    var edited: String? by rememberSaveable { mutableStateOf(null) } // das Kürzel, leer für ein neues
    var askReset by rememberSaveable { mutableStateOf(false) }

    fun save(new: List<Replacement>) {
        Replacements.save(context, new)
        all = new
    }

    SubPage(stringResource(R.string.replacements_title), onBack) {
        Segments({
            ToggleLine(stringResource(R.string.replacements_on), on, {
                Replacements.setOn(context, it)
                on = it
            }, text = stringResource(R.string.replacements_on_text))
        })
        TryField(Modifier.padding(horizontal = Look.edge).padding(top = 12.dp))
        Headline(stringResource(R.string.replacements_list))
        val rows = all.map<Replacement, @Composable () -> Unit> { { Line(it.from, text = it.to, onClick = { edited = it.from }) } }
        Segments(
            { Line(stringResource(R.string.replacements_new), start = { Symbol(R.drawable.lucide_plus) }, onClick = { edited = "" }) },
            *rows.toTypedArray(),
        )
        TextButton({ askReset = true }, Modifier.padding(horizontal = Look.edge, vertical = 8.dp)) { Text(stringResource(R.string.replacements_reset)) }
    }

    edited?.let { from ->
        val old = all.find { it.from == from }
        EditDialog(
            old, all - setOfNotNull(old),
            onSave = { new -> save(if (old == null) listOf(new) + all else all.map { if (it == old) new else it }) },
            onDelete = { save(all - setOfNotNull(old)) },
            onClose = { edited = null },
        )
    }
    if (askReset) ConfirmationDialog(
        onDismissRequest = { askReset = false },
        onConfirmed = {
            Replacements.reset(context)
            all = Replacements.standard
        },
        content = { Text(stringResource(R.string.replacements_reset_text)) },
        confirmButtonText = stringResource(R.string.replacements_reset),
    )
}

@Composable
private fun EditDialog(old: Replacement?, others: List<Replacement>, onSave: (Replacement) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var from by rememberSaveable { mutableStateOf(old?.from.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(old?.to.orEmpty()) }
    ThreeButtonAlertDialog(
        onDismissRequest = onClose,
        onConfirmed = { onSave(Replacement(from, to)) },
        checkOk = { Replacements.mayAdd(from, to, others) },
        confirmButtonText = stringResource(R.string.save),
        neutralButtonText = if (old == null) null else stringResource(R.string.delete),
        onNeutral = {
            onDelete()
            onClose()
        },
        scrollContent = true,
        title = { Text(stringResource(if (old == null) R.string.replacements_new else R.string.replacements_edit)) },
        content = { EditFields(from, { from = it }, to, { to = it }, others) },
    )
}

/** Die beiden Felder, mit einem Hinweis, wenn ein Kürzel so nicht geht. */
@Composable
internal fun EditFields(from: String, onFrom: (String) -> Unit, to: String, onTo: (String) -> Unit, others: List<Replacement>) {
    val known = others.any { it.from == from }
    val inTheWay = Replacements.inTheWayOf(from, others)
    val hint = when {
        known -> stringResource(R.string.replacements_known)
        inTheWay != null -> stringResource(R.string.replacements_in_the_way, inTheWay.from)
        else -> stringResource(R.string.replacements_from_hint)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hier darf die Tastatur nicht selbst ersetzen, sonst ließe sich „:)“ nicht eintragen.
        val plain = PlatformImeOptions("${LocalContext.current.packageName}.${Replacements.OFF_IN_FIELD}")
        OutlinedTextField(
            from, { new -> onFrom(new.filterNot { it.isWhitespace() }.take(Replacements.MAX_LENGTH)) }, Modifier.fillMaxWidth().testTag("from"),
            label = { Text(stringResource(R.string.replacements_from)) }, supportingText = { Text(hint) }, isError = known || inTheWay != null,
            textStyle = MaterialTheme.typography.bodyLarge, singleLine = true, shape = RoundedCornerShape(Look.fieldCorner),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, platformImeOptions = plain),
        )
        OutlinedTextField(
            to, onTo, Modifier.fillMaxWidth().testTag("to"), label = { Text(stringResource(R.string.replacements_to)) },
            textStyle = MaterialTheme.typography.bodyLarge, maxLines = 4, shape = RoundedCornerShape(Look.fieldCorner),
        )
    }
}
