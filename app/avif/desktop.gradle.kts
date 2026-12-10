// Our own AVIF reader, built by cargo for the computer the app is built on, and put with the other files of the app.
val avifDir = rootProject.layout.projectDirectory.dir("app/avif")
val avifLibrary = System.mapLibraryName("sumizuri_avif")
val avifSystem = System.getProperty("os.name").lowercase().let {
    when {
        "win" in it -> "windows"
        "mac" in it -> "macos"
        else -> "linux"
    }
}
val avifFolder = layout.buildDirectory.dir("app-resources/$avifSystem")

val buildAvif = tasks.register<Exec>("buildAvif") {
    inputs.dir(avifDir.dir("src"))
    inputs.files(avifDir.file("Cargo.toml"), avifDir.file("Cargo.lock"), avifDir.file(".cargo/config.toml"))
    outputs.file(avifDir.file("target/release/$avifLibrary"))
    workingDir(avifDir)
    executable(providers.gradleProperty("cargo").orNull ?: "cargo")
    args("build", "--release", "--locked")
}

val copyAvif = tasks.register<Copy>("copyAvif") {
    dependsOn(buildAvif)
    from(avifDir.file("target/release/$avifLibrary"))
    into(avifFolder)
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(copyAvif) }

// A run is not an installed app, so it finds the reader in the folder the build puts it in.
tasks.withType<JavaExec>().configureEach {
    dependsOn(copyAvif)
    systemProperty("sumizuri.avif.dir", avifFolder.get().asFile.absolutePath)
}
