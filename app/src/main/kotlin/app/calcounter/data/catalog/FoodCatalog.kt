package app.calcounter.data.catalog

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.KnownPieces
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

/** @property stapleKey the everyday food that this is just another brand or variety of, if it is. */
data class CatalogHit(val food: Food, val likelihood: Double, val stapleKey: String? = null)

/** @property corrected the words that were really searched for, when the ones given look misspelt. */
data class CatalogSearch(val hits: List<CatalogHit>, val corrected: List<String>?, val hasOnlyNearMatches: Boolean = false)

/** The foods shipped with the app. Queries take a few milliseconds, so one connection and a queue are cheaper than a pool. */
class FoodCatalog(private val openFile: () -> File) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)

    private val connection: SQLiteConnection by lazy {
        BundledSQLiteDriver().open(openFile().path, SQLITE_OPEN_READONLY)
    }

    private val corrector: SpellingCorrector by lazy {
        val rightlySpelt = connection.query("SELECT name FROM food WHERE source != $SOURCE_PRODUCT") { it.getText(0) } + knownBrands()
        SpellingCorrector(connection.query("SELECT text, uses FROM word") { it.getText(0) to it.getLong(1).toInt() }, trusted = rightlySpelt.flatMap(SearchText::words).toSet())
    }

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
        withOtherSpaces(words, limit)?.let { return@withContext it }
        val corrected = words.map { word -> (if (hasPrefix(word)) corrector.correctRare(word) else corrector.correct(word)) ?: word }
        if (corrected != words) {
            val hits = match(corrected, limit)
            if (hits.isNotEmpty()) return@withContext CatalogSearch(hits, corrected)
        }
        CatalogSearch(if (words.size > 1) matchAny(corrected, limit / 4) else emptyList(), null, hasOnlyNearMatches = true)
    }

    suspend fun byBarcode(codes: List<String>): Food? = withContext(dispatcher) {
        codes.firstNotNullOfOrNull { code ->
            select("source = $SOURCE_PRODUCT AND code = ?", 1) { bindText(1, code) }.firstOrNull()?.food
        }
    }

    suspend fun get(key: String): Food? = withContext(dispatcher) {
        val source = when {
            key.startsWith(STAPLE) -> SOURCE_STAPLE
            key.startsWith(PRODUCT) -> SOURCE_PRODUCT
            key.startsWith(Food.MENU) -> SOURCE_MENU
            else -> return@withContext null
        }
        select("source = $source AND is_primary = 1 AND code = ?", 1) { bindText(1, key.substringAfter(':')) }
            .firstOrNull()?.food
    }

    suspend fun brands(): List<String> = withContext(dispatcher) { knownBrands() }

    /** Makers of one or two products are mostly misspelt ones. */
    private fun knownBrands(): List<String> =
        connection.query("SELECT brand FROM food WHERE brand IS NOT NULL GROUP BY lower(brand) HAVING count(*) > 2") { it.getText(0) }

    suspend fun kindsBestKnownFirst(staple: Food, limit: Int): List<Food> = withContext(dispatcher) {
        select("kind.staple_id = (SELECT id FROM food WHERE source = $SOURCE_STAPLE AND is_primary = 1 AND code = ?) ORDER BY rank DESC", limit) {
            bindText(1, staple.key.removePrefix(STAPLE))
        }.map { it.food }
    }

    private fun match(words: List<String>, limit: Int): List<CatalogHit> =
        ftsSelect(words.joinToString(" AND ", transform = ::anySpelling), words, limit)

    private fun anySpelling(word: String): String {
        val spellings = Synonyms.of(word)
        return if (spellings.size == 1) "\"$word\"*" else spellings.joinToString(" OR ", "(", ")") { "\"$it\"*" }
    }

    private fun matchAny(words: List<String>, limit: Int): List<CatalogHit> =
        ftsSelect(words.filter { it.length > 2 }.joinToString(" OR ") { "\"$it\"*" }, words, limit)

    /** Popular foods come first, but so do names about as long as the query, so that exact matches survive the limit. */
    private fun ftsSelect(match: String, words: List<String>, limit: Int): List<CatalogHit> {
        if (match.isEmpty()) return emptyList()
        val queryLength = words.sumOf { it.length + 1 }
        val matching = "SELECT rowid FROM food_search WHERE food_search MATCH ?1"
        val worthComparing = if (words.sumOf { it.length } > MOST_LETTERS_THAT_SAY_LITTLE) matching else "SELECT rowid FROM ($matching LIMIT $BEST_KNOWN) UNION ALL $matching AND rowid >= $firstFromMenus"
        val closeness = "rank - $LESS_PER_LETTER * MIN(ABS(letters - $queryLength), ABS(letters_with_brand - $queryLength))"
        val closest = "SELECT food_id, $closeness AS closeness FROM search_order WHERE food_id IN ($worthComparing) ORDER BY closeness DESC, food_id LIMIT $limit"
        return readFoods("($closest) AS closest JOIN $FOODS WHERE food.id = closest.food_id ORDER BY closeness DESC, food.id") { bindText(1, match) }
    }

    /** Before these come everyday foods and then products, each best known first. */
    private val firstFromMenus: Long by lazy { connection.query("SELECT min(id) FROM food WHERE source = $SOURCE_MENU") { it.getLong(0) }.single() }

    /** "Hobnobs" for "hob nobs", and "mini cheddars" for "minicheddars". */
    private fun withOtherSpaces(words: List<String>, limit: Int): CatalogSearch? {
        for (index in 0 until words.lastIndex) {
            if (!words[index].last().isLetter() || !words[index + 1].first().isLetter()) continue
            val joined = words.take(index) + (words[index] + words[index + 1]) + words.drop(index + 2)
            match(joined, limit).takeIf { it.isNotEmpty() }?.let { return CatalogSearch(it, joined) }
        }
        for ((index, word) in words.withIndex()) {
            if (hasPrefix(word)) continue
            for (parts in corrector.splitInTwo(word)) {
                val split = words.take(index) + parts + words.drop(index + 1)
                match(split, limit).filter { word in it.food.lettersOfName }.takeIf { it.isNotEmpty() }?.let { return CatalogSearch(it, split) }
            }
        }
        return null
    }

    private val Food.lettersOfName: String get() = SearchText.words("$name ${brand.orEmpty()}").joinToString("")

    private fun hasPrefix(word: String): Boolean =
        connection.query("SELECT 1 FROM food_search WHERE food_search MATCH ? LIMIT 1", { bindText(1, "\"$word\"*") }) { true }
            .isNotEmpty()

    private fun select(where: String, limit: Int, bind: SQLiteStatement.() -> Unit): List<CatalogHit> = readFoods("$FOODS WHERE $where LIMIT $limit", bind)

    private fun readFoods(from: String, bind: SQLiteStatement.() -> Unit): List<CatalogHit> {
        val rows = connection.query("SELECT $COLUMNS FROM $from", bind, ::readRow)
        val groups = rows.filter { it.source == SOURCE_STAPLE }.map { it.groupId }
        val variants = if (groups.isEmpty()) emptyMap() else connection.query(
            "SELECT $COLUMNS FROM $FOODS WHERE is_primary = 0 AND group_id IN (${groups.joinToString(",")}) ORDER BY id",
            {}, ::readRow,
        ).groupBy { it.groupId }
        return rows.map { row -> CatalogHit(row.toFood(variants[row.groupId].orEmpty()), row.likelihood, row.stapleKey) }
    }

    private class Row(
        val groupId: Long, val source: Long, val code: String, val name: String, val brand: String?,
        val state: FoodState, val category: String, val isLiquid: Boolean,
        val servingGrams: Double?, val servingLabel: String?, val packGrams: Double?, val pieces: String?, val likelihood: Double,
        val stapleKey: String?, val kcalOfLightAndRichKinds: ClosedFloatingPointRange<Double>?, val kcalOfMostOthers: Double?,
    ) {
        fun toFood(variants: List<Row>): Food {
            val key = when (source) { SOURCE_STAPLE -> STAPLE; SOURCE_MENU -> Food.MENU; else -> PRODUCT } + code
            val food = Food(
                key = key,
                name = name, brand = brand, barcode = code.takeIf { source == SOURCE_PRODUCT }, category = category, isLiquid = isLiquid,
                states = listOf(state) + variants.map { it.state },
                pieces = pieces.orEmpty().split(';').mapNotNull { piece ->
                    piece.substringAfterLast('=').toDoubleOrNull()?.let { Piece(piece.substringBeforeLast('='), it) }
                } + KnownPieces.of(key),
                servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams,
                isWeightKnown = source != SOURCE_MENU || servingGrams != null, kcalOfMostOthers = kcalOfMostOthers,
            )
            return CookingRules.withCookedState(if (kcalOfLightAndRichKinds == null) food else food.withEnergyOfRichKinds(kcalOfLightAndRichKinds))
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
            provenance = when (s.getLong(1)) {
                SOURCE_STAPLE -> if (s.getLong(26) != 0L) Provenance.TypicalRecipe else Provenance.Measured
                SOURCE_MENU -> Provenance.Menu
                else -> Provenance.Label
            },
        ),
        category = s.getText(8),
        isLiquid = s.getLong(9) != 0L,
        servingGrams = s.doubleOrNull(18),
        servingLabel = s.textOrNull(19),
        packGrams = s.doubleOrNull(20),
        pieces = s.textOrNull(21),
        likelihood = s.getDouble(22),
        stapleKey = s.textOrNull(23)?.let { STAPLE + it },
        kcalOfLightAndRichKinds = s.doubleOrNull(24)?.rangeTo(s.getDouble(25)),
        kcalOfMostOthers = s.doubleOrNull(27),
    )

    companion object {
        const val STAPLE = "cofid:"
        const val PRODUCT = "off:"
        private const val SOURCE_STAPLE = 0L
        private const val SOURCE_PRODUCT = 1L
        private const val SOURCE_MENU = 2L
        private const val MOST_LETTERS_THAT_SAY_LITTLE = 2
        private const val BEST_KNOWN = 5000
        private const val LESS_PER_LETTER = 25
        private const val COLUMNS = "group_id, source, code, name, brand, state_kind, state_label, yield_factor, category, " +
            "is_liquid, kcal, protein, carbs, fat, sugar, saturates, fibre, salt, serving_g, serving_label, pack_g, pieces, rank, " +
            "(SELECT staple.code FROM food AS staple WHERE staple.id = kind.staple_id), low, high, is_worked_out, usual_kcal"
        private const val FOODS = "food LEFT JOIN kind ON kind.food_id = food.id LEFT JOIN spread ON spread.staple_id = food.group_id LEFT JOIN doubt ON doubt.food_id = food.id"
        private const val ASSET = "foods.db"

        fun fromAssets(context: Context, versionCode: Int) = FoodCatalog { unpack(context, versionCode) }

        /** SQLite needs a real file. */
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
