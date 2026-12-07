pluginManagement { includeBuild("gradle/build-logic") }
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}
rootProject.name = "chunkfleet-blueprint"

// Every folder with a build.gradle.kts in these folders is a project named by its path (plugins/creatures is
// :plugins:creatures), so a new blueprint or plugin needs no line here.
for (top in listOf("blueprints", "plugins")) {
    file(top).walk().maxDepth(1)
        .filter { it.resolve("build.gradle.kts").isFile }
        .forEach { include(it.relativeTo(rootDir).invariantSeparatorsPath.replace('/', ':')) }
}

// Chunkfleet's base, which our plugins name as io.github.ff0e.chunkfleet:base-paper and
// io.github.ff0e.chunkfleet:base-velocity, built from its own Gradle build in the chunkfleet submodule.
includeBuild("chunkfleet/base/java") {
    dependencySubstitution {
        substitute(module("io.github.ff0e.chunkfleet:base-paper")).using(project(":paper"))
        substitute(module("io.github.ff0e.chunkfleet:base-velocity")).using(project(":velocity"))
    }
}
