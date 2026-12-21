plugins { alias(libs.plugins.android.library) }
android { namespace = "ai.mirsad.accessibility" }
dependencies {
 api(project(":core-screen"))
 api(libs.coroutines.android)
 testImplementation(libs.junit)
}
