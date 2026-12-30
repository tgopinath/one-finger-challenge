// Browser version of the 18 games. Standalone build: it compiles the app's own game code
// (engine, logic and renderers) for the web, with a small menu instead of the Android screens.
pluginManagement { repositories { gradlePluginPortal(); google(); mavenCentral() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "onefinger-web"
