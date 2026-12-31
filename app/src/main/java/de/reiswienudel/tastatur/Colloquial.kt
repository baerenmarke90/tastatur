// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import java.util.Locale

/** Everyday German words that are not in the dictionary. They are meant that way, so they are never corrected. */
object Colloquial {
    fun contains(word: String, locale: Locale) = locale.language == "de" && word.lowercase(locale) in GERMAN

    private val GERMAN = """
        gehts gibts wirds hats wars ists isses machts kommts läufts passts stimmts siehts klappts reichts hängts heißts findeste obs wenns ichs dus
        haste biste kannste willste sollste machste weißte siehste kommste gehste brauchste kriegste
        schaffste kannstes hastes gibste nimmste sagste denkste glaubste meinste findste schreibste rufste holste bringste wärste hättste könntste solltste würdste isset
        sowas sonen sones soner naja nunja achso achja ohje oje ojemine kuck kucken bissle bissi omi opi schatzi bussi
        rumsitzen runterladen runtergeladen rausfinden rausgefunden rüberkommen dahoam heyho hey
        nen ner nem nix nö nee jo joa jau jup jop jep yep yo ey boah puh hm hmm mhm aha oha uff tja näh hä ups huch juhu
        tschö tschüssi tschüssikowski moin moinsen servus grüzi gemma simma samma hamma bissl bissel bisserl
        dat icke nüscht kieken büschen lütt
        sorry sry ok oki oke okay okidoki lol omg rofl hdl lg vg mfg glg btw
        digga diggah brudi bro mega nice cool chillig chillen gechillt cringe sus safe wild
        insta tiktok whatsapp snapchat youtube netflix spotify reddit twitch discord
        usw bzw evtl vllt vlt ggf bspw inkl exkl sog ca etc zb zzgl bzgl mind min std nr str mio mrd jmd
        iwie iwo iwas iwann eig wg wgn kp idk tbh thx pls asap mms ki
    """.split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }
}
