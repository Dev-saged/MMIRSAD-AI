plugins {
 alias(libs.plugins.kotlin.jvm)
 alias(libs.plugins.kotlin.serialization)
}
dependencies {
 api(project(":core-network"))
 testImplementation(libs.junit)
}
