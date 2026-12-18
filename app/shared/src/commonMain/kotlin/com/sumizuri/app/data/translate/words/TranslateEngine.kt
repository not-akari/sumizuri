package com.sumizuri.app.data.translate.words

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.http.parameters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

// A translation, and the language the text was in when the engine said it.
class Answer(val text: String, val from: String?)

// The engine says there were too many requests.
class TooManyRequests : Exception("The translate service asks for a break")

// One address that translates a text. What it has to do is only to ask and to read the answer, as the waiting, the trying again and the remembering are done for all of them.
interface TranslateEngine {
    // Where it is, which is also what it is known by.
    val address: String

    // The text in the language with the code given. It finds the language of the text by itself, keeps blank lines, and throws when it has had too many requests.
    suspend fun ask(http: HttpClient, text: String, language: String): Answer
}

// The engines in the order they are asked. The next one is for when the one before does not answer.
val TranslateEngines: List<TranslateEngine> = listOf(
    // The free service of Google Translate that the translate pages of browsers use. It cuts the text in sentences, each with its translation first.
    GoogleEngine("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&dt=t&tl=") { answer ->
        val text = answer.first().jsonArray.joinToString("") {
            it.jsonArray
                .firstOrNull()
                ?.jsonPrimitive
                ?.contentOrNull
                .orEmpty()
        }
        Answer(text, answer.getOrNull(2).asLanguage())
    },
    // The same translator behind the address the Chrome extension uses, with limits of its own. It gives the whole translation first and then its language.
    GoogleEngine("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=") { answer ->
        val parts = answer.first().jsonArray
        Answer(parts.first().jsonPrimitive.content, parts.getOrNull(1).asLanguage())
    },
)

private fun JsonElement?.asLanguage(): String? = (this as? JsonPrimitive)?.contentOrNull

// What a service may answer with when it had too many requests.
private val BusyAnswers =
    setOf(HttpStatusCode.TooManyRequests, HttpStatusCode.Forbidden, HttpStatusCode.ServiceUnavailable)

// An address of Google Translate, which takes the language to translate to at its end, and how its answer is read.
private class GoogleEngine(override val address: String, private val read: (JsonArray) -> Answer) : TranslateEngine {
    override suspend fun ask(http: HttpClient, text: String, language: String): Answer {
        val response = http.submitForm(address + language.encodeURLParameter(), parameters { append("q", text) })
        if (response.status in BusyAnswers) throw TooManyRequests()
        if (response.status != HttpStatusCode.OK) error("The translate service answered ${response.status}")
        val answer = response.bodyAsText()
        // A page in place of an answer is the one that asks whether a person is there.
        if (answer.trimStart().startsWith("<")) throw TooManyRequests()
        return read(Json.parseToJsonElement(answer).jsonArray)
    }
}
