// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import tribixbite.cleverkeys.swipe.ctc.CtcBeamDecoder
import tribixbite.cleverkeys.swipe.ctc.CtcEmissions
import tribixbite.cleverkeys.swipe.ctc.CtcFeaturizer
import tribixbite.cleverkeys.swipe.ctc.CtcLexiconTrie
import tribixbite.cleverkeys.swipe.ctc.CtcScoringParams
import tribixbite.cleverkeys.swipe.ctc.CtcSurfaceForms

class GlideTest {
    /** Die Vergleichswerte liegen CleverKeys bei. Stimmen sie, ist beim Übernehmen nichts kaputtgegangen. */
    private val cases = Json.parseToJsonElement(javaClass.getResource("/ctc/ctc_golden.json")!!.readText()).jsonObject["cases"]!!.jsonArray.map { it.jsonObject }

    private fun JsonElement.numbers() = DoubleArray(jsonArray.size) { jsonArray[it].jsonPrimitive.double }
    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    @Test fun die_Fingerspur_wird_wie_im_Original_aufbereitet() {
        assertEquals(10, cases.size)
        cases.forEach { case ->
            val points = case.getValue("points").jsonObject
            val features = CtcFeaturizer.featurize(points.getValue("x").numbers(), points.getValue("y").numbers(), points.getValue("t").numbers())
            assertArrayEquals(case.text("name"), FloatArray(128) { i -> case.getValue("features").numbers()[i].toFloat() }, features, 1e-6f)
        }
    }

    @Test fun die_Suche_findet_dieselben_Woerter_wie_im_Original() {
        val searches = cases.filter { it.text("kind") == "beam" }
        assertEquals(4, searches.size)
        searches.forEach { case ->
            val alphabet = case.text("alphabet").toCharArray()
            val rows = case.getValue("emissions").jsonArray.map { it.numbers() }
            val emissions = CtcEmissions(FloatArray(rows.size * rows[0].size) { rows[it / rows[0].size][it % rows[0].size].toFloat() }, rows.size, rows[0].size)
            val words = case.getValue("lexicon").jsonArray.associate { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.double }
            val p = case.getValue("params").jsonObject
            fun number(name: String) = p.getValue(name).jsonPrimitive.double
            val params = CtcScoringParams(number("gamma"), number("lambda"), number("beta"), number("alpha"), number("gammaPrune"), number("betaPrune"), p.getValue("beamWidth").jsonPrimitive.int, p.getValue("topK").jsonPrimitive.int)
            val found = CtcBeamDecoder.decode(emissions, CtcLexiconTrie.loadFromFrequencyMap(alphabet, words), params)
            val expected = case.getValue("topk").jsonArray.map(JsonElement::jsonArray).map { row: JsonArray -> row[0].jsonPrimitive.content to row[1].jsonPrimitive.double }
            assertEquals(case.text("name"), expected.map { it.first }, found.map { it.word })
            expected.zip(found).forEach { (wanted, got) -> assertEquals(case.text("name"), wanted.second, got.finalScore, 1e-4) }
            assertEquals(case.text("greedy"), CtcBeamDecoder.greedy(emissions, alphabet))
        }
    }

    /** Wer ein Wörterbuch tauscht, muss tools/glide_woerter.py noch einmal laufen lassen, sonst sucht das Handy lange selbst. */
    @Test fun zu_jedem_mitgelieferten_Woerterbuch_gibt_es_die_fertige_Liste() {
        val lists = File("src/main/assets/glide").list()!!.toSet()
        val dictionaries = File("src/main/assets/dicts").listFiles { file -> file.name.startsWith("main_") }!!
        assertEquals(dictionaries.size, lists.size)
        dictionaries.forEach { file ->
            val id = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            val list = File("src/main/assets/glide", lists.single { id in it }).readLines()
            assertEquals(80_000, list.size)
            assertTrue(file.name, list.map { it.first().lowercaseChar() }.containsAll(('a'..'z').toList()))
        }
    }

    @Test fun Umlaute_und_scharfes_S_liegen_auf_a_bis_z() {
        assertEquals("schon", Glide.surface("schön"))
        assertEquals("strasse", Glide.surface("Straße"))
        assertEquals("gehts", Glide.surface("geht's"))
        assertNull(Glide.surface("3D"))
        assertNull(Glide.surface("..."))
    }

    @Test fun ob_u_oder_ue_zeigt_die_Taste() {
        val places = HashMap<Char, Glide.Board.Place>()
        listOf("qwertzuiopü" to 0, "asdfghjklöä" to 0, "yxcvbnm" to 2).forEachIndexed { row, (letters, start) ->
            letters.forEachIndexed { i, c -> places[c] = Glide.Board.Place(start + i + 0.5, row + 0.5, 0.5, 0.5) }
        }
        val board = Glide.Board(places)
        fun first(path: String, vararg words: Pair<String, Double>): String {
            val spots = path.map { places.getValue(it) }
            val x = ArrayList<Double>()
            val y = ArrayList<Double>()
            spots.zipWithNext().forEach { (a, b) -> for (i in 0..10) { x += board.x(a.x + (b.x - a.x) * i / 10); y += board.y(a.y + (b.y - a.y) * i / 10) } }
            val found = words.map { (word, score) -> tribixbite.cleverkeys.swipe.ctc.CtcCandidate(word, score, 0.0, word.length, 0.0) }
            return Glide.byUmlaut(found, board, x.toDoubleArray(), y.toDoubleArray()).maxBy { it.finalScore }.word
        }
        assertEquals("schön", first("schön", "schon" to 20.0, "schön" to 19.0))
        assertEquals("schon", first("schon", "schon" to 20.0, "schön" to 19.0))
        assertEquals("würde", first("würde", "wurde" to 20.0, "würde" to 19.0))
        assertEquals("wurde", first("wurde", "wurde" to 19.0, "würde" to 20.0))
        assertEquals("hätte", first("hätte", "hatte" to 20.0, "hätte" to 19.0))
        assertEquals("für", first("fur", "für" to 20.0, "wie" to 19.5)) // bequem über das u, und es gibt kein „fur“
    }

    @Test fun die_haeufigere_Schreibweise_steht_vorn_die_andere_bleibt_waehlbar() {
        val lexicon = Glide.Lexicon(sequenceOf("schön" to 120, "schon" to 160, "Haus" to 140, "haus" to 20))
        assertEquals("schon", lexicon.display["schon"] ?: "schon")
        assertEquals(listOf("schön"), lexicon.others["schon"]!!.map { it.word })
        assertEquals("Haus", lexicon.display["haus"])
        assertTrue(lexicon.trie.contains("haus"))
        val found = listOf(tribixbite.cleverkeys.swipe.ctc.CtcCandidate("haus", 10.0, -1.0, 4, lexicon.trie.logFrequencyOf("haus")!!, 0.0, 0.0))
        assertEquals("Haus", CtcSurfaceForms.expand(found, lexicon.display, lexicon.others, 4.0, 8).first().word)
    }
}
