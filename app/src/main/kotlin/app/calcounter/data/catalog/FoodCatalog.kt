package app.calcounter.data.catalog

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Piece
import app.calcounter.domain.Provenance
import app.calcounter.domain.SearchText
import app.calcounter.domain.SpellingCorrector
import app.calcounter.domain.StateKind
import app.calcounter.domain.Synonyms
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * A catalogue food together with its search prior.
 *
 * @property kindOf the key of the everyday food that this is just another brand or variety of, if it is.
 */
data class CatalogHit(val food: Food, val prior: Double, val kindOf: String? = null)

/**
 * @property corrected the words that were really searched for, when the ones given look misspelt.
 * @property isPartial true when no food has every word, so these have only some of them.
 */
data class CatalogSearch(val hits: List<CatalogHit>, val corrected: List<String>?, val isPartial: Boolean = false)

/**
 * The read-only food database shipped with the app: UK staples and products, searchable offline.
 *
 * All access goes through one connection on a single-threaded dispatcher. Queries take a few milliseconds, so
 * queueing is cheaper than managing a pool.
 */
class FoodCatalog(private val openFile: () -> File) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)

    private val connection: SQLiteConnection by lazy {
        BundledSQLiteDriver().open(openFile().path, SQLITE_OPEN_READONLY)
    }

    private val corrector: SpellingCorrector by lazy {
        SpellingCorrector(connection.query("SELECT text, uses FROM word") { it.getText(0) to it.getLong(1).toInt() })
    }

    /** Opens the file and loads the vocabulary so the first search is as fast as the rest. */
    suspend fun warmUp() = withContext(dispatcher) {
        corrector.correct("warmup")
        Unit
    }

    suspend fun search(words: List<String>, limit: Int = 200): CatalogSearch = withContext(dispatcher) {
        if (words.isEmpty()) return@withContext CatalogSearch(emptyList(), null)
        val direct = match(words, limit)
        if (direct.isNotEmpty()) {
            val respelt = words.map { corrector.correctRare(it) ?: it }
            val hits = if (respelt == words) emptyList() else match(respelt, limit)
            return@withContext if (hits.isEmpty()) CatalogSearch(direct, null) else CatalogSearch(hits + direct, respelt)
        }

        ensureActive()
        val corrected = words.map { word -> if (hasPrefix(word)) word else corrector.correct(word) ?: word }
        if (corrected != words) {
            val hits = match(corrected, limit)
            if (hits.isNotEmpty()) return@withContext CatalogSearch(hits, corrected)
        }
        // Nothing holds every word: fall back to foods that hold the most telling ones.
        CatalogSearch(if (words.size > 1) matchAny(corrected, limit / 4) else emptyList(), null, isPartial = true)
    }

    suspend fun byBarcode(codes: List<String>): Food? = withContext(dispatcher) {
        codes.firstNotNullOfOrNull { code ->
            select("source = $SOURCE_PRODUCT AND code = ?", 1) { bindText(1, code) }.firstOrNull()?.food
        }
    }

    /** @param key as in [Food.key]; keys from other sources return null. */
    suspend fun get(key: String): Food? = withContext(dispatcher) {
        val source = when {
            key.startsWith(STAPLE) -> SOURCE_STAPLE
            key.startsWith(PRODUCT) -> SOURCE_PRODUCT
            else -> return@withContext null
        }
        select("source = $source AND is_primary = 1 AND code = ?", 1) { bindText(1, key.substringAfter(':')) }
            .firstOrNull()?.food
    }

    /** The brands and varieties of an everyday food, best known first. */
    suspend fun kindsOf(staple: Food, limit: Int): List<Food> = withContext(dispatcher) {
        select("kind.staple_id = (SELECT id FROM food WHERE source = $SOURCE_STAPLE AND is_primary = 1 AND code = ?) ORDER BY rank DESC", limit) {
            bindText(1, staple.key.removePrefix(STAPLE))
        }.map { it.food }
    }

    private fun match(words: List<String>, limit: Int): List<CatalogHit> =
        ftsSelect(words.joinToString(" AND ", transform = ::anySpelling), words, limit)

    /** "Yoghurt" also finds yogurt. */
    private fun anySpelling(word: String): String {
        val spellings = Synonyms.of(word)
        return if (spellings.size == 1) "\"$word\"*" else spellings.joinToString(" OR ", "(", ")") { "\"$it\"*" }
    }

    private fun matchAny(words: List<String>, limit: Int): List<CatalogHit> =
        ftsSelect(words.filter { it.length > 2 }.joinToString(" OR ") { "\"$it\"*" }, words, limit)

    /** Orders by popularity but keeps names about as long as the query, so exact matches always survive the limit. */
    private fun ftsSelect(match: String, words: List<String>, limit: Int): List<CatalogHit> {
        if (match.isEmpty()) return emptyList()
        val length = words.sumOf { it.length + 1 }
        return select(
            "id IN (SELECT rowid FROM food_search WHERE food_search MATCH ?) " +
                "ORDER BY rank - MIN(ABS(length(name) - $length), ABS(length(name) + length(ifnull(brand, '')) - $length)) / 40.0 DESC",
            limit,
        ) { bindText(1, match) }
    }

    private fun hasPrefix(word: String): Boolean =
        connection.query("SELECT 1 FROM food_search WHERE food_search MATCH ? LIMIT 1", { bindText(1, "\"$word\"*") }) { true }
            .isNotEmpty()

    private fun select(where: String, limit: Int, bind: SQLiteStatement.() -> Unit): List<CatalogHit> {
        val rows = connection.query("SELECT $COLUMNS FROM $FOODS WHERE $where LIMIT $limit", bind, ::readRow)
        val groups = rows.filter { it.source == SOURCE_STAPLE }.map { it.groupId }
        val variants = if (groups.isEmpty()) emptyMap() else connection.query(
            "SELECT $COLUMNS FROM $FOODS WHERE is_primary = 0 AND group_id IN (${groups.joinToString(",")}) ORDER BY id",
            {}, ::readRow,
        ).groupBy { it.groupId }
        return rows.map { row -> CatalogHit(row.toFood(variants[row.groupId].orEmpty()), row.prior, row.kindOf) }
    }

    private class Row(
        val groupId: Long, val source: Long, val code: String, val name: String, val brand: String?,
        val state: FoodState, val category: String, val isLiquid: Boolean,
        val servingGrams: Double?, val servingLabel: String?, val packGrams: Double?, val pieces: String?, val prior: Double,
        val kindOf: String?, val kindsKcal: ClosedFloatingPointRange<Double>?,
    ) {
        fun toFood(variants: List<Row>): Food {
            val isProduct = source == SOURCE_PRODUCT
            val food = Food(
                key = (if (isProduct) PRODUCT else STAPLE) + code,
                name = name, brand = brand, barcode = code.takeIf { isProduct }, category = category, isLiquid = isLiquid,
                states = listOf(state) + variants.map { it.state },
                pieces = pieces?.split(';').orEmpty().mapNotNull { piece ->
                    piece.substringAfterLast('=').toDoubleOrNull()?.let { Piece(piece.substringBeforeLast('='), it) }
                },
                servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams,
            )
            return CookingRules.withCookedState(if (kindsKcal == null) food else food.asHighKind(kindsKcal))
        }
    }

    private fun readRow(s: SQLiteStatement) = Row(
        groupId = s.getLong(0),
        source = s.getLong(1),
        code = s.getText(2),
        name = s.getText(3),
        brand = s.textOrNull(4),
        state = FoodState(
            label = s.textOrNull(6),
            kind = StateKind.entries[s.getLong(5).toInt()],
            yieldFactor = s.doubleOrNull(7),
            per100 = Nutrients(
                kcal = s.getDouble(10), protein = s.getDouble(11), carbs = s.getDouble(12), fat = s.getDouble(13),
                sugar = s.doubleOrNull(14), saturates = s.doubleOrNull(15), fibre = s.doubleOrNull(16), salt = s.doubleOrNull(17),
            ),
            provenance = if (s.getLong(1) == SOURCE_STAPLE) Provenance.Measured else Provenance.Label,
        ),
        category = s.getText(8),
        isLiquid = s.getLong(9) != 0L,
        servingGrams = s.doubleOrNull(18),
        servingLabel = s.textOrNull(19),
        packGrams = s.doubleOrNull(20),
        pieces = s.textOrNull(21),
        prior = s.getDouble(22),
        kindOf = s.textOrNull(23)?.let { STAPLE + it },
        kindsKcal = s.doubleOrNull(24)?.rangeTo(s.getDouble(25)),
    )

    companion object {
        const val STAPLE = "cofid:"
        const val PRODUCT = "off:"
        private const val SOURCE_STAPLE = 0L
        private const val SOURCE_PRODUCT = 1L
        private const val COLUMNS = "group_id, source, code, name, brand, state_kind, state_label, yield_factor, category, " +
            "is_liquid, kcal, protein, carbs, fat, sugar, saturates, fibre, salt, serving_g, serving_label, pack_g, pieces, rank, " +
            "(SELECT staple.code FROM food AS staple WHERE staple.id = kind.staple_id), low, high"
        private const val FOODS = "food LEFT JOIN kind ON kind.food_id = food.id LEFT JOIN spread ON spread.staple_id = food.group_id"
        private const val ASSET = "foods.db"

        fun fromAssets(context: Context, versionCode: Int) = FoodCatalog { unpack(context, versionCode) }

        /** SQLite needs a real file, so the asset is copied once per app version. */
        private fun unpack(context: Context, versionCode: Int): File {
            val folder = File(context.noBackupFilesDir, "catalog").apply { mkdirs() }
            val target = File(folder, "foods-$versionCode.db")
            if (!target.exists()) {
                folder.listFiles()?.forEach { it.delete() }
                val partial = File(folder, "foods.partial")
                context.assets.open(ASSET).use { input -> partial.outputStream().use { input.copyTo(it, 1 shl 18) } }
                check(partial.renameTo(target)) { "Could not install the food catalogue" }
            }
            return target
        }
    }
}

private fun <T> SQLiteConnection.query(sql: String, bind: SQLiteStatement.() -> Unit = {}, read: (SQLiteStatement) -> T): List<T> {
    val statement = prepare(sql)
    try {
        statement.bind()
        return buildList { while (statement.step()) add(read(statement)) }
    } finally {
        statement.close()
    }
}

private fun SQLiteStatement.textOrNull(index: Int) = if (isNull(index)) null else getText(index)
private fun SQLiteStatement.doubleOrNull(index: Int) = if (isNull(index)) null else getDouble(index)
