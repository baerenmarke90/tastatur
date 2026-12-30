// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R

/** Die zwei Schritte von Android und ein Feld zum Ausprobieren. Welcher Schritt dran ist, sagt [status]. */
@Composable
fun SetupScreen(status: KeyboardStatus, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            status, label = "Schritt",
            transitionSpec = {
                if (targetState > initialState) PageMotion.open togetherWith PageMotion.leave else PageMotion.comeBack togetherWith PageMotion.close
            },
        ) { now ->
            when (now) {
                KeyboardStatus.OFF -> Step(
                    1, R.drawable.lucide_keyboard, stringResource(R.string.setup_enable_title), stringResource(R.string.setup_enable_text), onBack,
                    stringResource(R.string.setup_enable_button), context::openKeyboardList, onSkip = onDone,
                )
                KeyboardStatus.NOT_CHOSEN -> Step(
                    2, R.drawable.lucide_list_checks, stringResource(R.string.setup_choose_title),
                    stringResource(R.string.setup_choose_text, stringResource(R.string.english_ime_name)), onBack,
                    stringResource(R.string.setup_choose_button), context::pickKeyboard, onSkip = onDone,
                )
                KeyboardStatus.READY -> Step(
                    3, R.drawable.lucide_check, stringResource(R.string.setup_try_title), stringResource(R.string.setup_try_text), onBack,
                    stringResource(R.string.setup_finish_button), onDone, onSkip = null,
                ) { TryField() }
            }
        }
    }
}

private const val STEPS = 3

/** Oben der Fortschritt, in der Mitte der Inhalt zum Scrollen, unten fest die Knöpfe. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Step(
    number: Int,
    @DrawableRes icon: Int,
    title: String,
    text: String,
    onBack: (() -> Unit)?,
    action: String,
    onAction: () -> Unit,
    onSkip: (() -> Unit)?,
    content: @Composable () -> Unit = {},
) = Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().heightIn(min = Look.touch)) {
        if (onBack != null) Back(onBack)
    }
    val progress = stringResource(R.string.setup_progress, number, STEPS)
    LinearWavyProgressIndicator(
        progress = { number / STEPS.toFloat() },
        Modifier.widthIn(max = Look.pageWidth).fillMaxWidth().padding(horizontal = 24.dp).clearAndSetSemantics { contentDescription = progress },
    )
    Column(
        Modifier.weight(1f).widthIn(max = Look.pageWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Sunny.toShape()), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(40.dp), MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(title, Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        content()
    }
    // Bei großer Schrift rutscht der zweite Knopf in die nächste Zeile, statt abgeschnitten zu werden.
    FlowRow(
        Modifier.widthIn(max = Look.pageWidth).fillMaxWidth().padding(Look.edge),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onSkip != null) TextButton(onSkip, ButtonDefaults.shapes(), Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)) { Text(stringResource(R.string.setup_skip_button)) }
        Button(onAction, ButtonDefaults.shapes(), Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)) { Text(action) }
    }
}

/** Ein gewöhnliches Textfeld. Was darin steht, bleibt beim Drehen da und ist danach weg. */
@Composable
fun TryField(modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        text, { text = it }, modifier.fillMaxWidth().testTag("try"), label = { Text(stringResource(R.string.try_field)) },
        shape = RoundedCornerShape(Look.fieldCorner), maxLines = 4, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}
