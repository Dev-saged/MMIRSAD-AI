plugins { alias(libs.plugins.android.library) }
android { namespace = "ai.mirsad.voice" }
dependencies {
 api(project(":core-common"))
 api(libs.coroutines.android)
 testImplementation(libs.junit)
}
