plugins {
 alias(libs.plugins.android.library)
 alias(libs.plugins.ksp)
}
android {
 namespace = "ai.mirsad.database"
}
ksp {
 arg("room.schemaLocation", "$projectDir/schemas")
 arg("room.generateKotlin", "true")
}
dependencies {
 api(libs.room.runtime)
 api(libs.room.ktx)
 api(libs.coroutines.core)
 ksp(libs.room.compiler)
 testImplementation(libs.junit)
}
