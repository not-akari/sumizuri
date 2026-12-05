import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.imageio.ImageIO

// The debug run on Windows starts through a java of our own, so Task Manager shows it as Sumizuri Debug with its red icon and not as the JDK. The JDK Gradle runs on is copied once with links, which take no room, our java takes the place of its java.exe, and the real one stays beside it for the commands ours passes on.
abstract class DebugJdk : DefaultTask() {
    @get:Input
    abstract val jdkHome: Property<String>

    @get:InputFile
    abstract val launcher: RegularFileProperty

    @get:InputFile
    abstract val iconPicture: RegularFileProperty

    @get:Internal
    abstract val folder: DirectoryProperty

    @TaskAction
    fun make() {
        val home = File(jdkHome.get())
        val target = folder.get().asFile
        val program = launcher.get().asFile
        val picture = iconPicture.get().asFile
        val stampFile = File(target, "sumizuri-debug.stamp")
        val stamp = listOf(
            home.path,
            program.length(),
            program.lastModified(),
            picture.lastModified(),
        ).joinToString("\n")
        if (stampFile.isFile && stampFile.readText() == stamp) return
        target.deleteRecursively()
        home.walkTopDown().filter { it.isFile }.forEach { source ->
            val copy = File(target, source.relativeTo(home).path)
            copy.parentFile.mkdirs()
            // A link costs no room and stays the same file. A drive that cannot link gets a copy.
            runCatching { Files.createLink(copy.toPath(), source.toPath()) }
                .getOrElse { Files.copy(source.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        }
        val bin = File(target, "bin")
        val java = File(bin, "java.exe")
        // The link is removed first, so the java.exe of the JDK itself is never changed.
        java.delete()
        Files.copy(program.toPath(), java.toPath())
        Files.createLink(File(bin, "java-real.exe").toPath(), File(home, "bin/java.exe").toPath())
        val icon = File(temporaryDir, "sumizuri-debug.ico")
        icon.writeBytes(debugIcon(ImageIO.read(picture)))
        val result = ProcessBuilder(
            program.path,
            "--stamp",
            java.path,
            icon.path,
            "Sumizuri Debug",
        ).inheritIO().start().waitFor()
        if (result != 0) throw GradleException("The name and icon could not be written into the debug java")
        stampFile.writeText(stamp)
    }

    // The icon of the app drawn smaller on a red rounded square, as the debug window draws it, at the sizes Windows asks for, each kept as a PNG inside the .ico file.
    private fun debugIcon(app: BufferedImage): ByteArray {
        val sizes = listOf(16, 20, 24, 32, 40, 48, 64, 256)
        val pictures = sizes.map { size ->
            val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val pen = image.createGraphics()
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            pen.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            pen.color = Color(0xC6, 0x28, 0x28)
            val corner = size * 0.22 * 2
            pen.fill(RoundRectangle2D.Double(0.0, 0.0, size.toDouble(), size.toDouble(), corner, corner))
            val inset = (size * 0.12).toInt()
            pen.drawImage(app, inset, inset, size - inset * 2, size - inset * 2, null)
            pen.dispose()
            ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        }
        val out = ByteArrayOutputStream()
        fun short(value: Int) = out.write(byteArrayOf(value.toByte(), (value shr 8).toByte()))
        fun int(value: Int) = out.write(
            byteArrayOf(
                value.toByte(),
                (value shr 8).toByte(),
                (value shr 16).toByte(),
                (
                    value shr
                        24
                    ).toByte(),
            ),
        )
        short(0)
        short(1)
        short(sizes.size)
        var offset = 6 + 16 * sizes.size
        sizes.forEachIndexed { at, size ->
            out.write(if (size >= 256) 0 else size)
            out.write(if (size >= 256) 0 else size)
            out.write(0)
            out.write(0)
            short(1)
            short(32)
            int(pictures[at].size)
            int(offset)
            offset += pictures[at].size
        }
        pictures.forEach { out.write(it) }
        return out.toByteArray()
    }
}

val debugJavaDir = layout.projectDirectory.dir("debugjava")

val buildDebugJava = tasks.register<Exec>("buildDebugJava") {
    val chosen = providers.gradleProperty("cargo")
    val home = File(System.getProperty("user.home"), ".cargo/bin/cargo.exe")
    inputs.dir(debugJavaDir.dir("src"))
    inputs.files(debugJavaDir.file("Cargo.toml"), debugJavaDir.file("Cargo.lock"))
    outputs.file(debugJavaDir.file("target/release/sumizuri-debug-java.exe"))
    onlyIf { System.getProperty("os.name").lowercase().contains("win") }
    workingDir(debugJavaDir)
    // The MinGW that comes with Rust has no assembler, so a build with it takes the one kept beside Rust, when there is one.
    val tools = File(System.getProperty("user.home"), ".rust-tools/binutils/ucrt64/bin")
    if (tools.isDirectory) environment("PATH", tools.path + File.pathSeparator + System.getenv("PATH"))
    executable(chosen.orNull ?: if (home.isFile) home.absolutePath else "cargo")
    args("build", "--release", "--locked")
}

val debugJdk = tasks.register<DebugJdk>("debugJdk") {
    dependsOn(buildDebugJava)
    onlyIf { System.getProperty("os.name").lowercase().contains("win") }
    jdkHome.set(providers.systemProperty("java.home"))
    launcher.set(debugJavaDir.file("target/release/sumizuri-debug-java.exe"))
    iconPicture.set(layout.projectDirectory.file("icons/app-icon.png"))
    folder.set(layout.buildDirectory.dir("debug-jdk"))
    outputs.upToDateWhen { false }
}

// Only the plain run uses it. The hot reload run keeps its own Java, which it needs.
if (System.getProperty("os.name").lowercase().contains("win")) {
    tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
        dependsOn(debugJdk)
        setExecutable(
            layout.buildDirectory
                .file("debug-jdk/bin/java.exe")
                .get()
                .asFile.absolutePath,
        )
    }
}
