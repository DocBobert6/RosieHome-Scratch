// Rosie Home wallpaper-blur experiment — root build file.
// Versions pinned from verification on 2026-11-28:
// - AGP 9.5.0 supports API 37 (max) with Gradle 9.6.0, JDK 17+.
// - AGP 9.x has built-in Kotlin: the standalone
//   `org.jetbrains.kotlin.android` plugin must NOT be applied (CI run
//   46158809877 failed on exactly that). Only the Compose compiler plugin
//   is still applied, at 2.4.21 — the version Haze 2.1.0 itself uses.
// - Haze 2.1.0 (2026-11-02) is the version in the experiment plan.
// - KSP 2.3.13 (versions un-tied from Kotlin since 2.3.0) is the
//   annotation-processing route on AGP 9: kapt is incompatible with
//   AGP 9 built-in Kotlin. Room 2.8.5 is the latest 2.x, KSP-capable.
plugins {
    id("com.android.application") version "9.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.13" apply false
}
