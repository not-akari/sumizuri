package com.sumizuri.app.data.translate.models

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import okio.Path
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.time.Duration.Companion.hours

actual val CanRunModels: Boolean = true

actual fun openModelRunner(folder: Path): ModelRunner {
    clearOldCopies()
    return OnnxModelRunner(folder)
}

// The library unpacks itself into a new temporary folder at every start, and Windows does not let it delete that copy on the way out. Copies in use cannot be deleted, and young ones may belong to an app that is just starting.
private fun clearOldCopies() {
    if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) return
    val before = System.currentTimeMillis() - 1.hours.inWholeMilliseconds
    File(System.getProperty("java.io.tmpdir").orEmpty())
        .listFiles { file -> file.isDirectory && file.name.startsWith("onnxruntime-java") }
        ?.filter { it.lastModified() < before }
        ?.forEach { copy ->
            copy.listFiles()?.forEach { it.delete() }
            copy.delete()
        }
}

// The models run by ONNX Runtime, which has the same calls on the desktop and on Android. Each is only loaded once it is needed, as a chapter in one language leaves half of them alone.
private class OnnxModelRunner(private val folder: Path) : ModelRunner {
    // Told not to note anything about its use with the system.
    private val runtime = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
    private val opened = mutableMapOf<ModelFile, OrtSession>()

    // Half of the processor at most, so the pages keep turning smoothly, and its threads rest between two runs in place of spinning.
    private fun loaded(file: ModelFile): OrtSession = opened.getOrPut(file) {
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))
            options.addConfigEntry("session.intra_op.allow_spinning", "0")
            runtime.createSession((folder / file.name).toString(), options)
        }
    }

    private fun OrtSession.answer(input: OnnxTensor): FloatArray =
        run(mapOf(inputNames.first() to input)).use { it.numbers(0) }

    private fun ModelPicture.tensor(): OnnxTensor =
        OnnxTensor.createTensor(runtime, FloatBuffer.wrap(values), longArrayOf(1, 3, height.toLong(), width.toLong()))

    private fun number(value: Int): OnnxTensor =
        OnnxTensor.createTensor(runtime, LongBuffer.wrap(longArrayOf(value.toLong())), longArrayOf(1, 1))

    override fun answer(model: ModelFile, picture: ModelPicture): FloatArray =
        picture.tensor().use { loaded(model).answer(it) }

    override fun write(model: WritingModel, picture: ModelPicture, first: Int, choose: (FloatArray) -> Int?) {
        val seen = picture.tensor().use { input -> loaded(model.eye).run(mapOf("pixel_values" to input)) }
        // What the model remembers of the letters so far is handed from each round to the next.
        var place: Int
        var memory = seen.use {
            val view = it[0] as OnnxTensor
            place = view.info.shape[1].toInt() + 1
            number(first).use { start ->
                loaded(model.opener).run(
                    mapOf(
                        "vision_embeds" to view,
                        "input_ids" to start,
                    ),
                )
            }
        }
        try {
            var letter = choose(memory.lastScores())
            while (letter != null) {
                val next = next(model.writer, letter, place, memory)
                memory.close()
                memory = next
                place++
                letter = choose(memory.lastScores())
            }
        } finally {
            memory.close()
        }
    }

    private fun next(model: ModelFile, letter: Int, place: Int, memory: OrtSession.Result): OrtSession.Result =
        number(letter).use { word ->
            val writer = loaded(model)
            number(place).use { at ->
                val inputs = mutableMapOf("input_ids" to word, "position_ids" to at)
                // The memory comes out after the scores, in the same order the next round takes it.
                val kept = writer.inputNames.filter { it.startsWith("past_") }
                kept.forEachIndexed { index, name -> inputs[name] = memory[index + 1] as OnnxTensor }
                writer.run(inputs)
            }
        }

    private fun OrtSession.Result.numbers(at: Int): FloatArray {
        val buffer = (get(at) as OnnxTensor).floatBuffer
        return FloatArray(buffer.remaining()).also { buffer.get(it) }
    }

    // The scores of the last letter, which are the end of the list when there are several.
    private fun OrtSession.Result.lastScores(): FloatArray {
        val letters = (get(0) as OnnxTensor)
            .info.shape
            .last()
            .toInt()
        val all = numbers(0)
        return if (all.size == letters) all else all.copyOfRange(all.size - letters, all.size)
    }

    override fun close() {
        opened.values.forEach { it.close() }
        opened.clear()
    }
}
