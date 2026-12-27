pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral(); maven(uri("../maven")) } }
rootProject.name = "Notes"
include(":example")
