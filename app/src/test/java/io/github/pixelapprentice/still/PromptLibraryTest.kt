package io.github.pixelapprentice.still

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the bundled prompt library (app/src/main/assets/prompts.json).
 * Saved exclusions and recent history refer to prompt IDs, so an ID may never disappear.
 * Plain-text parsing on purpose: org.json is a stub in JVM unit tests.
 */
class PromptLibraryTest {
    private data class Row(val id: String, val kind: String, val category: String, val text: String)

    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }

    private val rows: List<Row> by lazy {
        val json = File(assets, "prompts.json").readText()
        val obj = Regex("""\{[^{}]*\}""")
        fun field(s: String, name: String) = Regex("\"$name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(s)?.groupValues?.get(1) ?: ""
        obj.findAll(json).map { m -> m.value.let { Row(field(it, "id"), field(it, "kind"), field(it, "category"), field(it, "text")) } }.toList()
    }

    @Test fun everyBaselinePromptIdStillExists() {
        val baseline = javaClass.classLoader!!.getResource("prompt-ids-baseline.txt")!!.readText()
            .lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue("baseline list is empty", baseline.size >= 338)
        val ids = rows.map { it.id }.toSet()
        val missing = baseline.filterNot { it in ids }
        assertEquals("Prompt IDs removed or renamed (saved exclusions would break): $missing", emptyList<String>(), missing)
    }

    @Test fun idsAreUniqueAndEveryPromptIsComplete() {
        assertEquals(rows.size, rows.map { it.id }.toSet().size)
        for (r in rows) {
            assertTrue("bad id ${r.id}", r.id.matches(Regex("[a-z0-9_]+")))
            assertTrue("${r.id} has no text", r.text.isNotBlank())
            assertTrue("${r.id} has no category", r.category.isNotBlank())
            assertTrue("${r.id} has unknown kind ${r.kind}", r.kind in setOf("objects", "scenes", "intro", "preview"))
        }
    }

    @Test fun introAndPreviewPhrasesArePresent() {
        val ids = rows.map { it.id }.toSet()
        for (id in listOf("intro1", "intro2", "intro3", "preview")) assertTrue("missing $id", id in ids)
    }

    @Test fun eachModeHasEnoughVarietyForAnHour() {
        // A 60-minute session at the shortest gap needs well over 100 distinct prompts before repeats feel close,
        // and the ShuffleBag avoids the last three categories, so each mode needs several categories.
        for (mode in listOf("objects", "scenes")) {
            val pool = rows.filter { it.kind == mode }
            assertTrue("$mode has only ${pool.size} prompts", pool.size >= 90)
            assertTrue("$mode has too few categories", pool.map { it.category }.toSet().size >= 4)
        }
    }

    @Test fun everyPromptHasARecordingInEveryVoice() {
        // Same rule as the verifyBundledAudio Gradle task, kept here so it is visible in test reports.
        for (voice in listOf("af_heart", "bf_emma", "kristin", "cori")) for (r in rows) {
            val wav = File(assets, "voices/$voice/${r.id}.wav")
            assertTrue("missing $voice/${r.id}.wav", wav.isFile && wav.length() > 48)
        }
    }
}
