package com.sumizuri.app.data.translate.page

import com.sumizuri.app.data.translate.models.ModelFile
import com.sumizuri.app.data.translate.words.isKorean
import com.sumizuri.app.data.translate.words.isVietnamese

// When the model of some languages is asked for the lines of a text.
enum class Turn {
    // First of all, with one line as a test, as it knows its own letters at once.
    ByItsLook,

    // For everything else.
    Main,

    // After the main one, when that one saw Latin letters with marks it may not know.
    ForMarks,

    // When the main one was not sure.
    Last,
}

// A model that reads lines written across, for one language or for some that share their letters, and how to tell that it was the right one.
class LineLanguage(
    val reader: ModelFile,
    // The letters the reader knows, in the order of its answers.
    val letters: ModelFile,
    val turn: Turn,
    // The letters only these languages have, and the least part of a text that must be such.
    val owns: (Char) -> Boolean,
    val ownPart: Float,
    // How sure the reader must be, by the number of its own letters and of all letters.
    val sureFrom: (Int, Int) -> Float,
) {
    val files get() = listOf(reader, letters)
}

private const val PaddleHome =
    "https://huggingface.co/monkt/paddleocr-onnx/resolve/7b02d0a30a07ba2b92ad1ff5a8941ae2c633de65/languages"
private const val WideHome =
    "https://huggingface.co/PaddlePaddle/PP-OCRv6_small_rec_onnx/resolve/b8f84f0b80c529de40b4fbb3544b84fa7233a513"
private const val VietnameseHome =
    "https://huggingface.co/dekthedev/PP-OCRv5-mobile-rec-vi-synth-RK3588/resolve/6bf8e49a3e20eefc3b1f719b49038d22cba57706"

// How sure the main reader is at least of what it knows. It is far above this for that, and below it for letters it was never taught, such as Russian ones.
private const val SureOfWide = 0.87f

// How many letters say enough about a text. Signs of other languages look like one or two letters now and then, but never like a whole line.
private const val ManyLetters = 4

// Every reader of lines the app has. One more language is one more entry here, and its files join the download by themselves.
val LineLanguages: List<LineLanguage> = listOf(
    // Korean.
    LineLanguage(
        ModelFile(
            "korean.onnx",
            "$PaddleHome/korean/rec.onnx",
            13_401_252,
            "322f140154c820fcb83c3d24cfe42c9ec70dd1a1834163306a7338136e4f1eaa",
        ),
        ModelFile(
            "korean.txt",
            "$PaddleHome/korean/dict.txt",
            47_451,
            "a88071c68c01707489baa79ebe0405b7beb5cca229f4fc94cc3ef992328802d7",
        ),
        Turn.ByItsLook,
        owns = Char::isKorean,
        ownPart = 0.5f,
        sureFrom = { own, _ ->
            when {
                own <= 1 -> 0.85f
                own < ManyLetters -> 0.6f
                else -> 0.4f
            }
        },
    ),
    // Chinese, Japanese and the languages written with Latin letters.
    LineLanguage(
        ModelFile(
            "wide.onnx",
            "$WideHome/inference.onnx",
            21_159_378,
            "5435fd747c9e0efe15a96d0b378d5bd157e9492ed8fd80edf08f30d02fa24634",
        ),
        ModelFile(
            "wide.yml",
            "$WideHome/inference.yml",
            150_579,
            "ab078671bb49f06228eadccd34f1bb501e157f7a047095ffb943ba81512c77d1",
        ),
        Turn.Main,
        owns = { true },
        ownPart = 0f,
        sureFrom = { _, _ -> SureOfWide },
    ),
    // Vietnamese with its many marks.
    LineLanguage(
        ModelFile(
            "viet.onnx",
            "$VietnameseHome/ppocrv5_vi_rec.onnx",
            8_068_048,
            "7b024adc9b764447ed81704bf845c84ceb493bdf69b2f0053af2d29c184b84a3",
        ),
        ModelFile(
            "viet.txt",
            "$VietnameseHome/vi_dict.txt",
            2_976,
            "0081e7f08724242c40ca7be750260c158c2431a120db5f7e1bdff8a5afaba76d",
        ),
        Turn.ForMarks,
        owns = Char::isVietnamese,
        ownPart = 0.08f,
        sureFrom = { _, _ -> 0.8f },
    ),
    // Russian and its kin. Short words of it look like Latin ones, so more belief is asked for those.
    LineLanguage(
        ModelFile(
            "cyrillic.onnx",
            "$PaddleHome/eslav/rec.onnx",
            7_870_092,
            "dc6bf0e855247decce214ba6dae5bc135fa0ad725a5918a7fcfb59fad6c9cdee",
        ),
        ModelFile(
            "cyrillic.txt",
            "$PaddleHome/eslav/dict.txt",
            1_663,
            "3e95f1581557162870cacdba5af91a4c6be2890710d395b0c3c7578e7ee5e6eb",
        ),
        Turn.Last,
        owns = { it.code in 0x400..0x52F },
        ownPart = 0.6f,
        sureFrom = { _, all -> if (all < ManyLetters) SureOfWide else 0.75f },
    ),
)
