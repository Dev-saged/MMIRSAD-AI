plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad.ui"
 buildFeatures { compose = true }
}
dependencies {
 api(platform(libs.compose.bom))
 api(libs.compose.material3)
 api(libs.compose.ui)
 api(libs.compose.foundation)
 testImplementation(libs.junit)
}
