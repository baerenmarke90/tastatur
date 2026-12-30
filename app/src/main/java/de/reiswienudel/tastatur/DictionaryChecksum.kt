// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import java.io.File
import java.util.zip.CRC32

/**
 * Prüfsumme neben einem Wörterbuch, das die Tastatur selbst schreibt. Die C++-Bibliothek der Vorlage glaubt jedem Byte: Ist nur eines falsch, stürzt
 * sie oft ab, und weil die Datei liegen bleibt, bei jedem Tippen wieder. Lieber fängt das Lernen von vorn an.
 */
object DictionaryChecksum {
    private const val NAME = "checksum"
    private val known = Regex("[0-9a-f]{8}")

    /** Nach jedem Schreiben. Die Bibliothek legt den Ordner jedes Mal neu an, eine alte Prüfsumme kann also nicht liegen bleiben. */
    @JvmStatic
    fun write(dictionary: File) {
        if (dictionary.isDirectory) runCatching { File(dictionary, NAME).writeText(of(dictionary)) }
    }

    /** Ohne lesbare Prüfsumme gilt das Wörterbuch, etwa nach dem Wiederherstellen einer Sicherung. */
    @JvmStatic
    fun matches(dictionary: File): Boolean = runCatching {
        val expected = File(dictionary, NAME).readText()
        !known.matches(expected) || expected == of(dictionary)
    }.getOrDefault(true)

    private fun of(dictionary: File): String {
        val sum = CRC32()
        dictionary.listFiles().orEmpty().filter { it.name != NAME }.sortedBy { it.name }.forEach { file ->
            sum.update(file.name.toByteArray())
            sum.update(file.readBytes())
        }
        return "%08x".format(sum.value)
    }
}
