buildscript {
    dependencies {
        // Ohne diese Zeile gilt die Kotlin-Fassung, die im Android-Plugin steckt, statt der aus libs.versions.toml.
        classpath(libs.kotlin.gradle.plugin)
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
