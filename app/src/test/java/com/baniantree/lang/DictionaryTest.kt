package com.baniantree.lang

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class DictionaryTest {
    private val d = Dictionary(
        mapOf(
            "Settings" to "Ajustes", "day" to "día", "Level" to "Nivel", "Best" to "Mejor", "Water" to "Agua",
            "{0} coin{1} left" to "Quedan {0} monedas", "Next: {0}" to "Siguiente: {0}", "{0} of {1}" to "{0} de {1}",
        ),
    )

    @Test fun `whole text, capitals and spaces around it`() {
        assertEquals("Ajustes", d.translate("Settings"))
        assertEquals("AJUSTES", d.translate("SETTINGS"))
        assertEquals(" Ajustes ", d.translate(" Settings "))
        assertEquals("⚙ Ajustes", d.translate("⚙ Settings"))
    }

    @Test fun `values go into place and the English plural s is dropped`() {
        assertEquals("Quedan 3 monedas", d.translate("3 coins left"))
        assertEquals("Siguiente: Agua", d.translate("Next: Water"))
        assertEquals("Siguiente: \$5", d.translate("Next: \$5"))
        assertEquals("2 de 9", d.translate("2 of 9"))
    }

    @Test fun `words around numbers`() {
        assertEquals("Nivel 5 · Mejor 9", d.translate("Level 5 · Best 9"))
        assertEquals("Ajustes\nPriya\n2 de 9", d.translate("Settings\nPriya\n2 of 9"))
        assertEquals("Priya · Quedan 3 monedas", d.translate("Priya · 3 coins left"))
    }

    @Test fun `unknown text stays as it is`() {
        assertEquals("Priya", d.translate("Priya"))
        assertEquals("Level up now", d.translate("Level up now"))
        assertEquals("12:30", d.translate("12:30"))
    }

    @Test fun `every language file has the same placeholders as the English`() {
        val hole = Regex("\\{\\d+\\}")
        val dir = listOf("src/main/assets/lang", "../../app/src/main/assets/lang").map(::File).first { it.isDirectory }
        val files = dir.listFiles().orEmpty()
        assertEquals(12, files.size)
        for (f in files) {
            Regex("\"((?:[^\"\\\\]|\\\\.)*)\":\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).forEach { m ->
                val (en, to) = m.destructured
                assertEquals(f.name + ": " + en, hole.findAll(en).map { it.value }.sorted().toList(), hole.findAll(to).map { it.value }.sorted().toList())
            }
        }
    }
}
