import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// The lean browser Caller: Kotlin/Wasm and plain DOM, no Compose. The
// like-for-like counterpart of the DOM shell in `crates/web`.
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "colorhurry-dom"
        browser {
            commonWebpackConfig {
                outputFileName = "colorhurry-dom.js"
            }
        }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain.dependencies {
            implementation(project(":webShell"))
        }
    }
}
