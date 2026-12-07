plugins { base }

// Base.jar, the base's plugin for Paper and Purpur, goes into build/base/, where the Paper blueprints take it, so no
// blueprint reaches outside this folder.
val basePaper = configurations.create("basePaper") { isTransitive = false }
dependencies { basePaper("io.github.ff0e.chunkfleet:base-paper") }
val copyBase = tasks.register<Sync>("copyBase") {
    from(basePaper)
    into(layout.buildDirectory.dir("base"))
}
tasks.assemble { dependsOn(copyBase) }
