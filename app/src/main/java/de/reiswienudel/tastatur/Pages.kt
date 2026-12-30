// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.keyboard.KeyboardActionListener.SwipeAction
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsWithoutKey

/** Eine Einstellung und wann sie überhaupt etwas bewirkt. */
class Item(val key: String, val shown: (SharedPreferences) -> Boolean = { true })

/** Einstellungen unter einer Überschrift. */
class Part(@param:StringRes val title: Int?, vararg val items: Item)

/**
 * Welche Einstellung auf welcher Seite steht. Geordnet nach dem, was man tun will. [parts] ist gleich zu sehen, [more] erst nach einem Tipp auf „Selten gebraucht“.
 * Jede Einstellung steht genau einmal hier, das prüft ScreensTest.
 */
enum class Page(@param:StringRes val title: Int, @param:StringRes val sub: Int, val parts: List<Part>, val more: List<Part> = emptyList()) {
    TYPING(
        R.string.page_typing, R.string.page_typing_sub,
        listOf(
            Part(
                R.string.settings_category_correction,
                Item(Settings.PREF_AUTO_CORRECTION),
                Item(CorrectionStrength.ON) { corrects(it) && learns(it) },
                Item(Settings.PREF_AUTO_CORRECT_CONFIDENCE) { corrects(it) && !(learns(it) && it.on(CorrectionStrength.ON, CorrectionStrength.ON_BY_DEFAULT)) },
                Item(TouchSpots.ON, ::learns),
                Item(Settings.PREF_BACKSPACE_REVERTS_AUTOCORRECT, ::corrects),
                Item(Settings.PREF_AUTO_CAP),
                Item(Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD),
            ),
            Part(
                R.string.settings_category_suggestions,
                Item(Settings.PREF_SHOW_SUGGESTIONS, ::hasStrip),
                Item(Settings.PREF_BIGRAM_PREDICTIONS),
                Item(TwoWords.ON) { it.on(Settings.PREF_BIGRAM_PREDICTIONS, Defaults.PREF_BIGRAM_PREDICTIONS) },
                Item(Settings.PREF_SUGGEST_EMOJIS) { suggests(it) || corrects(it) },
                Item(Settings.PREF_USE_CONTACTS),
                Item(Settings.PREF_USE_APPS),
            ),
            Part(
                R.string.part_glide,
                Item(Settings.PREF_GESTURE_INPUT),
                Item(Settings.PREF_GESTURE_PREVIEW_TRAIL, ::glides),
                Item(Settings.PREF_GESTURE_FLOATING_PREVIEW_TEXT, ::glides),
            ),
            Part(
                R.string.part_words,
                Item(Settings.PREF_KEY_USE_PERSONALIZED_DICTS),
                Item(SettingsWithoutKey.LEARNED_WORDS),
                Item(SettingsWithoutKey.TYPOS),
                Item(SettingsWithoutKey.EDIT_PERSONAL_DICTIONARY),
                Item(Settings.PREF_ALWAYS_INCOGNITO_MODE),
            ),
        ),
        listOf(
            Part(
                R.string.settings_category_correction,
                Item(Settings.PREF_MORE_AUTO_CORRECTION, ::corrects),
                Item(Settings.PREF_AUTOCORRECT_SHORTCUTS, ::corrects),
                Item(Settings.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION, ::corrects),
                Item(Settings.PREF_BLOCK_POTENTIALLY_OFFENSIVE),
                Item(Settings.PREF_URL_DETECTION),
            ),
            Part(
                R.string.part_spaces,
                Item(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION),
                Item(Settings.PREF_AUTOSPACE_AFTER_SUGGESTION),
                Item(Settings.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING, ::glides),
                Item(Settings.PREF_AUTOSPACE_AFTER_GESTURE_TYPING, ::glides),
                Item(Settings.PREF_SHIFT_REMOVES_AUTOSPACE),
            ),
            Part(
                R.string.settings_category_suggestions,
                Item(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS, ::suggests),
                Item(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT) { suggests(it) && it.on(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS) },
                Item(Settings.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER, ::suggests),
                Item(Settings.PREF_SUGGEST_PUNCTUATION),
                Item(Settings.PREF_PUNCTUATION_SUGGESTIONS) { it.on(Settings.PREF_SUGGEST_PUNCTUATION, Defaults.PREF_SUGGEST_PUNCTUATION) },
                Item(Settings.PREF_ADD_TO_PERSONAL_DICTIONARY) { it.on(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS) },
                Item(Settings.PREF_SPELLCHECK_SUGGEST) { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S },
            ),
        ),
    ),
    CLIPBOARD(
        R.string.page_clipboard, R.string.page_clipboard_sub,
        listOf(
            Part(
                null,
                Item(Settings.PREF_ENABLE_CLIPBOARD_HISTORY),
                Item(Settings.PREF_CLIPBOARD_HISTORY_RETENTION_TIME, ::remembersClips),
                Item(Settings.PREF_SUGGEST_CLIPBOARD_CONTENT),
                Item(Settings.PREF_CLIPBOARD_HISTORY_PINNED_FIRST, ::remembersClips),
                Item(Settings.PREF_CLIPBOARD_USE_FILES, ::remembersClips),
                Item(Settings.PREF_CLIPBOARD_FILES_SIZE_LIMIT) { remembersClips(it) && it.on(Settings.PREF_CLIPBOARD_USE_FILES, Defaults.PREF_CLIPBOARD_USE_FILES) },
            ),
        ),
    ),
    COLORS(
        R.string.page_colors, R.string.page_colors_sub,
        listOf(
            Part(
                null,
                Item(Settings.PREF_THEME_COLORS),
                Item(Settings.PREF_THEME_DAY_NIGHT),
                Item(Settings.PREF_THEME_COLORS_NIGHT) { it.on(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT) },
                Item(Settings.PREF_THEME_KEY_BORDERS),
                Item(Settings.PREF_EMOJI_SKIN_TONE) { it.getInt(Settings.PREF_EMOJI_MAX_SDK, 0) >= 24 },
            ),
        ),
        listOf(
            Part(
                null,
                Item(Settings.PREF_THEME_STYLE),
                Item(Settings.PREF_ICON_STYLE),
                Item(Settings.PREF_CUSTOM_ICON_NAMES),
                Item(Settings.PREF_ACCENT_SHIFTED_ICON),
                Item(Settings.PREF_NAVBAR_COLOR),
                Item(Settings.PREF_SPACE_BAR_TEXT),
                Item(SettingsWithoutKey.BACKGROUND_IMAGE),
                Item(SettingsWithoutKey.BACKGROUND_IMAGE_LANDSCAPE),
                Item(SettingsWithoutKey.CUSTOM_FONT),
                Item(SettingsWithoutKey.CUSTOM_EMOJI_FONT),
                Item(Settings.PREF_EMOJI_MAX_SDK),
            ),
        ),
    ),
    SIZE(
        R.string.page_size, R.string.page_size_sub,
        listOf(
            Part(
                null,
                Item(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX),
                Item(Settings.PREF_FONT_SCALE),
                Item(Settings.PREF_ENABLE_SPLIT_KEYBOARD),
                Item(Settings.PREF_SPLIT_SPACER_SCALE_PREFIX, ::splits),
            ),
        ),
        listOf(
            Part(
                null,
                Item(Settings.PREF_KEY_GAP_SCALE_PREFIX) { it.on(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS) },
                Item(Settings.PREF_BOTTOM_ROW_SCALE_PREFIX),
                Item(Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX),
                Item(Settings.PREF_SIDE_PADDING_SCALE_PREFIX),
                Item(Settings.PREF_HINT_FONT_SCALE, ::hints),
                Item(Settings.PREF_EMOJI_FONT_SCALE),
                Item(Settings.PREF_EMOJI_KEY_FIT) { it.getFloat(Settings.PREF_EMOJI_FONT_SCALE, Defaults.PREF_EMOJI_FONT_SCALE) != 1f },
            ),
        ),
    ),
    KEYS(
        R.string.page_keys, R.string.page_keys_sub,
        listOf(
            Part(
                R.string.settings_category_additional_keys,
                Item(Settings.PREF_SHOW_NUMBER_ROW),
                Item(Settings.PREF_SHOW_EMOJI_KEY),
                Item(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY),
                Item(Settings.PREF_LANGUAGE_SWITCH_KEY) { it.on(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, Defaults.PREF_SHOW_LANGUAGE_SWITCH_KEY) },
            ),
            Part(
                R.string.part_hold,
                Item(Settings.PREF_SHOW_HINTS),
                Item(Settings.PREF_KEY_LONGPRESS_TIMEOUT),
                Item(Settings.PREF_SPACE_TO_CHANGE_LANG),
            ),
            Part(
                R.string.part_swipe,
                Item(Settings.PREF_SPACE_HORIZONTAL_SWIPE),
                Item(Settings.PREF_SPACE_VERTICAL_SWIPE),
                Item(Settings.PREF_DELETE_SWIPE),
            ),
        ),
        listOf(
            Part(
                R.string.settings_category_additional_keys,
                Item(Settings.PREF_SHOW_NUMBER_ROW_HINTS) { hints(it) && it.on(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW) },
                Item(Settings.PREF_SHOW_NUMBER_ROW_IN_SYMBOLS) { !it.on(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW) },
                Item(Settings.PREF_LOCALIZED_NUMBER_ROW) { SubtypeSettings.getEnabledSubtypes(true).any { type -> type.locale().language in localesWithLocalizedNumberRow } },
                Item(Settings.PREF_SHOW_DPAD_KEY),
                Item(Settings.PREF_CUSTOM_CURRENCY_KEY),
                Item(Settings.PREF_TIMESTAMP_FORMAT),
            ),
            Part(
                R.string.part_hold,
                Item(Settings.PREF_POPUP_KEYS_ORDER),
                Item(Settings.PREF_POPUP_KEYS_HINT_ORDER, ::hints),
                Item(Settings.PREF_MORE_POPUP_KEYS),
                Item(Settings.PREF_REMOVE_REDUNDANT_POPUPS),
                Item(Settings.PREF_SHOW_POPUP_HINTS),
                Item(Settings.PREF_SHOW_TLD_POPUP_KEYS),
                Item(Settings.PREFS_LONG_PRESS_SYMBOLS_FOR_NUMPAD),
                Item(Settings.PREF_SHOW_EMOJI_DESCRIPTIONS),
            ),
            Part(
                R.string.part_swipe,
                Item(Settings.PREF_LANGUAGE_SWIPE_DISTANCE) { Settings.readHorizontalSpaceSwipe(it) == SwipeAction.SWITCH_LANGUAGE || Settings.readVerticalSpaceSwipe(it) == SwipeAction.SWITCH_LANGUAGE },
                Item(Settings.PREF_TOUCHPAD_SENSITIVITY, ::hasTouchpad),
                Item(Settings.PREF_TOUCHPAD_EDGE_SCROLL, ::hasTouchpad),
            ),
            Part(
                R.string.switch_keyboard_after,
                Item(Settings.PREF_ABC_AFTER_SYMBOL_SPACE),
                Item(Settings.PREF_ABC_AFTER_NUMPAD_SPACE),
                Item(Settings.PREF_ABC_AFTER_EMOJI),
                Item(Settings.PREF_ABC_AFTER_CLIP),
            ),
            Part(
                R.string.part_hardware,
                Item(Settings.PREF_ENABLE_HARDWARE_KEYBOARD),
                Item(Settings.PREF_ENABLE_EMOJI_ALT_PHYSICAL_KEY),
            ),
        ),
    ),
    FEEDBACK(
        R.string.page_feedback, R.string.page_feedback_sub,
        listOf(
            Part(
                null,
                Item(Settings.PREF_VIBRATE_ON) { AudioAndHapticFeedbackManager.getInstance().hasVibrator() },
                Item(Settings.PREF_VIBRATION_DURATION_SETTINGS, ::vibrates),
                Item(Settings.PREF_VIBRATE_IN_DND_MODE, ::vibrates),
                Item(Settings.PREF_SOUND_ON),
                Item(Settings.PREF_KEYPRESS_SOUND_VOLUME) { it.on(Settings.PREF_SOUND_ON, Defaults.PREF_SOUND_ON) },
                Item(Settings.PREF_POPUP_ON),
            ),
        ),
    ),
    BAR(
        R.string.page_bar, R.string.page_bar_sub,
        listOf(
            Part(
                null,
                Item(Settings.PREF_TOOLBAR_MODE),
                Item(Settings.PREF_TOOLBAR_KEYS) { mode(it) == ToolbarMode.EXPANDABLE || mode(it) == ToolbarMode.TOOLBAR_KEYS },
                Item(Settings.PREF_PINNED_TOOLBAR_KEYS, ::hasStrip),
                Item(Settings.PREF_TOOLBAR_SWIPE_DOWN_TO_HIDE) { mode(it) != ToolbarMode.HIDDEN },
                Item(Settings.PREF_TOOLBAR_HIDING_GLOBAL) { mode(it) == ToolbarMode.HIDDEN },
            ),
        ),
        listOf(
            Part(
                null,
                Item(Settings.PREF_CLIPBOARD_TOOLBAR_KEYS, ::hasClipboardBar),
                Item(Settings.PREF_QUICK_PIN_TOOLBAR_KEYS) { mode(it) == ToolbarMode.EXPANDABLE },
                Item(Settings.PREF_AUTO_SHOW_TOOLBAR) { mode(it) == ToolbarMode.EXPANDABLE },
                Item(Settings.PREF_AUTO_HIDE_TOOLBAR) { mode(it) == ToolbarMode.EXPANDABLE },
                Item(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD) { mode(it) != ToolbarMode.HIDDEN },
                Item(Settings.PREF_VARIABLE_TOOLBAR_DIRECTION) { mode(it) != ToolbarMode.HIDDEN },
                Item(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, ::hasClipboardBar),
            ),
        ),
    ),
    EXPERTS(
        R.string.page_experts, R.string.page_experts_sub,
        listOf(
            Part(
                null,
                Item(SettingsWithoutKey.DICTIONARIES),
                Item(SettingsWithoutKey.LAYOUTS),
                Item(Settings.PREF_SAVE_SUBTYPE_PER_APP),
                Item(Settings.PREF_SHOW_SETUP_WIZARD_ICON) { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q },
                Item(SettingsWithoutKey.DEBUG_SETTINGS) { BuildConfig.DEBUG || it.on(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, Defaults.PREF_SHOW_DEBUG_SETTINGS) },
            ),
        ),
    ),
}

private val localesWithLocalizedNumberRow = listOf("ar", "bn", "ckb", "fa", "gu", "hi", "kn", "mr", "ne", "th", "ur")

private fun SharedPreferences.on(key: String, default: Boolean) = getBoolean(key, default)
private fun corrects(prefs: SharedPreferences) = prefs.on(Settings.PREF_AUTO_CORRECTION, Defaults.PREF_AUTO_CORRECTION)
private fun learns(prefs: SharedPreferences) = prefs.on(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS)
private fun mode(prefs: SharedPreferences) = Settings.readToolbarMode(prefs)
private fun hasStrip(prefs: SharedPreferences) = mode(prefs) == ToolbarMode.SUGGESTION_STRIP || mode(prefs) == ToolbarMode.EXPANDABLE
private fun hasClipboardBar(prefs: SharedPreferences) = mode(prefs) != ToolbarMode.HIDDEN || !prefs.on(Settings.PREF_TOOLBAR_HIDING_GLOBAL, Defaults.PREF_TOOLBAR_HIDING_GLOBAL)
private fun suggests(prefs: SharedPreferences) = hasStrip(prefs) && prefs.on(Settings.PREF_SHOW_SUGGESTIONS, Defaults.PREF_SHOW_SUGGESTIONS)
private fun glides(prefs: SharedPreferences) = JniUtils.sHaveGestureLib && prefs.on(Settings.PREF_GESTURE_INPUT, Defaults.PREF_GESTURE_INPUT)
private fun remembersClips(prefs: SharedPreferences) = prefs.on(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY)
private fun hints(prefs: SharedPreferences) = prefs.on(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS)
private fun vibrates(prefs: SharedPreferences) = prefs.on(Settings.PREF_VIBRATE_ON, Defaults.PREF_VIBRATE_ON)
private fun hasTouchpad(prefs: SharedPreferences) = !prefs.on(Settings.PREF_SPACE_TO_CHANGE_LANG, Defaults.PREF_SPACE_TO_CHANGE_LANG) || Settings.readVerticalSpaceSwipe(prefs) == SwipeAction.TOUCHPAD_MODE
private fun splits(prefs: SharedPreferences) =
    prefs.on(Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE, Settings.isSplitByDefault(false))
        || prefs.on(Settings.PREF_ENABLE_SPLIT_KEYBOARD, Settings.isSplitByDefault(false))
        || prefs.on(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, Settings.isSplitByDefault(true))
        || prefs.on(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE, Settings.isSplitByDefault(true))

@Composable
fun PageScreen(page: Page, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.prefs()
    // neu lesen, sobald sich eine Einstellung ändert: Manche Zeile gibt es nur, wenn eine andere an ist
    val changes = (context.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()?.value ?: 0
    fun List<Part>.rows(): List<Any?> = flatMap { part -> listOfNotNull(part.title) + part.items.map { item -> item.key.takeIf { item.shown(prefs) } } }
    val parts = remember(page, changes) { page.parts.rows() }
    val more = remember(page, changes) { page.more.rows() }
    SearchSettingsScreen(onClickBack = onBack, title = stringResource(page.title), settings = parts, more = more,
        top = { if (page == Page.COLORS || page == Page.SIZE) KeyboardPreview(changes) })
}
