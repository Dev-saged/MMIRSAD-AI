plugins { alias(libs.plugins.android.library) }
android { namespace = "ai.mirsad.models" }
dependencies {
 api(project(":core-ai"))
 api(project(":core-database"))
 api(libs.work.runtime)
 implementation(libs.litertlm)
 testImplementation(libs.junit)
}
