rootProject.name = "colorhurry-kmp"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":core")
include(":runtime")
include(":conformance")
include(":ui")
include(":apple")
include(":androidApp")
include(":desktopApp")
include(":webApp")
include(":webShell")
include(":webDom")
