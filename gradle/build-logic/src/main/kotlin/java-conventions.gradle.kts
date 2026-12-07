plugins { `java-library` }

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<JavaCompile>().configureEach { options.release = 25 }

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching(listOf("plugin.yml", "velocity-plugin.json")) { filter { it.replace("@version@", version) } }
}

tasks.test { useJUnitPlatform() }
