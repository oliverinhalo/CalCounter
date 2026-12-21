package app.calcounter.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Text shared from a shop's app or a browser. */
data class SharedLink(val url: String, val shop: String, val guessedName: String?) {
    /** The page without tracking extras. Some shops name the product in the query, so the rest of it counts. */
    val identity: String
        get() {
            val page = url.substringBefore('#')
            val query = page.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !tracking.containsMatchIn(it) }.sorted()
            return page.substringBefore('?').trimEnd('/') + if (query.isEmpty()) "" else query.joinToString("&", "?")
        }

    companion object {
        private val tracking = Regex("^(utm_|gclid|gbraid|wbraid|fbclid|msclkid|srsltid|ref=|source=|share|cmpid|_ga)", RegexOption.IGNORE_CASE)
        private val urlPattern = Regex("https?://[^\\s<>\"]+")
        private val shops = mapOf(
            "ocado" to "Ocado", "tesco" to "Tesco", "sainsburys" to "Sainsbury's", "waitrose" to "Waitrose",
            "asda" to "Asda", "morrisons" to "Morrisons", "marksandspencer" to "M&S", "aldi" to "Aldi",
            "lidl" to "Lidl", "iceland" to "Iceland", "amazon" to "Amazon", "coop" to "Co-op",
            "openfoodfacts" to "Open Food Facts",
        )
        private val quantity = Regex("\\b\\d+\\s?(x\\s?\\d+\\s?)?(g|kg|ml|l|cl|pack|s)\\b", RegexOption.IGNORE_CASE)

        fun parse(shared: String, subject: String? = null): SharedLink? {
            val url = urlPattern.find(shared)?.value?.trimEnd('.', ',', ')') ?: return null
            val host = url.substringAfter("://").substringBefore('/').lowercase()
            val shop = shops.entries.firstOrNull { host.contains(it.key) }?.value ?: host.removePrefix("www.")
            val message = shared.replace(url, " ")
            val name = listOfNotNull(subject, message, nameFromUrl(url)).map(::cleanName).firstOrNull { it.length >= 4 }
            return SharedLink(url, shop, name)
        }

        private fun nameFromUrl(url: String): String {
            val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?')
            val slug = path.split('/').filter { segment -> segment.count { it == '-' } >= 1 && segment.any(Char::isLetter) }
                .maxByOrNull { it.length }.orEmpty()
            return slug.split('-').filterNot { part -> part.length > 5 && part.all(Char::isDigit) }.joinToString(" ")
        }

        /** Turns "Check out Heinz Beanz 415g | Ocado" into "Heinz Beanz". */
        fun cleanName(raw: String): String = raw
            .replace(Regex("(?i)(check (this|it)? ?out|i found|have a look at|look at|this product|:)"), " ")
            .substringBefore('|').substringBefore(" - Ocado").substringBefore(" at Ocado")
            .replace(quantity, " ")
            .replace(Regex("\\s+"), " ").trim(' ', '-', ',', '.', '"')
    }
}

/** What the in-app browser read from a product page. */
data class ProductPage(val title: String?, val text: String, val jsonLd: List<String>)

data class LinkedProduct(
    val name: String?,
    val brand: String?,
    val barcode: String?,
    val packGrams: Double?,
    val reading: LabelReading,
)

object ProductPageParser {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }
    private val packSize = Regex("(?:(\\d+)\\s?x\\s?)?(\\d+(?:\\.\\d+)?)\\s?(kg|g|ml|cl|l)\\b", RegexOption.IGNORE_CASE)

    fun parse(page: ProductPage): LinkedProduct {
        val nodes = page.jsonLd.mapNotNull { runCatching { json.parseToJsonElement(it) }.getOrNull() }.flatMap(::objects)
        val product = nodes.firstOrNull { it.isType("Product") }
        val nutrition = nodes.firstOrNull { it.isType("NutritionInformation") }
        val title = product?.string("name") ?: page.title
        val fromText = LabelParser.parseText(nutritionSection(page.text))
        return LinkedProduct(
            name = title?.let(SharedLink::cleanName)?.takeIf { it.isNotBlank() },
            brand = (product?.get("brand") as? JsonObject)?.string("name") ?: product?.string("brand"),
            barcode = listOf("gtin13", "gtin", "gtin8", "gtin14", "gtin12").firstNotNullOfOrNull { product?.string(it) }
                ?.filter(Char::isDigit)?.takeIf { it.length in 8..14 },
            packGrams = title?.let(::packGrams),
            // The visible table always states its basis; structured data often gives values per serving instead.
            reading = if (fromText.per100 != null || nutrition == null) fromText else fromText.orStructured(nutrition),
        )
    }

    /** Starting at the table avoids picking up numbers from reviews and adverts above it. */
    private fun nutritionSection(text: String): String {
        val markers = listOf("Typical Values", "Nutrition information", "Nutritional information", "Nutritional data", "Nutrition")
        val start = markers.firstNotNullOfOrNull { marker -> text.indexOf(marker, ignoreCase = true).takeIf { it >= 0 } } ?: 0
        return text.substring(start).take(4000)
    }

    private fun LabelReading.orStructured(node: JsonObject): LabelReading {
        if (node.string("servingSize")?.replace(" ", "")?.startsWith("100") != true) return this
        fun value(key: String) = node.string(key)?.let { Regex("\\d+(\\.\\d+)?").find(it)?.value?.toDoubleOrNull() }
        return copy(
            kcal = kcal ?: value("calories"),
            protein = protein ?: value("proteinContent"),
            carbs = carbs ?: value("carbohydrateContent"),
            fat = fat ?: value("fatContent"),
            sugar = sugar ?: value("sugarContent"),
            saturates = saturates ?: value("saturatedFatContent"),
            fibre = fibre ?: value("fiberContent"),
        )
    }

    fun packGrams(title: String): Double? {
        val match = packSize.find(title) ?: return null
        val scale = when (match.groupValues[3].lowercase()) {
            "kg", "l" -> 1000.0
            "cl" -> 10.0
            else -> 1.0
        }
        val count = match.groupValues[1].toIntOrNull() ?: 1
        return (match.groupValues[2].toDouble() * scale * count).takeIf { it in 1.0..20000.0 }
    }

    private fun objects(element: JsonElement): List<JsonObject> = when (element) {
        is JsonObject -> listOf(element) + element.values.flatMap(::objects)
        is JsonArray -> element.flatMap(::objects)
        else -> emptyList()
    }

    private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.isType(type: String): Boolean = when (val value = this["@type"]) {
        is JsonPrimitive -> value.contentOrNull == type
        is JsonArray -> value.any { (it as? JsonPrimitive)?.contentOrNull == type }
        else -> false
    }
}
