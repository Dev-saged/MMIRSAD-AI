pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "MMIRSAD-AI"
include(":app", ":core")
project(":app").projectDir = file("android/app")
