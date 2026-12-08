plugins { id("paper-conventions") }
// The plugin takes its module's version, so there is one number to raise.
version = Regex("""(?m)^version = "(.+)"$""").find(file("module.toml").readText())!!.groupValues[1]

dependencies { implementation("io.github.ff0e.chunkfleet:base-paper") }

// PaperMode.jar carries the base, since Paper gives a plugin no class path of its own.
tasks.jar {
    archiveFileName = "PaperMode.jar"
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().map { zipTree(it) } }) { exclude("META-INF/MANIFEST.MF") }
}
