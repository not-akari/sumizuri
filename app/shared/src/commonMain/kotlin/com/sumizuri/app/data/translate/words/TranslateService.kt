package com.sumizuri.app.data.translate.words

import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.net.SiteKinds
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

// How long to wait before asking again once every engine failed, and how often that is done.
private const val RetryAfterMs = 1_500L
private const val Tries = 2

// The longest a text waits for an address that asked for a break.
private val LongestWait = 2.minutes

// How many lines are kept with their translation, so one said again is not asked again.
private const val KeepLines = 2_000

// How long the service has to answer one batch.
private const val AnswerWithinMs = 20_000L

// The answer to a batch is cut back at its blank lines.
private val BlankLine = Regex("\\n\\s*\\n")

// Has words translated by the engines, the first one that answers. It takes the way through the network that is set for the kind of words it carries.
class TranslateService(kind: Kind, private val engines: List<TranslateEngine> = TranslateEngines) : WordTranslator {
    private val http = HttpClient { install(HttpTimeout) { requestTimeoutMillis = AnswerWithinMs } }

    init {
        engines.forEach { SiteKinds.mark(it.address, kind) }
    }

    // Lines that were asked before are taken from memory.
    override suspend fun together(texts: List<String>, language: String): Translated {
        val known = Lines.of(language)
        val missing = texts.filter { it !in known }.distinct()
        val asked = if (missing.isEmpty()) Translated(emptyList(), null) else askTogether(missing, language)
        val answers = missing.zip(asked.texts).toMap()
        Lines.keep(language, answers)
        return Translated(texts.map { known[it] ?: answers.getValue(it) }, asked.from)
    }

    // Pieces that did not come back one for one are sent again in two halves, as one by one would run into the limits of the service.
    private suspend fun askTogether(texts: List<String>, language: String): Translated {
        val answer = ask(texts.joinToString(Gap), language)
        if (texts.size == 1) return Translated(listOf(answer.text.trim()), answer.from)
        val parts = answer.text.split(BlankLine).map { it.trim() }
        if (parts.size == texts.size) return Translated(parts, answer.from)
        val half = texts.size / 2
        val (first, second) = listOf(texts.take(half), texts.drop(half)).map { askTogether(it, language) }
        return Translated(first.texts + second.texts, answer.from)
    }

    // Asks the engines one after the other, and all once more after a short wait. One that asks for a break gets one, and the text waits for it when that does not take too long.
    private suspend fun ask(text: String, language: String): Answer = TranslatePace.inTurn {
        var failures = 0
        while (failures < Tries) {
            for (engine in engines) {
                if (TranslatePace.isResting(engine.address)) continue
                try {
                    val answer = TranslatePace.request { engine.ask(http, text, language) }
                    TranslatePace.answered(engine.address)
                    return@inTurn answer
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: TooManyRequests) {
                    TranslatePace.rest(engine.address)
                } catch (_: Exception) {
                    // The next one may still answer.
                }
            }
            val wait = TranslatePace.untilOneMay(engines.map { it.address })
            if (wait == null) {
                failures++
            } else if (wait > LongestWait) {
                throw TooManyRequests()
            }
            if (failures < Tries) delay(wait ?: RetryAfterMs.milliseconds)
        }
        error("The translate service did not answer")
    }

    override fun close() = http.close()
}

// The lines translated since the app started, for the language asked last.
private object Lines {
    @Volatile
    private var language = ""

    @Volatile
    private var lines = emptyMap<String, String>()

    fun of(wanted: String): Map<String, String> = if (wanted == language) lines else emptyMap()

    fun keep(wanted: String, added: Map<String, String>) {
        val before = of(wanted)
        lines = if (before.size + added.size > KeepLines) added else before + added
        language = wanted
    }
}
