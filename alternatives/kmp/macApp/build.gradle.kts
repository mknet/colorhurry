import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// The game as a Compose Desktop app for the Mac: the shared screen and
// controller on the JVM, BLE through libcolorhurryble.dylib (Kotlin/Native
// CoreBluetooth from :apple) over JNA.

dependencies {
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna)
}

kotlin {
    jvmToolchain(21)
}

// Compose copies `appResources/<os>-<arch>` into the app; the dylib goes there.
val appResources = layout.buildDirectory.dir("appResources")
val copyBleLibrary by tasks.registering(Copy::class) {
    dependsOn(":apple:linkReleaseSharedMacosArm64")
    from(rootDir.resolve("apple/build/bin/macosArm64/releaseShared")) { include("*.dylib") }
    into(appResources.map { it.dir("macos-arm64") })
}

compose.desktop {
    application {
        mainClass = "com.colorhurry.mac.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "ColorHurryKMPMac"
            packageVersion = "1.0.0"
            appResourcesRootDir.set(appResources)
            macOS {
                bundleID = "com.colorhurry.kmp.compose"
                dockName = "Color Hurry"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSBluetoothAlwaysUsageDescription</key>
                        <string>Color Hurry listens for the colors of the boards and phones nearby.</string>
                    """.trimIndent()
                }
            }
        }
    }
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(copyBleLibrary) }
