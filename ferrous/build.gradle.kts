// Top-level build file. Plugin versions are declared here and applied
// (without version) in app/build.gradle.kts — standard Gradle plugin
// management pattern, keeps version bumps to one place.
plugins {
    id("com.android.application") version "8.7.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    id("com.chaquo.python") version "16.0.0" apply false
}
