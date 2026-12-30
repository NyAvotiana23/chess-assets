pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content { includeGroup("com.github.bhlangonijr") }
        }
    }
}

rootProject.name = "chess-assets"

include(":app")
include(":core:model", ":core:chess", ":core:clock", ":core:tournament")
include(":engine", ":pairing-native", ":data", ":sync")
include(":tools:opening-builder")
