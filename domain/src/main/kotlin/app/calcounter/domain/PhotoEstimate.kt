package app.calcounter.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One food seen in a photo, with a weight range rather than a falsely precise number. */
@Serializable
data class PhotoItem(
    val name: String,
    @SerialName("search_term") val searchTerm: String = "",
    val cooked: Boolean = true,
    @SerialName("grams_low") val gramsLow: Double,
    val grams: Double,
    @SerialName("grams_high") val gramsHigh: Double,
    @SerialName("kcal_per_100g") val kcalPer100: Double,
    @SerialName("protein_per_100g") val proteinPer100: Double,
    @SerialName("carbs_per_100g") val carbsPer100: Double,
    @SerialName("fat_per_100g") val fatPer100: Double,
) {
    val per100: Nutrients get() = Nutrients(kcalPer100, proteinPer100, carbsPer100, fatPer100)

    /** Puts the range in order and drops values no real food has. */
    fun sanitised(): PhotoItem? {
        val values = listOf(gramsLow, grams, gramsHigh).filter { it.isFinite() && it > 0 }.sorted()
        if (values.isEmpty() || name.isBlank()) return null
        if (kcalPer100 !in 0.0..900.0 || listOf(proteinPer100, carbsPer100, fatPer100).any { it !in 0.0..100.0 }) return null
        val middle = grams.takeIf { it in values.first()..values.last() } ?: values[values.size / 2]
        return copy(
            name = name.trim().replaceFirstChar(Char::uppercase),
            searchTerm = searchTerm.ifBlank { name }.trim(),
            gramsLow = values.first(), grams = middle, gramsHigh = values.last(),
        )
    }
}

object PhotoPrompt {
    fun build(plateDiameterCm: Int, note: String): String = buildString {
        append("Identify each separate food or drink in this photo and estimate its weight as served.\n")
        append("Scale: a full-size dinner plate here is $plateDiameterCm cm across. Use cutlery, hands and packaging as further clues.\n")
        append("Rules:\n")
        append("- List visible components separately (for example rice, chicken, sauce). Merge a mixed dish such as curry or lasagne into one item.\n")
        append("- Include cooking oil, butter or dressing only if there is clear evidence of it.\n")
        append("- grams is your best estimate of the edible weight shown. grams_low and grams_high are a range you would be right about 8 times in 10.\n")
        append("- cooked is true when the food is shown cooked. Nutrition values are per 100 g of the food as shown.\n")
        append("- search_term is a short generic UK food name such as \"white rice\" or \"chicken breast\".\n")
        append("- If there is no food, return an empty list.\n")
        if (note.isNotBlank()) append("The person eating adds: ${note.trim()}\n")
    }

    /** Appended for models without schema-constrained output. */
    const val JSON_FORMAT = "Reply with JSON only, no other text, in exactly this form:\n" +
        "{\"items\":[{\"name\":\"\",\"search_term\":\"\",\"cooked\":true,\"grams_low\":0,\"grams\":0,\"grams_high\":0," +
        "\"kcal_per_100g\":0,\"protein_per_100g\":0,\"carbs_per_100g\":0,\"fat_per_100g\":0}]}"
}

object PhotoReplyParser {
    @Serializable
    private data class Reply(val items: List<PhotoItem> = emptyList())

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** @throws IllegalArgumentException when the reply holds no usable JSON. */
    fun parse(reply: String): List<PhotoItem> {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        require(start in 0 until end) { "No JSON in reply" }
        return json.decodeFromString<Reply>(reply.substring(start, end + 1)).items.mapNotNull { it.sanitised() }
    }
}
