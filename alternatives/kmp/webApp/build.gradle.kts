import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// The browser Caller: Kotlin/Wasm with the shared Compose UI, Web Audio and
// Web Bluetooth. The counterpart of `crates/web`.
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "colorhurry"
        browser {
            commonWebpackConfig {
                outputFileName = "colorhurry.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain.dependencies {
            implementation(project(":ui"))
            implementation(project(":webShell"))
        }
    }
}
