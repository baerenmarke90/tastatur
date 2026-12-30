// SPDX-License-Identifier: GPL-3.0-only
// Eigener Test, nicht aus der Vorlage.
package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

/** In welchen Feldern die Autokorrektur von sich aus arbeitet. Viele Apps vergessen bei einzeiligen Feldern, sie zu verlangen. */
@RunWith(RobolectricTestRunner::class)
class AutoCorrectFieldsTest {
    private fun corrects(flags: Int, action: Int = 0) = InputAttributes(EditorInfo().apply {
        inputType = InputType.TYPE_CLASS_TEXT or flags
        imeOptions = action
    }, false, "").mInputTypeShouldAutoCorrect

    @Test fun wo_geschrieben_wird() = listOf(
        0 to 0, 0 to EditorInfo.IME_ACTION_SEND, 0 to EditorInfo.IME_ACTION_DONE, InputType.TYPE_TEXT_FLAG_MULTI_LINE to 0, InputType.TYPE_TEXT_FLAG_AUTO_CORRECT to EditorInfo.IME_ACTION_SEARCH,
        InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE to 0, InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT to EditorInfo.IME_ACTION_NEXT,
    ).forEach { (flags, action) -> assertEquals(true, corrects(flags, action), "$flags mit $action") }

    @Test fun wo_gesucht_wird_oder_es_um_Namen_Adressen_und_Passwoerter_geht() = listOf(
        0 to EditorInfo.IME_ACTION_SEARCH, 0 to EditorInfo.IME_ACTION_GO, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS to 0, InputType.TYPE_TEXT_VARIATION_FILTER to 0,
        InputType.TYPE_TEXT_VARIATION_PERSON_NAME to 0, InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS to 0, InputType.TYPE_TEXT_VARIATION_URI to 0,
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS to 0, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS to 0, InputType.TYPE_TEXT_VARIATION_PASSWORD to 0,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD to 0, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD to 0,
    ).forEach { (flags, action) -> assertEquals(false, corrects(flags, action), "$flags mit $action") }
}
