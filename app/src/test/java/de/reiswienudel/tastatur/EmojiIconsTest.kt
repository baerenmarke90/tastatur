// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Die Tastatur färbt die Symbole der Emoji-Gruppen durch Malnehmen ein. Ein schwarzes bliebe schwarz, auch auf dunklem Grund. */
class EmojiIconsTest {
    @Test fun die_Symbole_der_Emoji_Gruppen_sind_weiss() {
        listOf("lxx", "rounded").forEach { style ->
            val names = Regex("""iconEmoji\w+Tab">@drawable/(\w+)<""").findAll(File("src/main/res/values/themes-$style-base.xml").readText()).map { it.groupValues[1] }.toList()
            assertEquals(11, names.distinct().size, style)
            names.forEach { name ->
                val colors = Regex("""(?:stroke|fill)Color="([^"]+)"""").findAll(File("src/main/res/drawable/$name.xml").readText()).map { it.groupValues[1] }.toSet()
                assertEquals(setOf("#FFF"), colors, name)
            }
        }
    }
}
