plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 namespace = "ai.mirsad"
 compileSdk = 37
 defaultConfig {
  applicationId = "ai.mirsad"
  minSdk = 29
  targetSdk = 37
  versionCode = 2
  versionName = "0.2.0"
 }
 buildFeatures { compose = true }
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }
}
dependencies {
 implementation(project(":core"))
 implementation("com.google.ai.edge.litertlm:litertlm-android:0.10.2")
 implementation("com.squareup.retrofit2:retrofit:2.11.0")
 implementation("com.squareup.okhttp3:okhttp:4.12.0")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.json:json:20250517")
 implementation(platform("androidx.compose:compose-bom:2025.10.01"))
 implementation("androidx.compose.material3:material3")
 implementation("androidx.activity:activity-compose:1.11.0")
 implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
 implementation("androidx.datastore:datastore-preferences:1.1.7")
}
androidComponents {
 beforeVariants(selector().withBuildType("release")) { variant ->
  variant.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
 }
}
