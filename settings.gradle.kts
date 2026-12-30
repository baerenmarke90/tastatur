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
        // Nur die Farbauswahl von HeliBoard, sonst kommt von dort nichts herein.
        maven("https://jitpack.io") { content { includeGroup("com.github.skydoves") } }
    }
}
rootProject.name = "tastatur"
include(":app")
