// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import java.util.Locale

/** Everyday German words that are not in the dictionary. They are meant that way, so they are never corrected. */
object Colloquial {
    fun contains(word: String, locale: Locale) = locale.language == "de" && word.lowercase(locale) in GERMAN

    private val GERMAN = """
        gehts gibts wirds hats wars ists isses machts kommts läufts passts stimmts siehts klappts reichts hängts heißts findeste obs wenns ichs dus
        haste biste kannste willste sollste machste weißte siehste kommste gehste brauchste kriegste
        nen ner nem nix nö nee jo joa jau jup jop jep yep yo ey boah puh hm hmm mhm aha oha uff tja näh hä ups huch juhu
        tschö tschüssi tschüssikowski moin moinsen servus grüzi gemma simma samma hamma bissl bissel bisserl
        dat icke nüscht kieken büschen lütt
        sorry sry ok oki oke okay okidoki lol omg rofl hdl lg vg mfg glg btw
        digga diggah brudi bro mega nice cool chillig chillen gechillt cringe sus safe wild
        insta tiktok whatsapp handy app apps wlan
    """.split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }
}
