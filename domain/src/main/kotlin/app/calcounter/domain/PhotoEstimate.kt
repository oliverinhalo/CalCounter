package app.calcounter.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What a model made of one food in a photo.
 *
 * @property number of the food in the question, for foods that were named by the user.
 * @property onPack brand and flavour.
 */
data class SeenFood(
    val name: String? = null,
    val number: Int? = null,
    val onPack: String? = null,
    val isCooked: Boolean? = null,
    val grams: Double? = null,
    val likelyGrams: ClosedFloatingPointRange<Double>? = grams?.let { it * 0.6..it * 1.6 },
    val per100: Nutrients? = null,
)

/** @property printed what the phone could read on packs, largest first. */
data class PhotoQuestion(val named: List<String>, val plateCm: Int, val printed: List<String> = emptyList()) {
    private val numbered: String get() = named.mapIndexed { index, name -> "${index + 1}. $name\n" }.joinToString("")
    private val asPrinted: String get() = printed.take(MOST_PRINTED).joinToString(", ")

    fun inDetail(): String = buildString {
        if (named.isEmpty()) {
            append("Identify each separate food or drink in this photo and estimate its weight as served.\n")
        } else {
            append("The person who took this photo says that it shows:\n$numbered")
            append("Find each of them, work out its brand, flavour and size, and return one item for each with its number. Don't return anything else.\n")
        }
        append("Scale: a full-size dinner plate here is $plateCm cm across. Use cutlery, hands and packaging as further clues.\n")
        append("Rules:\n")
        if (named.isEmpty()) {
            append("- number is 0.\n")
            append("- List visible components separately (for example rice, chicken, sauce). Merge a mixed dish such as curry or lasagne into one item.\n")
            append("- Include cooking oil, butter or dressing only if there is clear evidence of it.\n")
            append("- If there is no food, return an empty list.\n")
        }
        append("- name is a short generic UK food name such as \"white rice\" or \"crisps\".\n")
        append("- on_pack is the brand and flavour, such as \"Walkers Cheese & Onion\". Leave it empty when you can't tell.\n")
        append("- grams is your best estimate of the edible weight shown; for something in a closed pack, its net weight. grams_low and grams_high are a range you would be right about 8 times in 10.\n")
        append("- cooked is true when the food is shown cooked. Nutrition values are per 100 g of the food as shown.\n")
        if (printed.isNotEmpty()) append("Text that was read from the photo: $asPrinted\n")
    }

    /** Small models do best with short sections, an example and little to write. */
    fun inShort(): String = buildString {
        if (named.isEmpty()) {
            append("## Task\nList the foods and drinks in the photo, one on each line:\nname | brand and flavour, or - | raw or cooked | grams\n")
        } else {
            append("## Foods in the photo\n$numbered")
            append("## Task\nFind each of these foods. Write one line for each:\nnumber | brand and flavour on the pack, or - | raw or cooked | grams\n")
        }
        append("grams is the weight of what the photo shows. A dinner plate is $plateCm cm wide.\n")
        if (printed.isNotEmpty()) append("## Text on the packs\n$asPrinted\n")
        append(if (named.isEmpty()) "## Example\nwhite rice | - | cooked | 180\ncola | Coca-Cola | - | 330\n" else "## Example\nFor 1. tomato soup, 2. toast:\n1 | Heinz Cream of Tomato | cooked | 300\n2 | - | cooked | 35\n")
        append("## Answer\n")
    }

    private companion object {
        const val MOST_PRINTED = 12
    }
}

/** Reads the lines that [PhotoQuestion.inShort] asks for. A line that broke off still says what it holds. */
object ShortPhotoReply {
    private val numberAtEnd = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:g|ml|grams)?\\s*$", RegexOption.IGNORE_CASE)
    private val numberAtStart = Regex("^\\D{0,3}(\\d+)")
    private val nothing = setOf("", "-", "–", "none", "unknown", "n/a")

    fun parse(reply: String, namedCount: Int): List<SeenFood> = reply.lines().mapNotNull { line ->
        val cells = line.trim().trim('|').split('|').map { it.trim(' ', '*', '`') }
        if (cells.size < 2 || cells.any { it.startsWith("---") }) null else if (namedCount > 0) named(cells, namedCount) else unnamed(cells)
    }

    private fun named(cells: List<String>, namedCount: Int): SeenFood? {
        val number = numberAtStart.find(cells[0])?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..namedCount } ?: return null
        return SeenFood(number = number, onPack = cells[1].orNull(), isCooked = cells.isCooked(), grams = cells.grams())
    }

    private fun unnamed(cells: List<String>): SeenFood? {
        val name = cells[0].trimStart('-', '•', ' ').orNull()?.takeIf { it.lowercase() != "name" } ?: return null
        return SeenFood(name, onPack = cells[1].orNull(), isCooked = cells.isCooked(), grams = cells.grams())
    }

    private fun List<String>.isCooked(): Boolean? = drop(2).firstNotNullOfOrNull { cell -> if ("raw" in cell.lowercase()) false else if ("cooked" in cell.lowercase()) true else null }

    private fun List<String>.grams(): Double? = drop(2).lastOrNull()?.let { numberAtEnd.find(it) }?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 }

    private fun String.orNull(): String? = takeIf { it.lowercase() !in nothing }
}

object DetailedPhotoReply {
    @Serializable
    private data class Reply(val items: List<Item> = emptyList())

    @Serializable
    private data class Item(
        val name: String,
        val number: Int = 0,
        @SerialName("on_pack") val onPack: String = "",
        val cooked: Boolean = true,
        @SerialName("grams_low") val gramsLow: Double,
        val grams: Double,
        @SerialName("grams_high") val gramsHigh: Double,
        @SerialName("kcal_per_100g") val kcal: Double,
        @SerialName("protein_per_100g") val protein: Double,
        @SerialName("carbs_per_100g") val carbs: Double,
        @SerialName("fat_per_100g") val fat: Double,
    ) {
        fun toSeenFoodOrNull(): SeenFood? {
            val weights = listOf(gramsLow, grams, gramsHigh).filter { it.isFinite() && it > 0 }.sorted()
            if (weights.isEmpty() || name.isBlank()) return null
            val isPossible = kcal in 0.0..900.0 && listOf(protein, carbs, fat).all { it in 0.0..100.0 }
            return SeenFood(
                name.trim(), number.takeIf { it > 0 }, onPack.trim().ifEmpty { null }, cooked,
                grams = grams.takeIf { it in weights } ?: weights[weights.size / 2], likelyGrams = weights.first()..weights.last(),
                per100 = if (isPossible) Nutrients(kcal, protein, carbs, fat) else null,
            )
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** @throws IllegalArgumentException when the reply holds no usable JSON. */
    fun parse(reply: String): List<SeenFood> {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        require(start in 0 until end) { "No JSON in reply" }
        return json.decodeFromString<Reply>(reply.substring(start, end + 1)).items.mapNotNull { it.toSeenFoodOrNull() }
    }
}
