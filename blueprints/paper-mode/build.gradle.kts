plugins { id("paper-conventions") }
// The plugin takes its blueprint's version, so there is one number to raise.
version = Regex("""(?m)^version = "(.+)"$""").find(file("blueprint.toml").readText())!!.groupValues[1]

dependencies { compileOnly("io.github.ff0e.chunkfleet:base-paper") }

tasks.jar { archiveFileName = "PaperMode.jar" }
