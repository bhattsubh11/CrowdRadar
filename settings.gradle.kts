pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PeopleRadar"
include(":app") // Radar Logger (Stage 1). Later stages add radar-core and the radar app.
