plugins {
 alias(libs.plugins.android.library)
}
android {
 namespace = "ai.mirsad.security"
}
dependencies {
 api(project(":core-common"))
 testImplementation(libs.junit)
}
