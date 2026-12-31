// SPDX-License-Identifier: GPL-3.0-only
// Am 29., 30. und 31.12.2026 geändert: Gruppen aus Parts.kt, Aufteilung aus Pages.kt, Symbole von Lucide, Feld zum Ausprobieren, Hinweis auf die Einrichtung, Bewerten und Problem melden.
package helium314.keyboard.settings.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.reiswienudel.tastatur.AndroidBackup
import de.reiswienudel.tastatur.Headline
import de.reiswienudel.tastatur.KeyboardStatus
import de.reiswienudel.tastatur.Line
import de.reiswienudel.tastatur.Look
import de.reiswienudel.tastatur.OurApps
import de.reiswienudel.tastatur.Page
import de.reiswienudel.tastatur.ProblemReportDialog
import de.reiswienudel.tastatur.Segments
import de.reiswienudel.tastatur.Symbol
import de.reiswienudel.tastatur.TryField
import de.reiswienudel.tastatur.TypingLogEntry
import de.reiswienudel.tastatur.openLink
import de.reiswienudel.tastatur.rememberKeyboardStatus
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.initPreview

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainSettingsScreen(
    open: (String) -> Unit,
    onClickBack: () -> Unit,
    status: KeyboardStatus = rememberKeyboardStatus(),
) {
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.english_ime_name),
        settings = emptyList(),
    ) {
        val context = LocalContext.current
        var reporting by rememberSaveable { mutableStateOf(false) }
        if (reporting) ProblemReportDialog { reporting = false }
        val enabledSubtypes = SubtypeSettings.getEnabledSubtypes(true)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            AnimatedVisibility(
                status != KeyboardStatus.READY,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                Box(Modifier.padding(bottom = 12.dp)) {
                    Segments({
                        Line(
                            stringResource(if (status == KeyboardStatus.OFF) R.string.setup_missing_enable else R.string.setup_missing_choose),
                            text = stringResource(R.string.setup_missing_text),
                            start = { Symbol(R.drawable.lucide_triangle_exclamation_point, Look.warning(isSystemInDarkTheme())) }, onClick = { open(SettingsDestination.Setup) },
                        )
                    })
                }
            }
            TryField(Modifier.padding(horizontal = 16.dp))
            TypingLogEntry { open(SettingsDestination.TypingLog) } // nothing outside of test versions
            Headline(stringResource(R.string.settings_typing))
            Segments(
                { Entry(Page.TYPING, R.drawable.lucide_text_align_start, open) },
                { Entry(R.string.replacements_title, R.drawable.lucide_face_slightly_smiling, stringResource(R.string.replacements_sub)) { open(SettingsDestination.Replacements) } },
                { Entry(Page.CLIPBOARD, R.drawable.page_clipboard, open) },
                { Entry(R.string.language_and_layouts_title, R.drawable.lucide_globe, enabledSubtypes.joinToString(", ") { it.displayName() }) { open(SettingsDestination.Languages) } },
            )
            Headline(stringResource(R.string.settings_look))
            Segments(
                { Entry(Page.COLORS, R.drawable.lucide_palette, open) },
                { Entry(Page.SIZE, R.drawable.lucide_sliders_horizontal, open) },
                { Entry(Page.KEYS, R.drawable.lucide_keyboard, open) },
                { Entry(Page.FEEDBACK, R.drawable.page_feedback, open) },
                { Entry(Page.BAR, R.drawable.lucide_wrench, open) },
            )
            Headline(stringResource(R.string.settings_more))
            Segments(
                { SettingsActivity.settingsContainer[SettingsWithoutKey.BACKUP_RESTORE]?.Preference() },
                { SettingsActivity.settingsContainer[AndroidBackup.ON]?.Preference() },
                { Entry(Page.EXPERTS, R.drawable.lucide_settings, open) },
                { Entry(R.string.our_apps_title, R.drawable.lucide_external_link, stringResource(R.string.our_apps_sub)) { open(SettingsDestination.OurApps) } },
                { Entry(R.string.rate_title, R.drawable.page_rate, stringResource(R.string.rate_sub)) { context.openLink(OurApps.RATE) } },
                { Entry(R.string.report_title, R.drawable.page_report, stringResource(R.string.report_sub)) { reporting = true } },
                { Entry(R.string.about_title, R.drawable.lucide_info) { open(SettingsDestination.About) } },
            )
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

@Composable
private fun Entry(title: Int, @DrawableRes icon: Int, sub: String? = null, onClick: () -> Unit) = Line(stringResource(title), text = sub, start = { Symbol(icon) }, onClick = onClick)

@Composable
private fun Entry(page: Page, @DrawableRes icon: Int, open: (String) -> Unit) = Entry(page.title, icon, stringResource(page.sub)) { open(SettingsDestination.Page + page.name) }

@Preview
@Composable
private fun PreviewScreen() {
    initPreview(LocalContext.current)
    Theme(previewDark) { MainSettingsScreen({}, {}, KeyboardStatus.NOT_CHOSEN) }
}
