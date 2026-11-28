import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// The browser side of the shell: Web Audio, Web Bluetooth, page visibility,
// Web Crypto. Shared by the Compose app (`:webApp`) and the DOM app (`:webDom`).
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }
    sourceSets {
        wasmJsMain.dependencies {
            api(project(":runtime"))
            api(libs.kotlinx.browser)
        }
    }
}
