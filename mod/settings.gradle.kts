pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "mod"

for (version in listOf("mc1_21_11", "mc26")) {
    include(version)
    project(":$version").projectDir = file("src/$version")
}
