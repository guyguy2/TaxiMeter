package com.happypuppy.taximeter.presentation

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards production Compose UI under `src/main/java/.../presentation/` against hardcoded English
 * user-facing string literals (Audit F7). `@Preview` functions are skipped since they hold
 * design-time fixtures only.
 */
class StringLiteralGuardTest {

    private fun resolvePresentationDir(): File {
        val relative = "src/main/java/com/happypuppy/taximeter/presentation"
        val direct = File(relative)
        return if (direct.exists()) direct else File("app/$relative")
    }

    private val disallowedPatterns = listOf(
        Regex("""\bText\s*\(\s*"[^"]*[A-Za-z][^"]*""""),
        Regex("""\btext\s*=\s*"[^"]*[A-Za-z][^"]*""""),
        Regex("""\bcontentDescription\s*=\s*"[^"]*[A-Za-z][^"]*""""),
        Regex("""\btitle\s*=\s*"[^"]*[A-Za-z][^"]*""""),
        Regex("""\blabel\s*=\s*"[^"]*[A-Za-z][^"]*"""")
    )

    @Test
    fun productionPresentationFiles_haveNoHardcodedEnglishUiLiterals() {
        val root = resolvePresentationDir()
        assertTrue("Missing presentation directory at ${root.path}", root.isDirectory)

        val violations = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .forEach { file ->
                val nonPreviewLines = stripPreviewFunctions(file.readLines())
                nonPreviewLines.forEach { (lineNumber, line) ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                        return@forEach
                    }
                    if (disallowedPatterns.any { it.containsMatchIn(line) }) {
                        violations.add("${file.name}:$lineNumber -> $trimmed")
                    }
                }
            }

        assertTrue(
            "Found hardcoded English UI string literals in production presentation code:\n" +
                violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    private fun stripPreviewFunctions(lines: List<String>): List<Pair<Int, String>> {
        val kept = mutableListOf<Pair<Int, String>>()
        var pendingPreview = false
        var insidePreviewBody = false
        var braceDepth = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (!insidePreviewBody) {
                if (trimmed.startsWith("@Preview")) {
                    pendingPreview = true
                    return@forEachIndexed
                }
                if (pendingPreview) {
                    val opens = line.count { it == '{' }
                    val closes = line.count { it == '}' }
                    if (opens > 0) {
                        braceDepth = opens - closes
                        if (braceDepth > 0) {
                            insidePreviewBody = true
                        }
                        pendingPreview = false
                    }
                    return@forEachIndexed
                }
                kept.add((idx + 1) to line)
            } else {
                braceDepth += line.count { it == '{' } - line.count { it == '}' }
                if (braceDepth <= 0) {
                    insidePreviewBody = false
                    braceDepth = 0
                }
            }
        }
        return kept
    }
}
