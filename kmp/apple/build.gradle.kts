import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

/**
 * `ColorHurryKit`: the KMP runtime plus the Apple shell code (CoreBluetooth
 * scanner, AVAudioEngine tones, watch haptics), written in Kotlin against the
 * Apple platform libraries. The iOS slices also carry the Compose UI.
 */
kotlin {
    val xcf = XCFramework("ColorHurryKit")
    val ios = listOf(iosArm64(), iosSimulatorArm64())
    val others = listOf(macosArm64(), watchosArm64(), watchosDeviceArm64(), watchosSimulatorArm64())
    (ios + others).forEach { target ->
        target.binaries.framework {
            baseName = "ColorHurryKit"
            isStatic = true
            export(project(":runtime"))
            export(project(":core"))
            if (target in ios) export(project(":ui"))
            xcf.add(this)
        }
    }

    applyDefaultHierarchyTemplate()
    sourceSets {
        appleMain.dependencies {
            api(project(":runtime"))
        }
        iosMain.dependencies {
            api(project(":ui"))
        }
    }
}
