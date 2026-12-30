// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.settings.dialogs.ConfirmationDialog

/** Welche Tippfehler die Tastatur sich gemerkt hat, zum Ansehen und Vergessen. */
@Composable
fun TyposScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var typos by remember { mutableStateOf(Typos.all(context).values.sortedByDescending { it.time }) }
    var ask by rememberSaveable { mutableStateOf(false) }
    fun read() { typos = Typos.all(context).values.sortedByDescending { it.time } }
    SubPage(stringResource(R.string.typos_title), onBack) {
        TextBlock(stringResource(R.string.typos_text))
        val (left, corrected) = typos.partition { it.to == null }
        TypoGroup(if (typos.isEmpty()) R.string.learned_none else R.string.typos_corrected, corrected) { Typos.forget(context, it); read() }
        if (left.isNotEmpty()) TypoGroup(R.string.typos_left, left) { Typos.forget(context, it); read() }
        if (typos.isNotEmpty()) TextButton({ ask = true }, Modifier.padding(horizontal = Look.edge, vertical = 8.dp)) { Text(stringResource(R.string.learned_forget_all)) }
    }
    if (ask) ConfirmationDialog(
        onDismissRequest = { ask = false }, onConfirmed = { Typos.forgetAll(context); read() },
        content = { Text(stringResource(R.string.typos_forget_all_text)) }, confirmButtonText = stringResource(R.string.learned_forget_all),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypoGroup(title: Int, typos: List<Typo>, onForget: (Typo) -> Unit) {
    if (typos.isEmpty() && title == R.string.typos_corrected) return
    Headline(stringResource(title))
    Segments(*typos.map<Typo, @Composable () -> Unit> { typo ->
        {
            Line(
                if (typo.to == null) typo.from else "${typo.from} → ${typo.to}",
                text = when {
                    !typo.isActive -> stringResource(R.string.typos_once)
                    typo.others.isNotEmpty() -> stringResource(R.string.typos_others, typo.others.joinToString(", ") { it.to.orEmpty() })
                    else -> null
                },
                end = {
                    IconButton({ onForget(typo) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.lucide_trash), stringResource(R.string.learned_forget, typo.from))
                    }
                },
            )
        }
    }.toTypedArray())
}
