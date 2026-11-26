package com.colorhurry.conformance

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The scenarios in `openspec/specs` are the tests, on every Kotlin target.
 * A step without a match fails the run, unless the scenario is `Manual:`.
 */
class SpecScenariosTest {
    @Test
    fun scenariosPassAgainstThePureCore() = runAll("core") { CoreHarness() }

    @Test
    fun scenariosPassAgainstTheOrbitStore() = runAll("orbit") { StoreHarness() }

    @Test
    fun everyCapabilityIsRead() {
        val names = SPECS.map { it.capability }
        assertTrue("caller-round" in names && "mode-select" in names, "$names")
    }

    private sealed interface Outcome {
        data object Passed : Outcome

        data object Skipped : Outcome

        data class Failed(val message: String) : Outcome
    }

    private fun run(scenario: Scenario, harness: () -> Harness): Outcome {
        val world = World(harness())
        for (step in scenario.steps) {
            val matches = STEPS.mapNotNull { def ->
                if (def.keyword != step.keyword) return@mapNotNull null
                def.pattern.matchEntire(step.text)?.let { def to it.groupValues.drop(1) }
            }
            when {
                matches.isEmpty() && scenario.manual -> return Outcome.Skipped
                matches.isEmpty() -> return Outcome.Failed("${scenario.path}:${step.line}: no step matches `${step.keyword} ${step.text}`")
                matches.size > 1 -> return Outcome.Failed("${scenario.path}:${step.line}: ambiguous step `${step.text}`")
            }
            val (def, groups) = matches.single()
            try {
                def.run(world, groups)
            } catch (e: Throwable) {
                return Outcome.Failed("${scenario.path}:${step.line}: `${step.keyword} ${step.text}` failed: ${e.message}")
            }
        }
        return Outcome.Passed
    }

    private fun runAll(label: String, harness: () -> Harness) {
        val scenarios = SPECS.flatMap(::parseSpec)
        val outcomes = scenarios.map { it to run(it, harness) }
        val failed = outcomes.mapNotNull { (s, o) -> (o as? Outcome.Failed)?.let { "${s.feature} › ${s.rule} › ${s.name}\n    ${it.message}" } }
        val passed = outcomes.count { it.second == Outcome.Passed }
        val skipped = outcomes.count { it.second == Outcome.Skipped }
        println("[$label] ${scenarios.size} scenarios: $passed passed, $skipped manual, ${failed.size} failed")
        if (failed.isNotEmpty()) fail("[$label] ${failed.size} scenario(s) failed:\n" + failed.joinToString("\n"))
        assertTrue(passed >= 80, "[$label] only $passed scenarios ran")
    }
}
