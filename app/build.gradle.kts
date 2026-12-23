plugins {
 alias(libs.plugins.android.application)
 alias(libs.plugins.compose)
}
android {
 namespace = "ai.mirsad"
 compileSdk = 37
 defaultConfig {
  applicationId = "ai.mirsad"
  minSdk = 29
  targetSdk = 37
  versionCode = 33
  versionName = "1.17.0"
 }
 buildFeatures { compose = true }
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }
 buildTypes {
  release {
   isMinifyEnabled = true
   isShrinkResources = true
   proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
  }
 }
 // حزمة لكل معمارية: arm64 للهواتف وx86_64 للمحاكي فقط، بدل حزمة شاملة لأربع معماريات
 splits {
  abi {
   isEnable = true
   reset()
   include("arm64-v8a", "x86_64")
   isUniversalApk = false
  }
 }
 packaging {
  jniLibs {
   // ضغط المكتبات الأصلية يقلّص التنزيل للنصف تقريباً
   useLegacyPackaging = true
   // مكتبة JNI في sherpa-onnx لا تعتمد على واجهتي C/C++
   excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
  }
 }
 lint {
  checkDependencies = true
  abortOnError = true
 }
}
dependencies {
 implementation(project(":core-common"))
 implementation(project(":core-ui"))
 implementation(project(":core-database"))
 implementation(project(":core-security"))
 implementation(project(":core-memory"))
 implementation(project(":feature-onboarding"))
 implementation(project(":feature-home"))
 implementation(project(":feature-history"))
 implementation(project(":feature-settings"))
 implementation(project(":feature-screen-control"))
 implementation(project(":core-agent"))
 implementation(project(":core-execution"))
 implementation(project(":core-accessibility"))
 implementation(project(":core-network"))
 implementation(project(":core-ai"))
 implementation(project(":core-models"))
 implementation(project(":feature-providers"))
 implementation(project(":feature-models"))
 implementation(project(":feature-voice"))
 implementation(project(":feature-memory"))
 implementation(project(":feature-mission"))
 implementation(project(":core-voice"))
 implementation(project(":core-mcp"))
 implementation(files("libs/sherpa-onnx-2.0.4.aar"))
 implementation(libs.tesseract)
 implementation(libs.activity.compose)
 implementation(libs.lifecycle.viewmodel.compose)
 implementation(libs.lifecycle.runtime.compose)
 implementation(libs.lifecycle.runtime)
 implementation(libs.datastore.preferences)
 implementation(libs.splashscreen)
 implementation(platform(libs.compose.bom))
 implementation(libs.compose.material3)
 testImplementation(libs.junit)
 testImplementation(libs.json)
}
androidComponents {
 beforeVariants(selector().withBuildType("release")) { variant ->
  variant.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
 }
}
