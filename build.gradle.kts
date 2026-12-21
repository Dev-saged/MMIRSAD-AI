plugins {
 alias(libs.plugins.android.application) apply false
 alias(libs.plugins.android.library) apply false
 alias(libs.plugins.kotlin.jvm) apply false
 alias(libs.plugins.kotlin.serialization) apply false
 alias(libs.plugins.compose) apply false
 alias(libs.plugins.ksp) apply false
}

subprojects {
 plugins.withId("com.android.library") {
  extensions.configure<com.android.build.api.dsl.LibraryExtension> {
   compileSdk = 37
   defaultConfig { minSdk = 29 }
   compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
   }
  }
 }
 plugins.withId("org.jetbrains.kotlin.jvm") {
  extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> { jvmToolchain(17) }
 }
}
