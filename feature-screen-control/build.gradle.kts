plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad.feature.screencontrol"
 buildFeatures { compose = true }
}
dependencies {
 implementation(project(":core-ui"))
 api(project(":core-execution"))
 implementation(libs.lifecycle.runtime)
 implementation(libs.savedstate)
}
