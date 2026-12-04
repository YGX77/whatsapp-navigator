// Top-level build file. Plugins are applied in :app.
plugins {
    alias(libs.plugins.android.application) apply false
    // Declared (not applied) only to pin the Kotlin Gradle Plugin version that
    // AGP 9's built-in Kotlin support uses, so it matches the Compose compiler plugin.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
