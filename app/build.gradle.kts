// Nach app/build.gradle.kts aus HeliBorg/HeliBoard v4.2, am 29.12.2026 geändert: Kennung, eigene Fassungen der Bibliotheken, nur zwei Bauarten.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    // Der Name der Vorlage bleibt innen stehen: So passen ihre Änderungen später noch, und die C++-Seite findet ihre Klassen.
    namespace = "helium314.keyboard.latin"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    ndkVersion = "28.0.13004108"

    defaultConfig {
        applicationId = "de.reiswienudel.tastatur"
        minSdk = 29
        targetSdk = 36
        // Beginnt bei 10001: AppUpgrade.kt der Vorlage stellt bei Zahlen bis 4201 alte Einstellungen von HeliBoard um.
        versionCode = 10013 // a new number makes the app unpack its dictionaries again
        versionName = "0.2.12"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters.clear()
            // Am Mac einzeln bauen: -Pabi=arm64-v8a. Das spart Zeit und Speicher.
            abiFilters.addAll((project.findProperty("abi") as String?)?.split(",") ?: listOf("armeabi-v7a", "arm64-v8a", "x86_64"))
        }
    }

    androidResources { localeFilters += listOf("en", "de") }

    // Schlüssel für den Store gibt es für diesen Entwurf nicht.
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isJniDebuggable = false
            // -Pklein: ohne ungenutzten Code aus fremden Bibliotheken, damit die Testfassung unter 30 MB bleibt und sich aufs Handy schicken lässt.
            if (project.hasProperty("klein")) {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-klein.pro")
                testProguardFile("proguard-geraetetests.pro")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
        resValues = true
    }
    externalNativeBuild { ndkBuild { path = File("src/main/jni/Android.mk") } }
    packaging {
        jniLibs { useLegacyPackaging = true }
        resources { excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES") }
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint { abortOnError = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.recyclerview)
    implementation(libs.onnxruntime.android)
    implementation(libs.autofill)
    implementation(libs.viewpager2)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.reorderable)
    implementation(libs.colorpicker)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
}

// Die Testfassung packt ihren Code, sonst ist sie dreimal so groß und lässt sich schlecht verschicken.
androidComponents {
    onVariants(selector().withBuildType("debug")) { it.packaging.dex.useLegacyPackaging.set(true) }
}

/** Alle Bibliotheken, die wirklich in der App landen: Grundlage für docs/lizenzen.md. */
tasks.register("listLibraries") {
    val ids = configurations.named("releaseRuntimeClasspath").flatMap { it.incoming.artifacts.resolvedArtifacts }
        .map { all -> all.map { it.id.componentIdentifier.displayName }.distinct().sorted() }
    inputs.property("ids", ids)
    doLast { ids.get().forEach(::println) }
}
