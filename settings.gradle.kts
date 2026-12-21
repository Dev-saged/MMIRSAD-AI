pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
 repositories {
  google(); mavenCentral()
  // مكتبة OCR وحدها من JitPack، بإصدار مثبت
  maven("https://jitpack.io") { content { includeGroup("com.github.adaptech-cz.Tesseract4Android") } }
 }
}
rootProject.name = "MMIRSAD-AI"
include(
 ":app", ":core-common", ":core-tools", ":core-planner", ":core-agent", ":core-network", ":core-ai",
 ":core-ui", ":core-database", ":core-security", ":core-memory",
 ":core-screen", ":core-accessibility", ":core-execution", ":core-models", ":core-voice", ":core-mcp",
 ":feature-onboarding", ":feature-home", ":feature-history", ":feature-settings", ":feature-screen-control", ":feature-providers", ":feature-models", ":feature-voice", ":feature-memory", ":feature-mission",
)
