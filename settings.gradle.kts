pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Melody"
include(":app")
include(":decent-usb-audio-driver")
project(":decent-usb-audio-driver").projectDir = file("third_party/decent-player/decent-usb-audio-driver")
include(":decent-usb-audio-wrapper-media3")
project(":decent-usb-audio-wrapper-media3").projectDir = file("third_party/decent-player/decent-usb-audio-wrapper-media3")
