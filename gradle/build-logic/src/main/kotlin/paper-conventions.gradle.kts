plugins { id("java-conventions") }

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies { compileOnly(libs.findLibrary("paper-api").get()) }
