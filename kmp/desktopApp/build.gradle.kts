plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

compose.desktop {
    application {
        mainClass = "com.colorhurry.desktop.MainKt"
        nativeDistributions {
            packageName = "ColorHurryKMP"
            packageVersion = "1.0.0"
        }
    }
}

// `./gradlew :desktopApp:run --args="--script ../../crates/sim/scripts/caller-round.txt"`
tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
    workingDir = rootDir
}
