package com.colorhurry.conformance

internal class SpecFile(val capability: String, val path: String, val markdown: String)

internal enum class Keyword { Given, When, Then }

internal class Step(val keyword: Keyword, val text: String, val line: Int)

internal class Scenario(val feature: String, val rule: String, val name: String, val path: String, val line: Int) {
    var manual = false
    val steps = mutableListOf<Step>()
}

/**
 * Reads an OpenSpec spec as scenarios, exactly like `crates/core/tests/cucumber/spec.rs`:
 * Requirement becomes a rule, Scenario stays a scenario, `- **WHEN** …` becomes a
 * step (continuation lines are joined), `**` is dropped, `AND`/`BUT` take the
 * keyword before them, and a `Manual:` line marks a scenario that needs hardware.
 */
internal fun parseSpec(spec: SpecFile): List<Scenario> {
    val scenarios = mutableListOf<Scenario>()
    var rule = ""
    var scenario: Scenario? = null
    var step: Int? = null
    var previous = Keyword.Given
    val texts = mutableListOf<String>()
    fun flush() {
        val s = scenario ?: return
        // Steps are finished once a scenario ends, so their joined text is final.
        texts.clear()
        check(s.steps.isNotEmpty() || s.manual) { "${spec.path}:${s.line}: scenario without steps" }
    }
    spec.markdown.lines().forEachIndexed { n, raw ->
        val line = raw.trim()
        val bullet = line.removePrefix("- **").takeIf { line.startsWith("- **") }?.split("**", limit = 2)
        when {
            line.startsWith("### Requirement:") -> {
                flush()
                rule = line.removePrefix("### Requirement:").trim()
                scenario = null
                step = null
            }
            line.startsWith("#### Scenario:") -> {
                flush()
                scenario = Scenario(spec.capability, rule, line.removePrefix("#### Scenario:").trim(), spec.path, n + 1)
                    .also { scenarios += it }
                step = null
            }
            bullet != null && bullet.size == 2 && scenario != null -> {
                val keyword = when (bullet[0].uppercase()) {
                    "GIVEN" -> Keyword.Given
                    "WHEN" -> Keyword.When
                    "THEN" -> Keyword.Then
                    else -> previous
                }
                previous = keyword
                scenario.steps += Step(keyword, bullet[1].trim().replace("**", ""), n + 1)
                step = scenario.steps.lastIndex
            }
            line.startsWith("Manual:") && scenario != null -> scenario.manual = true
            line.startsWith("#") || line.isEmpty() -> step = null
            step != null -> {
                val s = scenario!!
                val i = step
                val old = s.steps[i]
                s.steps[i] = Step(old.keyword, old.text + " " + line.replace("**", ""), old.line)
            }
        }
    }
    flush()
    return scenarios
}
