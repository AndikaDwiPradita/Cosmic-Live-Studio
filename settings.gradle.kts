pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.application") {
                useVersion("8.3.2")
            }
            if (requested.id.id == "org.jetbrains.kotlin.android") {
                useVersion("1.9.24")
            }
        }
    }
    dependencyResolutionManagement {
        repositories.setMode(RepositoryResolutionMode.FAIL_ON_PROJECT_REPOS)
        repositories {
            google()
            mavenCentral()
        }
    }
}

rootProject.name = "CosmicLiveStudio"
include(":app")
