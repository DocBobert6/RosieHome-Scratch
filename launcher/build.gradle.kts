// Rosie Home S1 — LAUNCHER CORE (production code, not a spike).
// Stack pinned by S0 (S0_DECISION_RECORD.md): AGP 9.5.0, Gradle 9.6.0,
// Kotlin 2.4.21 (AGP built-in — NEVER apply org.jetbrains.kotlin.android;
// CI run 46158809877 failed on exactly that), Compose 1.12.1, androidx
// material3 1.5.0, minSdk 31, targetSdk 37, compileSdk 37.
// Room 2.8.5 + KSP 2.3.13 (kapt is incompatible with AGP 9 built-in
// Kotlin); DataStore Preferences 1.1.7. No Hilt — manual DI (one
// repository, built in MainActivity). No Haze in S1: the S1 shell is a
// plain functional homescreen; material is S3.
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
        versionCode = 1
        versionName = "0.1.0-s1"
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
}
