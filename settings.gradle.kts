pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "MMIRSAD-AI"
include(
 ":app", ":core", ":core-common", ":core-tools", ":core-planner", ":core-agent",
 ":core-ui", ":core-database", ":core-security", ":core-memory",
 ":feature-onboarding", ":feature-home", ":feature-history", ":feature-settings",
)
