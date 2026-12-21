package app.calcounter.data.remote

import app.calcounter.BuildConfig
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Live lookups for products that aren't in the shipped catalogue. */
class OpenFoodFacts(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Serializable
    private data class ProductReply(val product: Product? = null)

    @Serializable
    private data class SearchReply(val hits: List<Product> = emptyList())

    @Serializable
    private data class Product(
        val code: String = "",
        @SerialName("product_name") val name: String? = null,
        // A string from the product API, a list from the search API.
        val brands: JsonElement? = null,
        @SerialName("serving_size") val servingSize: String? = null,
        @SerialName("serving_quantity") val servingQuantity: JsonPrimitive? = null,
        @SerialName("product_quantity") val productQuantity: JsonPrimitive? = null,
        @SerialName("product_quantity_unit") val productQuantityUnit: String? = null,
        val nutriments: JsonObject = JsonObject(emptyMap()),
    )

    /** @return null when the product is unknown or its nutrition is incomplete. */
    suspend fun product(barcode: String): Food? {
        val url = "https://world.openfoodfacts.org/api/v2/product/$barcode.json".toHttpUrl().newBuilder()
            .addQueryParameter("fields", FIELDS).build()
        val body = get(url) ?: return null
        return json.decodeFromString<ProductReply>(body).product?.toFood()
    }

    suspend fun search(query: String): List<Food> {
        val url = "https://search.openfoodfacts.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("page_size", "40")
            .addQueryParameter("fields", FIELDS).build()
        val body = get(url) ?: return emptyList()
        return json.decodeFromString<SearchReply>(body).hits.mapNotNull { it.toFood() }.distinctBy { it.key }
    }

    private suspend fun get(url: HttpUrl): String? = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "CalCounter/${BuildConfig.VERSION_NAME} (Android)").build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> null
                !response.isSuccessful -> throw IOException("Open Food Facts replied ${response.code}")
                else -> response.body.string()
            }
        }
    }

    private fun Product.toFood(): Food? {
        fun value(key: String): Double? = (nutriments["${key}_100g"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it >= 0 }
        val productName = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (code.isEmpty()) return null
        val per100 = Nutrients(
            kcal = value("energy-kcal") ?: value("energy-kj")?.div(Nutrients.KJ_PER_KCAL) ?: value("energy")?.div(Nutrients.KJ_PER_KCAL) ?: return null,
            protein = value("proteins") ?: return null,
            carbs = value("carbohydrates") ?: return null,
            fat = value("fat") ?: return null,
            sugar = value("sugars"), saturates = value("saturated-fat"), fibre = value("fiber"), salt = value("salt"),
        )
        if (per100.kcal > 905) return null
        val brand = when (val b = brands) {
            is JsonPrimitive -> b.contentOrNull
            is JsonArray -> (b.firstOrNull() as? JsonPrimitive)?.contentOrNull
            else -> null
        }?.substringBefore(',')?.removePrefix("xx:")?.trim()?.replaceFirstChar(Char::uppercase)?.takeIf { it.isNotEmpty() }
        val food = Food(
            key = "off:$code", name = productName, brand = brand, barcode = code,
            isLiquid = productQuantityUnit.equals("ml", ignoreCase = true),
            states = listOf(FoodState(null, StateKind.AsEaten, per100, provenance = Provenance.Label)),
            servingGrams = servingQuantity?.contentOrNull?.toDoubleOrNull()?.takeIf { it in 0.5..1500.0 },
            servingLabel = servingSize?.take(40),
            packGrams = productQuantity?.contentOrNull?.toDoubleOrNull()?.takeIf { it in 1.0..20000.0 },
        )
        return CookingRules.withCookedState(food)
    }

    private companion object {
        const val FIELDS = "code,product_name,brands,serving_size,serving_quantity,product_quantity,product_quantity_unit,nutriments"
    }
}
