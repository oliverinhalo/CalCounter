package app.calcounter.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class WebPage(val title: String?, val text: String, val jsonLd: List<String>) {
    /** What the page describes for search engines, however deeply it is nested. */
    internal fun structuredData(): List<JsonObject> =
        jsonLd.mapNotNull { runCatching { json.parseToJsonElement(it) }.getOrNull() }.flatMap(::objects)

    fun isAbout(type: String): Boolean = structuredData().any { it.isType(type) }

    private companion object {
        val json = Json { isLenient = true; ignoreUnknownKeys = true }

        fun objects(element: JsonElement): List<JsonObject> = when (element) {
            is JsonObject -> listOf(element) + element.values.flatMap(::objects)
            is JsonArray -> element.flatMap(::objects)
            else -> emptyList()
        }
    }
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** Pages write either one text or a list of them. */
internal fun JsonObject.strings(key: String): List<String> = when (val value = this[key]) {
    is JsonPrimitive -> listOfNotNull(value.contentOrNull)
    is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    else -> emptyList()
}

internal fun JsonObject.isType(type: String): Boolean = type in strings("@type")
