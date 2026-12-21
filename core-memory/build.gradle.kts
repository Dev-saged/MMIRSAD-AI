plugins {
 alias(libs.plugins.android.library)
}
android {
 namespace = "ai.mirsad.memory"
}
dependencies {
 api(project(":core-common"))
 api(project(":core-database"))
 api(project(":core-security"))
 api(libs.datastore.preferences)
 testImplementation(libs.junit)
 testImplementation(libs.coroutines.test)
}
dependencies { api(project(":core-ai")) }
