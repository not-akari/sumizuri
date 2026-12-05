// The browser of the Windows app: a small helper of our own in Rust over the WebView2 of the system, built by cargo, and put with the files of the app with the loader of WebView2 it needs beside it. Only Windows builds it.
val webHelperDir = layout.projectDirectory.dir("webhelper")
val filesOfApp = layout.buildDirectory.dir("app-resources/windows")
val buildWebHelper = tasks.register<Exec>("buildWebHelper") {
    val chosen = providers.gradleProperty("cargo")
    val home = File(System.getProperty("user.home"), ".cargo/bin/cargo.exe")
    inputs.dir(webHelperDir.dir("src"))
    inputs.files(webHelperDir.file("Cargo.toml"), webHelperDir.file("Cargo.lock"))
    outputs.file(webHelperDir.file("target/release/sumizuri-web.exe"))
    onlyIf { System.getProperty("os.name").lowercase().contains("win") }
    workingDir(webHelperDir)
    // The MinGW that comes with Rust has no assembler, so a build with it takes the one kept beside Rust, when there is one.
    val tools = File(System.getProperty("user.home"), ".rust-tools/binutils/ucrt64/bin")
    if (tools.isDirectory) environment("PATH", tools.path + File.pathSeparator + System.getenv("PATH"))
    executable(chosen.orNull ?: if (home.isFile) home.absolutePath else "cargo")
    args("build", "--release", "--locked")
}
val copyWebHelper = tasks.register<Copy>("copyWebHelper") {
    dependsOn(buildWebHelper)
    onlyIf { System.getProperty("os.name").lowercase().contains("win") }
    from(webHelperDir.file("target/release/sumizuri-web.exe"))
    from(
        fileTree(webHelperDir.dir("target/release/build")) {
            include("webview2-com-sys*/**/out/x64/WebView2Loader.dll")
        },
    ) {
        eachFile { path = name }
    }
    includeEmptyDirs = false
    into(filesOfApp)
}
