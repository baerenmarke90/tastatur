// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import java.util.Locale

/** Set phrases for [TwoWords], written for this app. If several fit, the first one counts. */
object Phrases {
    /** After these single words nearly everything can follow. They only count at the beginning of a sentence, or with another word before them. */
    private val OPEN = """
        ich du er sie es wir ihr das der die den dem ein eine einen einem mit auf in im an am zu zum zur für von vor bei nach aus um und oder aber wie was wo wann wer kannst können könnten
        hast habe haben hat bin bist ist sind war wird würde gibt geht kein keine nicht noch schon so da bis alles gute guten viel mal nur auch wenn dass
        liebe viele schönen schönes gib sag lass pass stehe hallo
        i you he she it we they the a an to for of in on at and or but how what where when who can could have has had is are was will would do don't no not so if that see good let thank
    """.split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }

    /** After these, too, a set phrase is only one of many ways to go on. */
    private val LOOSE = """
        mich dich uns euch mir dir ihm ihr ihnen sich weiß wollte will komme kommst muss möchte hoffe kann macht machst klingt hört sieht heute morgen gerade leider kurz
        etwas später gerne woche jahr zeit fragen anhang jeden keinen anderen nächsten letzten
        me my am know look forward please late nice call at way
    """.split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }

    /** Whether hardly anything else comes after [word], such as after "Vielen". */
    fun isExpectedAfter(word: String) = word !in OPEN && word !in LOOSE

    /** What comes after [before], whose last word is right before the cursor. The more words match, the better. */
    fun after(before: List<String>, atStart: Boolean, locale: Locale): String? {
        val phrases = (if (locale.language == "de") german else if (locale.language == "en") english else return null)
        for (length in minOf(MAX_BEFORE, before.size) downTo 1) {
            if (length == 1 && before.last() in OPEN && !(atStart && before.size == 1)) return null
            val found = phrases[before.takeLast(length).joinToString(" ")] ?: continue
            return if (locale.country == "CH" || locale.country == "LI") found.replace("ß", "ss") else found
        }
        return null
    }

    private const val MAX_BEFORE = 3

    private fun read(text: String): Map<String, String> {
        val map = HashMap<String, String>()
        text.trimIndent().lines().forEach { line ->
            val words = line.trim().split(' ')
            for (next in 1..words.size - 2) for (length in (if (next == 1) 1 else 2)..minOf(MAX_BEFORE, next))
                // a single word is only enough if it begins the phrase
                map.putIfAbsent(words.subList(next - length, next).joinToString(" ").lowercase(), "${words[next]} ${words[next + 1]}")
        }
        return map
    }

    private val german by lazy { read("""
        Mit freundlichen Grüßen
        Sehr geehrte Damen und Herren
        Vielen Dank für deine Hilfe
        Vielen Dank für die schnelle Antwort
        Herzlichen Glückwunsch zum Geburtstag
        Alles Gute zum Geburtstag
        Alles Liebe zum Geburtstag
        Guten Morgen zusammen
        Guten Tag zusammen
        Guten Abend zusammen
        Liebe Grüße an alle
        Viele Grüße an alle
        Bis morgen früh
        Bis gleich dann
        Es tut mir leid
        Tut mir leid
        Das tut mir leid
        Tut mir wirklich leid
        Ich freue mich schon auf
        Ich freue mich auf
        freue mich auf Ihre Antwort
        Ich wünsche dir einen schönen Tag
        Ich wünsche Ihnen einen schönen Tag
        wünsche euch einen schönen Tag
        einen schönen Tag noch
        ein schönes Wochenende
        Schönes Wochenende euch
        Schönen Tag noch
        Schönen Abend noch
        Gute Besserung und
        Guten Rutsch ins neue Jahr
        ins neue Jahr
        Frohe Weihnachten und einen guten Rutsch
        Frohes neues Jahr
        Wie geht es dir
        Wie geht es euch
        Wie geht es Ihnen
        Mir geht es gut
        Wie sieht es aus
        Wie spät ist es
        Was machst du gerade
        Was machst du heute
        Wo bist du gerade
        Wann hast du Zeit
        Wann kommst du nach Hause
        Hast du Lust auf
        Hast du heute Zeit
        Hast du schon gegessen
        Hast du kurz Zeit
        Kannst du mir bitte
        Kannst du mich anrufen
        Können wir das auf morgen verschieben
        Könnten Sie mir bitte weiterhelfen
        Sag mir bitte Bescheid
        Sag mir Bescheid
        gib mir Bescheid
        sage dir Bescheid
        Ich melde mich später
        melde mich später noch
        melde mich morgen bei dir
        Ich bin gleich da
        Ich bin gerade unterwegs
        Ich bin auf dem Weg
        bin auf dem Weg nach Hause
        auf dem Weg nach Hause
        Ich komme etwas später
        komme etwas später nach Hause
        Ich habe keine Ahnung
        Ich habe keine Zeit
        Ich habe leider keine Zeit
        habe leider keine Zeit
        Ich weiß es nicht
        weiß es noch nicht
        Ich weiß nicht genau
        Ich muss noch schnell
        Ich wollte nur kurz fragen
        wollte nur kurz fragen
        Ich hoffe es geht dir gut
        hoffe es geht dir gut
        Kein Problem für mich
        Gar kein Problem
        Das ist eine gute Idee
        ist eine gute Idee
        Das hört sich gut an
        hört sich gut an
        Das klingt gut
        Das ist nicht so schlimm
        ist nicht so schlimm
        Das macht nichts
        Das kann ich verstehen
        Das weiß ich nicht
        Auf jeden Fall
        auf keinen Fall
        in jedem Fall
        auf der anderen Seite
        auf der einen Seite
        von Anfang an
        so schnell wie möglich
        so bald wie möglich
        nach wie vor
        vor allem in
        ab und zu mal
        im Großen und Ganzen
        in der nächsten Woche
        in den nächsten Tagen
        in den letzten Tagen
        in der letzten Zeit
        zum ersten Mal
        zum letzten Mal
        den ganzen Tag
        die ganze Zeit
        die ganze Nacht
        noch ein bisschen
        ein kleines bisschen
        Lass uns morgen
        Lass uns telefonieren
        Schlaf gut und
        Pass auf dich auf
        Für Fragen stehe ich gerne zur Verfügung
        stehe ich gerne zur Verfügung
        stehe ich Ihnen gerne zur Verfügung
        gerne zur Verfügung
        Im Anhang finden Sie
        Anbei erhalten Sie
        Vielen Dank im Voraus
        Ich bedanke mich für
        bedanke mich im Voraus
        Hallo zusammen
        Hiermit kündige ich
        hiermit möchte ich
        Ich möchte gerne
    """) }

    private val english by lazy { read("""
        Thank you very much
        Thank you so much
        Thanks a lot for
        Thank you for your help
        How are you doing
        How is it going
        I am on my way
        on my way home
        I will let you know
        Let me know if
        let me know if you need
        I don't know
        I look forward to hearing from you
        look forward to seeing you
        looking forward to it
        See you later
        See you soon
        See you tomorrow morning
        Have a nice day
        Have a great day
        Have a good time
        Happy birthday to you
        Good morning everyone
        Good luck with
        Sorry for the late reply
        I am sorry for
        Nice to meet you
        What are you doing
        Where are you now
        Can you please call me
        Could you please send me
        as soon as possible
        at the same time
        at the end of the day
        by the way
        on the other hand
        for the first time
        in the meantime I
        a little bit of
        no problem at all
        Please let me know
        Kind regards from
        Merry Christmas and a happy new year
        a happy new year
        To whom it may concern
    """) }
}
