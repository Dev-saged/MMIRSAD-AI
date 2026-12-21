plugins { alias(libs.plugins.android.library) }
android { namespace = "ai.mirsad.execution" }
dependencies {
 api(project(":core-agent"))
 api(project(":core-accessibility"))
 testImplementation(libs.junit)
}
