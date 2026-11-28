// Rosie Home wallpaper-blur experiment — root build file.
// Versions pinned from verification on 2026-11-28:
// - AGP 9.5.0 supports API 37 (max) with Gradle 9.6.0, JDK 17+.
// - Kotlin 2.4.21 is the version Haze 2.1.0 itself is built with.
// - Haze 2.1.0 (2026-11-02) is the version in the experiment plan.
plugins {
    id("com.android.application") version "9.5.0" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
