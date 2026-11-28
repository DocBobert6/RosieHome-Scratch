plugins {
    id("com.android.application")
    // NOTE: no `org.jetbrains.kotlin.android` — AGP 9.x has built-in
    // Kotlin and applying it is a build error. The Compose compiler
    // plugin below is still required (it is not the Android plugin).
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.rosie.home.blurexp"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rosie.home.blurexp"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-exp1"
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
    // Haze's own repo pairs Compose 1.12.1 with Material3; the version
    // there (1.9.0) is JetBrains' org.jetbrains.compose.material3, NOT
    // androidx — androidx material3's latest stable is 1.5.0 (verified
    // from Google's maven-metadata on 2026-11-28; 1.9.0 404s). The
    // experiment uses Material3 only for Text.
    implementation("androidx.compose.material3:material3:1.5.0")
    // Haze 2.1.0 — pinned by the experiment plan (haze, haze-blur, haze-glass).
    // Haze's Android target builds on androidx Compose 1.12.1 (verified from
    // the published Gradle module metadata on 2026-11-28), so plain
    // androidx Compose artifacts above are the correct pairing.
    implementation("dev.chrisbanes.haze:haze:2.1.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.1.0")
}
