// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import org.junit.Test
import java.util.Locale
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ColloquialTest {
    @Test fun nur_deutsche_Alltagswoerter_in_jeder_Schreibweise() {
        listOf("gehts", "Gehts", "HMM", "Nö", "digga", "usw", "evtl").forEach { assertTrue(Colloquial.contains(it, Locale.GERMANY), it) }
        listOf("", "bsit", "gross", "nihct").forEach { assertFalse(Colloquial.contains(it, Locale.GERMANY), it) }
        assertFalse(Colloquial.contains("gehts", Locale.US))
    }
}
