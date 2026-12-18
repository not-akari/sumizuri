package com.sumizuri.app.data.translate.page

import com.sumizuri.app.data.translate.models.ModelFile
import com.sumizuri.app.data.translate.models.ModelPack
import com.sumizuri.app.data.translate.models.WritingModel

private const val FinderHome =
    "https://huggingface.co/drmzero/ascon-bubble/resolve/9a9c036fa366de697566392019ac4ec62003ab03"
private const val ColumnsHome =
    "https://huggingface.co/genshiai-daichi/baberu-ocr/resolve/b9868433dbda3ed9ba1357d008599ff4ada873d5"

// The models of the page translation. The finder is ascon-bubble, the one for columns is baberu-ocr, and the ones for lines are from PaddleOCR, the Vietnamese one taught further by dekthedev, all free to use under the Apache License 2.0.
object PageModels {
    // Looks for speech bubbles and words in a square picture.
    val Finder = ModelFile(
        "bubble.onnx",
        "$FinderHome/ascon-bubble-tiny-int8.onnx",
        5_591_095,
        "50801cf1f07cb3bdb72ef5cef946f7107004d1cddf099c3b08902e95f4038d64",
    )

    // Reads a whole block of Japanese written in columns.
    val Columns = WritingModel(
        eye = ModelFile(
            "vision_int4.onnx",
            "$ColumnsHome/onnx/vision_int4.onnx",
            52_293_486,
            "1967ecef502e4c1e1e7c512ea0a2e06396b39ded87a8a9cc77bd7db2e981a361",
        ),
        opener = ModelFile(
            "decoder_prefill_int8.onnx",
            "$ColumnsHome/onnx/decoder_prefill_int8.onnx",
            35_133_596,
            "187a59cb61d3870f1f97c9eb027eb34ff19d023fba801cda113a13870be0b724",
        ),
        writer = ModelFile(
            "decoder_step_int8.onnx",
            "$ColumnsHome/onnx/decoder_step_int8.onnx",
            34_715_466,
            "46640b0b3db77f0f0eef660bbe5dc9126a5e0fb49eb2786b2edba7b0371d9769",
        ),
        letters = ModelFile(
            "vocab.json",
            "$ColumnsHome/tokenizer/vocab.json",
            130_761,
            "681de4eb83154a397af49e2ddae4705041b12a22e16fe00860b829e889e5f47c",
        ),
    )

    // Everything the person downloads to have pages translated.
    val pack = ModelPack(listOf(Finder) + Columns.files + LineLanguages.flatMap { it.files })
}
