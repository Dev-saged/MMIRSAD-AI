plugins { alias(libs.plugins.android.library) }
android { namespace = "ai.mirsad.screen" }
dependencies {
 api(project(":core-tools"))
 testImplementation(libs.junit)
}
