package com.sumizuri.app.feature.reader.translate.page.read

import com.sumizuri.app.data.translate.models.ModelFile
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

// The letters each model knows, in the order of its answers. The lists lie beside the models and are only read once a page needs them.
class ModelLetters(private val folder: Path) {
    private val lines = mutableMapOf<ModelFile, List<String>>()

    fun inJson(file: ModelFile): List<String> = Json.decodeFromString(textOf(file))

    // One letter to a line, which the list may share with the settings of the model.
    fun inLines(file: ModelFile): List<String> = lines.getOrPut(file) {
        val text = textOf(file)
        if (ListStart in text) inSettings(text) else text.lines().filter { it.isNotEmpty() }
    }

    private fun textOf(file: ModelFile) = FileSystem.SYSTEM.read(folder / file.name) { readUtf8() }

    // Some lists are at the end of the settings of the model, one letter to a line and some of them in quotes.
    private fun inSettings(text: String) = text
        .substringAfter(ListStart)
        .lines()
        .mapNotNull { line -> line.trimStart().takeIf { it.startsWith("- ") }?.drop(2) }
        .map { letter ->
            if (letter.length > 2 && letter.first() == '\'' && letter.last() == '\'') {
                letter.substring(1, letter.length - 1).replace("''", "'")
            } else {
                letter
            }
        }
}

private const val ListStart = "character_dict:"
