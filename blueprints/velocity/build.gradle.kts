plugins { id("java-conventions") }
// The plugin takes its blueprint's version, so there is one number to raise.
version = Regex("""(?m)^version = "(.+)"$""").find(file("blueprint.toml").readText())!!.groupValues[1]

dependencies {
    compileOnly(libs.velocity.api)
    implementation("io.github.ff0e.chunkfleet:base-velocity")
}

// Proxy.jar carries the base, since Velocity gives a plugin no class path of its own.
tasks.jar {
    archiveFileName = "Proxy.jar"
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().map { zipTree(it) } }) { exclude("META-INF/MANIFEST.MF") }
}
