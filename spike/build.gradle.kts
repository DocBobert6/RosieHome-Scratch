// Rosie Home S0 SPIKE — NOT production code. See spike/README.md.
// Stack pinned by the blur experiment (EXP_BUILD_LOG.md): AGP 9.5.0,
// Gradle 9.6.0, Kotlin 2.4.21 (AGP built-in — NEVER apply
// org.jetbrains.kotlin.android; CI run 46158809877 failed on exactly
// that), Compose 1.12.1, androidx material3 1.5.0 (1.9.0 is JetBrains,
// not androidx), Haze 2.1.0. minSdk 31, targetSdk 37, compileSdk 37.
plugins {
    id("com.android.application")
    // NOTE: no `org.jetbrains.kotlin.android` — AGP 9.x has built-in
    // Kotlin and applying it is a build error. The Compose compiler
    // plugin below is still required (it is not the Android plugin).
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.rosie.home.spike"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rosie.home.spike"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-s0"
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
    implementation("dev.chrisbanes.haze:haze:2.1.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
    implementation("dev.chrisbanes.haze:haze-glass:2.1.0")
}
