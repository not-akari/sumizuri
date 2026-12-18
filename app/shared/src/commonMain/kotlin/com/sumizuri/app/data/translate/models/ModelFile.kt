package com.sumizuri.app.data.translate.models

// One file of the models: where it is fetched from, and the size and hash it must have. Each is pinned to one version, so nothing else can take its place.
class ModelFile(val name: String, val address: String, val size: Long, val sha256: String)

// Files that are only of use together, the small ones first, so a download that stops early leaves the least to fetch again.
class ModelPack(files: List<ModelFile>) {
    val files = files.sortedBy { it.size }
    val size = files.sumOf { it.size }
}

// A model that writes what it sees letter by letter: the part that looks at the picture, the one that writes the first letter, the one that writes all the others, and the list of its letters.
class WritingModel(val eye: ModelFile, val opener: ModelFile, val writer: ModelFile, val letters: ModelFile) {
    val files get() = listOf(eye, opener, writer, letters)
}
