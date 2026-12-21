plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad.feature.mission"
 buildFeatures { compose = true }
}
dependencies {
 implementation(project(":core-ui"))
 api(project(":core-agent"))
}
