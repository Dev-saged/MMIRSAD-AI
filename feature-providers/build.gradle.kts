plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad.feature.providers"
 buildFeatures { compose = true }
}
dependencies {
 implementation(project(":core-ui"))
 implementation(project(":core-memory"))
 implementation(project(":core-ai"))
 implementation(project(":core-mcp"))
}
