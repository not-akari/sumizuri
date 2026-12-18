package com.sumizuri.app.data.translate.models

import okio.Path

// A picture the way a model takes it: all of the first color, then all of the second and the third, row by row.
class ModelPicture(val values: FloatArray, val width: Int, val height: Int)

// Runs small models on the device itself. It knows nothing of what they are for, so a new model needs no new code for each kind of device. Every call blocks until its answer is there, so they are made away from the thread that draws.
interface ModelRunner : AutoCloseable {
    // All the numbers a model answers one picture with.
    fun answer(model: ModelFile, picture: ModelPicture): FloatArray

    // Lets a model write what it sees in a picture. Each round gives the score of every letter, and the choice made from them goes into the next round. Null ends the writing.
    fun write(model: WritingModel, picture: ModelPicture, first: Int, choose: (FloatArray) -> Int?)
}

// Whether this kind of device can run models.
expect val CanRunModels: Boolean

// Runs the models saved in a folder. Each is loaded when it is first asked, which takes a moment, and stays in the memory until the runner is closed.
expect fun openModelRunner(folder: Path): ModelRunner
