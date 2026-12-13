// Top-level build file. Plugins are declared here (not applied); versions live in
// gradle/libs.versions.toml (the same toolchain as Seidl Health and Seidl Clock).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
