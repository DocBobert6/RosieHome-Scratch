// Rosie Home S4 — LAUNCHER CORE + ROSIE MATERIAL + FLIP CLOCK / WEATHER HERO (production code).
// Stack pinned by S0 (S0_DECISION_RECORD.md): AGP 9.5.0, Gradle 9.6.0,
// Kotlin 2.4.21 (AGP built-in — NEVER apply `org.jetbrains.kotlin.android`;
// CI run 46158809877 failed on exactly that), Compose 1.12.1, androidx
// material3 1.5.0, minSdk 31, targetSdk 37, compileSdk 37.
// Room 2.8.5 + KSP 2.3.13 (kapt is incompatible with AGP 9 built-in
// Kotlin); DataStore Preferences 1.1.7. No Hilt — manual DI (one
// repository, built in MainActivity). Haze 2.1.0 (haze / haze-blur /
// haze-glass) is the ONLY blur implementation — the real Rosie material
// (S3) over the launcher-drawn wallpaper. The system wallpaper is NEVER
// read for blur (S0 fallback).
plugins {
    id("com.android.application")
    // NOTE: no `org.jetbrains.kotlin.android` — AGP 9.x has built-in
    // Kotlin and applying it is a build error. The Compose compiler
    // plugin below is still required (it is not the Android plugin).
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.rosie.home"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rosie.home"
        minSdk = 31
        targetSdk = 37
        versionCode = 10
        versionName = "0.1.0-s4.6"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Startup gate (StartupGateTest, Robolectric): without this,
    // Robolectric never gets the resource table and the gate silently
    // tests nothing (Marlow lesson, 2026-11-26). PERMANENT.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// S4.6: make unit-test failures debuggable from the CI console log —
// print the full assertion message (the wired tests put the
// Diagnostics logLines in theirs) and test stdout. Without this, a
// failing Robolectric test shows only its line number and the cause
// stays in the un-uploaded XML report. (First attempt put testLogging
// inside testOptions.unitTests.all, which this AGP's Kotlin DSL does
// not resolve — CI 46198327141; tasks.withType<Test> is the form
// that compiles.)
tasks.withType<org.gradle.api.tasks.testing.Test> {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui:1.12.1")
    implementation("androidx.compose.ui:ui-graphics:1.12.1")
    implementation("androidx.compose.foundation:foundation:1.12.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Room (layout persistence — single source of truth) + DataStore (prefs).
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Haze 2.1.0 — the ONLY blur implementation (S3). GlassStyle.clear
    // over the launcher-drawn wallpaper; see ui/RosieMaterial.kt for the
    // token -> GlassStyle mapping (S0 P7). No RenderEffect/AGSL second
    // implementation anywhere.
    implementation("dev.chrisbanes.haze:haze:2.1.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.1.0")

    // Startup gate (StartupGateTest — PERMANENT, same class as
    // HowlingDog's MainActivityStartupTest). Robolectric 4.14.1, SDK
    // pinned to 35 in the test.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.12.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.12.1")
}
