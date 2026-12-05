pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.application") {
                useVersion("8.4.0")
            }
            if (requested.id.id == "org.jetbrains.kotlin.android") {
                useVersion("1.9.25")
            }
        }
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CosmicLiveStudio"
include(":app")
