plugins { alias(libs.plugins.kotlin.jvm) }
dependencies {
 api(project(":core-common"))
 api(libs.okhttp)
 api(libs.coroutines.core)
 testImplementation(libs.junit)
}
