plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad.feature.onboarding"
 buildFeatures { compose = true }
}
dependencies {
 implementation(project(":core-ui"))
 implementation(project(":core-memory"))
}
