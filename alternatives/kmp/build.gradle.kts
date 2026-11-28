plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
}

// Xcode ships no default watchOS or tvOS test simulator. Name one with
// `-Pcolorhurry.watchSimulator=<name or UDID>` (see `just kmp-test-watch`);
// without it, these simulator tests are skipped.
val watchSimulator = providers.gradleProperty("colorhurry.watchSimulator")
subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        when {
            name.startsWith("watchos") && watchSimulator.isPresent -> device.set(watchSimulator)
            name.startsWith("watchos") || name.startsWith("tvos") -> {
                // A disabled task still resolves its inputs, so name a device to skip the lookup.
                device.set("unused")
                onlyIf("no simulator named for this platform") { false }
            }
        }
    }
}
