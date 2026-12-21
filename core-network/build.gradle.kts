plugins { alias(libs.plugins.kotlin.jvm) }
dependencies {
 api(project(":core-common"))
 api(libs.okhttp)
 api(libs.coroutines.core)
 api(libs.serialization.json)
 testImplementation(libs.junit)
}
