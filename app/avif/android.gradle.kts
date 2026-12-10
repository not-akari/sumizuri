// Our own AVIF reader for phones before Android 12, built by cargo for each kind of processor with the linker of the Android NDK. The Android targets of Rust must be installed, which rustup does with rustup target add.
val avifDir = rootProject.layout.projectDirectory.dir("app/avif")
val avifLibs = layout.buildDirectory.dir("avif-libs")

// The oldest Android the app runs on, which picks the linker.
val avifApi = extensions
    .getByType<VersionCatalogsExtension>()
    .named("libs")
    .findVersion("android-minSdk")
    .get()
    .requiredVersion

// Each kind of processor, with its name in Rust and the start of the name of its NDK linker.
val avifTargets = mapOf(
    "arm64-v8a" to ("aarch64-linux-android" to "aarch64-linux-android"),
    "armeabi-v7a" to ("armv7-linux-androideabi" to "armv7a-linux-androideabi"),
    "x86_64" to ("x86_64-linux-android" to "x86_64-linux-android"),
    "x86" to ("i686-linux-android" to "i686-linux-android"),
)

// The NDK set for the computer, or else the newest one in the Android SDK.
fun findNdk(): File? {
    val named = listOf("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT", "ANDROID_NDK_LATEST_HOME")
        .mapNotNull { System.getenv(it) }
        .map { File(it) }
        .firstOrNull { it.isDirectory }
    if (named != null) return named
    val local = rootProject
        .file("local.properties")
        .takeIf { it.isFile }
        ?.readLines()
        ?.firstOrNull { it.startsWith("sdk.dir=") }
        ?.substringAfter("=")
        ?.replace("\\:", ":")
        ?.replace("\\\\", "\\")
    val sdks = listOfNotNull(System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT"), local)
    return sdks
        .asSequence()
        .mapNotNull { File(it, "ndk").listFiles()?.filter { dir -> dir.isDirectory } }
        .flatten()
        .maxByOrNull { it.name }
}

val buildAvifAndroid = tasks.register("buildAvifAndroid") {
    val ndk = findNdk()
    // The machines of GitHub must build it, so a release never ships without it. A computer without the NDK builds the app without it.
    val required = System.getenv("CI") == "true"
    val cargo = providers.gradleProperty("cargo").orNull ?: "cargo"
    val system = System.getProperty("os.name").lowercase()
    val host = when {
        "win" in system -> "windows-x86_64"
        "mac" in system -> "darwin-x86_64"
        else -> "linux-x86_64"
    }
    val script = if ("win" in system) ".cmd" else ""
    val api = avifApi
    val source = avifDir.asFile
    val targets = avifTargets
    val out = avifLibs
    inputs.dir(avifDir.dir("src"))
    inputs.files(avifDir.file("Cargo.toml"), avifDir.file("Cargo.lock"))
    inputs.property("ndk", ndk?.path ?: "")
    outputs.dir(out)
    doLast {
        if (ndk == null) {
            if (required) {
                throw GradleException(
                    "No Android NDK was found, so the AVIF reader for older phones cannot be built.",
                )
            }
            logger.warn("No Android NDK was found, so this build has no AVIF reader for phones before Android 12.")
            return@doLast
        }
        val bin = ndk.resolve("toolchains/llvm/prebuilt/$host/bin")
        for ((abi, names) in targets) {
            val (rust, clang) = names
            val linker = bin.resolve("$clang$api-clang$script").path
            val key = rust.uppercase().replace('-', '_')
            val build = ProcessBuilder(cargo, "build", "--release", "--locked", "--target", rust)
                .directory(source)
                .redirectErrorStream(true)
            build.environment()["CARGO_TARGET_${key}_LINKER"] = linker
            build.environment()["CC_${rust.replace('-', '_')}"] = linker
            // Pages of 16 KB, which newer phones use and Google Play asks for.
            build.environment()["CARGO_TARGET_${key}_RUSTFLAGS"] = "-C link-arg=-Wl,-z,max-page-size=16384"
            // On 32-bit ARM the AV1 reader asks for a part of Rust that is not stable yet. This lets the stable compiler build that one crate, for that one processor.
            if (abi == "armeabi-v7a") build.environment()["RUSTC_BOOTSTRAP"] = "rav1d"
            val running = build.start()
            val said = running.inputStream.bufferedReader().readText()
            if (running.waitFor() != 0) throw GradleException("The AVIF reader did not build for $abi:\n$said")
            source
                .resolve("target/$rust/release/libsumizuri_avif.so")
                .copyTo(out.get().asFile.resolve("$abi/libsumizuri_avif.so"), overwrite = true)
        }
    }
}
