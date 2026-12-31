// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-29 for this app, see NOTICE.md.
package helium314.keyboard.settings.screens

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.reiswienudel.tastatur.CorrectionStrength
import de.reiswienudel.tastatur.MixUps
import de.reiswienudel.tastatur.TouchSpots
import de.reiswienudel.tastatur.TwoWords
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.dictionary.AppsBinaryDictionary
import helium314.keyboard.latin.dictionary.ContactsBinaryDictionary
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.dialogs.InfoDialog
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.settings.preferences.SwitchPreferenceWithEmojiDictWarning
import helium314.keyboard.settings.preferences.getPrefOfType
import androidx.core.content.edit
import helium314.keyboard.keyboard.internal.PopupKeySpec
import helium314.keyboard.settings.preferences.SliderPreference
import helium314.keyboard.settings.preferences.TextInputPreference

fun createCorrectionSettings(context: Context) = listOf(
    Setting(context, SettingsWithoutKey.EDIT_PERSONAL_DICTIONARY, R.string.edit_personal_dictionary) {
        Preference(
            name = stringResource(R.string.edit_personal_dictionary),
            onClick = { SettingsDestination.navigateTo(SettingsDestination.PersonalDictionaries) },
        )
    },
    Setting(context, Settings.PREF_GESTURE_INPUT, R.string.gesture_input, R.string.gesture_input_summary) {
        SwitchPreference(it, Defaults.PREF_GESTURE_INPUT)
    },
    Setting(context, Settings.PREF_GESTURE_PREVIEW_TRAIL, R.string.gesture_preview_trail) {
        SwitchPreference(it, Defaults.PREF_GESTURE_PREVIEW_TRAIL)
    },
    Setting(context, Settings.PREF_GESTURE_FLOATING_PREVIEW_TEXT, R.string.gesture_floating_preview_static, R.string.gesture_floating_preview_static_summary) {
        SwitchPreference(it, Defaults.PREF_GESTURE_FLOATING_PREVIEW_TEXT)
    },
    Setting(context, SettingsWithoutKey.TYPOS, R.string.typos_title, R.string.typos_sub) {
        Preference(it.title, { SettingsDestination.navigateTo(SettingsDestination.Typos) }, description = it.description)
    },
    Setting(context, SettingsWithoutKey.LEARNED_WORDS, R.string.learned_title) {
        Preference(
            name = stringResource(R.string.learned_title),
            onClick = { SettingsDestination.navigateTo(SettingsDestination.LearnedWords) },
        )
    },
    Setting(context, Settings.PREF_BLOCK_POTENTIALLY_OFFENSIVE,
        R.string.prefs_block_potentially_offensive_title, R.string.prefs_block_potentially_offensive_summary
    ) {
        SwitchPreference(it, Defaults.PREF_BLOCK_POTENTIALLY_OFFENSIVE)
    },
    Setting(context, Settings.PREF_AUTO_CORRECTION,
        R.string.autocorrect, R.string.auto_correction_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTO_CORRECTION)
    },
    Setting(context, Settings.PREF_MORE_AUTO_CORRECTION,
        R.string.more_autocorrect, R.string.more_autocorrect_summary
    ) {
        SwitchPreference(it, Defaults.PREF_MORE_AUTO_CORRECTION)
    },
    Setting(context, Settings.PREF_AUTOCORRECT_SHORTCUTS,
        R.string.auto_correct_shortcuts, R.string.auto_correct_shortcuts_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOCORRECT_SHORTCUTS)
    },
    Setting(context, Settings.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION,
        R.string.auto_correct_capitalized_suggestions, R.string.auto_correct_capitalized_suggestions_description
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION)
    },
    Setting(context, Settings.PREF_AUTO_CORRECT_CONFIDENCE, R.string.auto_correction_confidence) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_AUTO_CORRECT_CONFIDENCE,
            range = 0f..1f,
            description = {
                when (it) {
                    in 0f..0.40f -> stringResource(R.string.auto_correction_threshold_mode_modest)
                    in 0f..0.80f -> stringResource(R.string.auto_correction_threshold_mode_aggressive)
                    else -> stringResource(R.string.auto_correction_threshold_mode_very_aggressive)
                }
            },
            onConfirmed = { CorrectionStrength.reset(context) } // a new start from there
        )
    },
    Setting(context, CorrectionStrength.ON, R.string.adaptive_correction_title, R.string.adaptive_correction_sub) { setting ->
        val shift = CorrectionStrength.shift(LocalContext.current)
        val now = stringResource(when {
            shift < -0.05f -> R.string.adaptive_correction_careful
            shift > 0.05f -> R.string.adaptive_correction_bold
            else -> R.string.adaptive_correction_even
        })
        val on = getPrefOfType(LocalContext.current.prefs(), setting.key, CorrectionStrength.ON_BY_DEFAULT)
        SwitchPreference(
            name = setting.title, key = setting.key, default = CorrectionStrength.ON_BY_DEFAULT,
            description = if (on) "${setting.description} $now" else setting.description,
        ) { CorrectionStrength.reset(context) }
    },
    Setting(context, TouchSpots.ON, R.string.adaptive_touch_title, R.string.adaptive_touch_sub) {
        SwitchPreference(it, TouchSpots.ON_BY_DEFAULT) { TouchSpots.reset(context); MixUps.reset(context) }
    },
    Setting(context, Settings.PREF_BACKSPACE_REVERTS_AUTOCORRECT, R.string.backspace_reverts_autocorrect) {
        SwitchPreference(it, Defaults.PREF_BACKSPACE_REVERTS_AUTOCORRECT)
    },
    Setting(context, Settings.PREF_AUTO_CAP,
        R.string.auto_cap, R.string.auto_cap_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTO_CAP)
    },
    Setting(context, Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD,
        R.string.use_double_space_period, R.string.use_double_space_period_summary
    ) {
        SwitchPreference(it, Defaults.PREF_KEY_USE_DOUBLE_SPACE_PERIOD)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION,
        R.string.autospace_after_punctuation, R.string.autospace_after_punctuation_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_PUNCTUATION)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_SUGGESTION, R.string.autospace_after_suggestion) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_SUGGESTION)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_GESTURE_TYPING, R.string.autospace_after_gesture_typing) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_GESTURE_TYPING)
    },
    Setting(context, Settings.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING, R.string.autospace_before_gesture_typing) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING)
    },
    Setting(context, Settings.PREF_SHIFT_REMOVES_AUTOSPACE, R.string.shift_removes_autospace, R.string.shift_removes_autospace_summary) {
        SwitchPreference(it, Defaults.PREF_SHIFT_REMOVES_AUTOSPACE)
    },
    Setting(context, Settings.PREF_SHOW_SUGGESTIONS,
        R.string.prefs_show_suggestions, R.string.prefs_show_suggestions_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SHOW_SUGGESTIONS)
    },
    Setting(context, Settings.PREF_ALWAYS_SHOW_SUGGESTIONS,
        R.string.prefs_always_show_suggestions, R.string.prefs_always_show_suggestions_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS)
    },
    Setting(context, Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT,
        R.string.prefs_always_show_suggestions_except_web_text, R.string.prefs_always_show_suggestions_except_web_text_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT)
    },
    Setting(context, Settings.PREF_KEY_USE_PERSONALIZED_DICTS,
        R.string.use_personalized_dicts, R.string.use_personalized_dicts_summary
    ) {
        SwitchPreference(it, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS)
    },
    Setting(context, TwoWords.ON, R.string.two_words_title, R.string.two_words_sub) {
        SwitchPreference(it, TwoWords.ON_BY_DEFAULT)
    },
    Setting(context, Settings.PREF_USE_CONTACTS, R.string.contacts_title, R.string.contacts_text) { setting ->
        val prefs = LocalContext.current.prefs()
        var denied by rememberSaveable { mutableStateOf(false) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) prefs.edit { putBoolean(setting.key, true) } else denied = true
        }
        val context = LocalContext.current
        SwitchPreference(setting, Defaults.PREF_USE_CONTACTS, allowCheckedChange = { on ->
            val allowed = !on || ContactsBinaryDictionary.isAllowed(context)
            if (!allowed) launcher.launch(Manifest.permission.READ_CONTACTS)
            allowed
        }) { on -> if (!on) ContactsBinaryDictionary.deleteFiles(context) }
        if (denied) InfoDialog(stringResource(R.string.contacts_denied)) { denied = false }
    },
    Setting(context, Settings.PREF_USE_APPS, R.string.apps_title, R.string.apps_text) { setting ->
        val context = LocalContext.current
        SwitchPreference(setting, Defaults.PREF_USE_APPS) { on -> if (!on) AppsBinaryDictionary.deleteFiles(context) }
    },
    Setting(context, Settings.PREF_BIGRAM_PREDICTIONS,
        R.string.bigram_prediction, R.string.bigram_prediction_summary
    ) {
        SwitchPreference(it, Defaults.PREF_BIGRAM_PREDICTIONS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SUGGEST_PUNCTUATION, R.string.suggest_punctuation, R.string.suggest_punctuation_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SUGGEST_PUNCTUATION) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_PUNCTUATION_SUGGESTIONS, R.string.custom_punctuation_suggestions) { setting ->
        val defaultSpecs = PopupKeySpec.splitKeySpecs(stringResource(R.string.suggested_punctuations))
            ?.joinToString(" ") { if (it.length > 1 && it.startsWith('\\')) it.substring(1) else it }
        TextInputPreference(setting, defaultSpecs ?: "")
    },
    Setting(context, Settings.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER,
        R.string.center_suggestion_text_to_enter, R.string.center_suggestion_text_to_enter_summary
    ) {
        SwitchPreference(it, Defaults.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER)
    },
    Setting(context, Settings.PREF_SUGGEST_CLIPBOARD_CONTENT,
        R.string.suggest_clipboard_content, R.string.suggest_clipboard_content_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SUGGEST_CLIPBOARD_CONTENT)
    },
    Setting(
        context, Settings.PREF_SUGGEST_EMOJIS, R.string.suggest_emojis, R.string.suggest_emojis_summary
    ) {
        SwitchPreferenceWithEmojiDictWarning(it, Defaults.PREF_SUGGEST_EMOJIS)
    },
    Setting(context, Settings.PREF_ADD_TO_PERSONAL_DICTIONARY,
        R.string.add_to_personal_dictionary, R.string.add_to_personal_dictionary_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ADD_TO_PERSONAL_DICTIONARY)
    },
    Setting(context, Settings.PREF_SPELLCHECK_SUGGEST,
        R.string.spell_check_suggestions, R.string.spell_check_suggestions_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SPELLCHECK_SUGGEST)
    },
)
