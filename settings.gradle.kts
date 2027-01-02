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
            content {
                includeGroup("com.github.nuitsjp.muse-gadget-android")
                includeModule("com.github.nuitsjp", "echo-muse-custom-wake")
            }
        }
    }
}

rootProject.name = "echo-muse"
include(":app")

val localGadgetSdk = file("../muse-gadget-android")
if (localGadgetSdk.exists()) {
    includeBuild(localGadgetSdk) {
        dependencySubstitution {
            substitute(module("com.github.nuitsjp.muse-gadget-android:core")).using(project(":core"))
            substitute(module("com.github.nuitsjp.muse-gadget-android:media-rtc")).using(project(":media-rtc"))
            substitute(module("com.github.nuitsjp.muse-gadget-android:wakeword")).using(project(":wakeword"))
        }
    }
}
