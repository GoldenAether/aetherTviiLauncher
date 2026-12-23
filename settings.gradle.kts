pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "MaterialYouTV"
include(":tv-launcher", ":phone-companion", ":flip-launcher")
