plugins {
 alias(libs.plugins.kotlin.jvm)
 alias(libs.plugins.kotlin.serialization)
}
dependencies {
 api(project(":core-planner"))
 api(libs.coroutines.core)
 testImplementation(libs.junit)
 testImplementation(libs.coroutines.test)
}
