buildscript {
    dependencies {
        // AGP 9 bringt Kotlin mit; so heben wir es auf die Version aus dem Katalog.
        classpath(libs.kotlin.gradle.plugin)
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
