import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

/**
 * Embeds `openspec/specs/<capability>/spec.md` into the test sources, so the
 * spec scenarios run on every target, also where a test cannot read files
 * (iOS and watchOS simulators, Wasm, JS).
 */
abstract class GenerateSpecs : DefaultTask() {
    @get:InputDirectory
    abstract val specs: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val dollar = "$"
        val entries = specs.get().asFile.listFiles().orEmpty()
            .filter { it.resolve("spec.md").isFile }
            .sortedBy { it.name }
            .joinToString(",\n") { dir ->
                val text = dir.resolve("spec.md").readText().replace(dollar, "$dollar{'$dollar'}")
                "    SpecFile(\"${dir.name}\", \"openspec/specs/${dir.name}/spec.md\", \"\"\"$text\"\"\")"
            }
        val file = output.get().asFile.resolve("com/colorhurry/conformance/Specs.kt")
        file.parentFile.mkdirs()
        file.writeText(
            "// Generated from openspec/specs by :conformance:generateSpecs. Do not edit.\n" +
                "package com.colorhurry.conformance\n\n" +
                "internal val SPECS: List<SpecFile> = listOf(\n$entries,\n)\n",
        )
    }
}

val generateSpecs = tasks.register<GenerateSpecs>("generateSpecs") {
    specs.set(rootProject.layout.projectDirectory.dir("../../openspec/specs"))
    output.set(layout.buildDirectory.dir("generated/specs"))
}

kotlin {
    jvm()
    iosSimulatorArm64()
    macosArm64()
    watchosSimulatorArm64()
    linuxX64()
    mingwX64()
    js {
        nodejs()
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
    }

    sourceSets {
        commonTest {
            kotlin.srcDir(generateSpecs.map { it.output })
            dependencies {
                implementation(project(":runtime"))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}
