package app.calcounter.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

data class DayTotal(val date: Long, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double)

data class FoodUse(val foodKey: String, val times: Int)

/** The part of an entry that says what was eaten together. */
data class EatenItem(val date: Long, val mealId: Long, val foodKey: String, val name: String, val cooking: CookingRecord?)

@Dao
interface DiaryDao {
    @Query("SELECT * FROM diary_entry WHERE date = :date ORDER BY loggedAt, id")
    fun observeDay(date: Long): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM diary_entry WHERE date = :date ORDER BY loggedAt, id")
    suspend fun day(date: Long): List<DiaryEntryEntity>

    @Query("SELECT * FROM diary_entry WHERE id = :id")
    suspend fun entry(id: Long): DiaryEntryEntity?

    @Query("SELECT * FROM diary_entry WHERE foodKey = :foodKey ORDER BY loggedAt DESC LIMIT 1")
    suspend fun lastUse(foodKey: String): DiaryEntryEntity?

    /**
     * The latest entry for each food and state, ordered by how often and how recently it was eaten, with foods usually
     * eaten in this meal first. SQLite takes the other columns from the row that holds MAX(loggedAt).
     */
    @Query(
        """
        SELECT *, MAX(loggedAt) AS latest FROM diary_entry
        WHERE loggedAt > :now - 7776000000
        GROUP BY foodKey, stateLabel
        ORDER BY (SUM(mealId = :mealId) * 3.0 + COUNT(*)) / (2.0 + (:now - MAX(loggedAt)) / 86400000.0) DESC
        LIMIT :limit
        """,
    )
    @androidx.room.RewriteQueriesToDropUnusedColumns
    fun observeUsual(mealId: Long, now: Long, limit: Int): Flow<List<DiaryEntryEntity>>

    @Query("SELECT foodKey, COUNT(*) AS times FROM diary_entry GROUP BY foodKey")
    suspend fun useCounts(): List<FoodUse>

    @Query(
        """
        SELECT date, SUM(kcal) AS kcal, SUM(protein) AS protein, SUM(carbs) AS carbs, SUM(fat) AS fat
        FROM diary_entry WHERE date BETWEEN :from AND :to GROUP BY date ORDER BY date
        """,
    )
    fun observeTotals(from: Long, to: Long): Flow<List<DayTotal>>

    @Query("SELECT date, mealId, foodKey, name, cooking FROM diary_entry WHERE date >= :from ORDER BY date, mealId, loggedAt, id")
    suspend fun eatenSince(from: Long): List<EatenItem>

    @Query("SELECT * FROM diary_entry WHERE cooking IS NOT NULL ORDER BY loggedAt DESC LIMIT :limit")
    suspend fun lastCooked(limit: Int): List<DiaryEntryEntity>

    @Query("SELECT * FROM diary_entry WHERE mealId = :mealId AND date >= :from AND date < :before ORDER BY date DESC, loggedAt, id")
    suspend fun pastMeals(mealId: Long, from: Long, before: Long): List<DiaryEntryEntity>

    @Query("SELECT DISTINCT date FROM diary_entry WHERE date >= :from")
    suspend fun loggedDates(from: Long): List<Long>

    @Insert
    suspend fun insert(entry: DiaryEntryEntity): Long

    @Insert
    suspend fun insertAll(entries: List<DiaryEntryEntity>): List<Long>

    @Update
    suspend fun update(entry: DiaryEntryEntity)

    @Update
    suspend fun updateAll(entries: List<DiaryEntryEntity>)

    @Query("DELETE FROM diary_entry WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM diary_entry WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<Long>)

    @Query("UPDATE diary_entry SET mealId = :to WHERE mealId = :from")
    suspend fun moveMeal(from: Long, to: Long)

    @Query("SELECT DISTINCT date FROM diary_entry WHERE mealId = :mealId")
    suspend fun datesOfMeal(mealId: Long): List<Long>
}

@Dao
interface MealSlotDao {
    @Query("SELECT * FROM meal_slot ORDER BY minuteOfDay, id")
    fun observe(): Flow<List<MealSlotEntity>>

    @Query("SELECT * FROM meal_slot ORDER BY minuteOfDay, id")
    suspend fun all(): List<MealSlotEntity>

    @Upsert
    suspend fun upsert(slot: MealSlotEntity)

    @Query("DELETE FROM meal_slot WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM own_food")
    suspend fun allOwn(): List<OwnFoodEntity>

    @Query("SELECT * FROM own_food WHERE `key` LIKE 'own:%' ORDER BY name COLLATE NOCASE")
    fun observeOwn(): Flow<List<OwnFoodEntity>>

    @Query("SELECT * FROM own_food WHERE `key` = :key")
    suspend fun own(key: String): OwnFoodEntity?

    @Query("SELECT * FROM own_food WHERE barcode IN (:codes) ORDER BY `key` LIKE 'own:%' DESC, updatedAt DESC LIMIT 1")
    suspend fun byBarcode(codes: List<String>): OwnFoodEntity?

    @Upsert
    suspend fun upsert(food: OwnFoodEntity)

    @Query("DELETE FROM own_food WHERE `key` = :key")
    suspend fun deleteOwn(key: String)

    @Query("SELECT * FROM calibration WHERE foodKey = :foodKey")
    suspend fun calibrations(foodKey: String): List<CalibrationEntity>

    @Query("SELECT * FROM calibration WHERE foodKey = :foodKey")
    fun observeCalibrations(foodKey: String): Flow<List<CalibrationEntity>>

    @Upsert
    suspend fun upsert(calibration: CalibrationEntity)

    @Query("DELETE FROM calibration WHERE foodKey = :foodKey AND measureId = :measureId")
    suspend fun deleteCalibration(foodKey: String, measureId: String)

    @Query("SELECT * FROM favourite ORDER BY addedAt DESC")
    fun observeFavourites(): Flow<List<FavouriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favourite: FavouriteEntity)

    @Query("DELETE FROM favourite WHERE foodKey = :foodKey")
    suspend fun deleteFavourite(foodKey: String)
}

@Dao
interface SavedMealDao {
    @Query("SELECT * FROM saved_meal ORDER BY name COLLATE NOCASE")
    fun observe(): Flow<List<SavedMealEntity>>

    @Query("SELECT * FROM saved_meal_item ORDER BY mealId, position")
    fun observeItems(): Flow<List<SavedMealItemEntity>>

    @Query("SELECT * FROM saved_meal")
    suspend fun all(): List<SavedMealEntity>

    @Query("SELECT * FROM saved_meal WHERE id = :id")
    suspend fun meal(id: Long): SavedMealEntity?

    @Query("SELECT * FROM saved_meal_item WHERE mealId = :mealId ORDER BY position")
    suspend fun items(mealId: Long): List<SavedMealItemEntity>

    @Insert
    suspend fun insert(meal: SavedMealEntity): Long

    @Update
    suspend fun update(meal: SavedMealEntity)

    @Insert
    suspend fun insertItems(items: List<SavedMealItemEntity>)

    @Query("DELETE FROM saved_meal_item WHERE mealId = :mealId")
    suspend fun deleteItems(mealId: Long)

    @Query("DELETE FROM saved_meal WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    @Transaction
    suspend fun save(meal: SavedMealEntity, items: List<SavedMealItemEntity>): Long {
        val id = if (meal.id == 0L) insert(meal) else meal.id.also { update(meal) }
        deleteItems(id)
        insertItems(items.mapIndexed { index, item -> item.copy(id = 0, mealId = id, position = index) })
        return id
    }

    @Transaction
    suspend fun remove(id: Long) {
        deleteItems(id)
        deleteMeal(id)
    }
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_pending ORDER BY date")
    suspend fun pending(): List<HealthPendingEntity>

    @Upsert
    suspend fun mark(dates: List<HealthPendingEntity>)

    /** Leaves the row in place if the day changed again while it was being written. */
    @Query("DELETE FROM health_pending WHERE date = :date AND changedAt = :changedAt")
    suspend fun clear(date: Long, changedAt: Long)
}

@Dao
interface SuggestionDao {
    @Query("SELECT * FROM suggestion WHERE `trigger` = :trigger")
    suspend fun after(trigger: String): List<SuggestionEntity>

    @Upsert
    suspend fun upsert(rows: List<SuggestionEntity>)

    @Transaction
    suspend fun record(trigger: String, shown: List<String>, taken: String) {
        val known = after(trigger).associateBy { it.candidate }
        upsert(
            shown.map { key ->
                val before = known[key] ?: SuggestionEntity(trigger, key, 0, 0)
                before.copy(shown = before.shown + 1, taken = before.taken + if (key == taken) 1 else 0)
            },
        )
    }
}

/** Whole-table access for backup and restore. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM meal_slot") suspend fun mealSlots(): List<MealSlotEntity>
    @Query("SELECT * FROM diary_entry") suspend fun diary(): List<DiaryEntryEntity>
    @Query("SELECT * FROM own_food") suspend fun ownFoods(): List<OwnFoodEntity>
    @Query("SELECT * FROM calibration") suspend fun calibrations(): List<CalibrationEntity>
    @Query("SELECT * FROM favourite") suspend fun favourites(): List<FavouriteEntity>
    @Query("SELECT * FROM saved_meal") suspend fun savedMeals(): List<SavedMealEntity>
    @Query("SELECT * FROM saved_meal_item") suspend fun savedMealItems(): List<SavedMealItemEntity>
    @Query("SELECT * FROM suggestion") suspend fun suggestions(): List<SuggestionEntity>

    @Query("DELETE FROM meal_slot") suspend fun clearMealSlots()
    @Query("DELETE FROM diary_entry") suspend fun clearDiary()
    @Query("DELETE FROM own_food") suspend fun clearOwnFoods()
    @Query("DELETE FROM calibration") suspend fun clearCalibrations()
    @Query("DELETE FROM favourite") suspend fun clearFavourites()
    @Query("DELETE FROM saved_meal") suspend fun clearSavedMeals()
    @Query("DELETE FROM saved_meal_item") suspend fun clearSavedMealItems()
    @Query("DELETE FROM suggestion") suspend fun clearSuggestions()

    @Insert suspend fun insertMealSlots(rows: List<MealSlotEntity>)
    @Insert suspend fun insertDiary(rows: List<DiaryEntryEntity>)
    @Insert suspend fun insertOwnFoods(rows: List<OwnFoodEntity>)
    @Insert suspend fun insertCalibrations(rows: List<CalibrationEntity>)
    @Insert suspend fun insertFavourites(rows: List<FavouriteEntity>)
    @Insert suspend fun insertSavedMeals(rows: List<SavedMealEntity>)
    @Insert suspend fun insertSavedMealItems(rows: List<SavedMealItemEntity>)
    @Insert suspend fun insertSuggestions(rows: List<SuggestionEntity>)

    @Transaction
    suspend fun replaceAll(
        mealSlots: List<MealSlotEntity>,
        diary: List<DiaryEntryEntity>,
        ownFoods: List<OwnFoodEntity>,
        calibrations: List<CalibrationEntity>,
        favourites: List<FavouriteEntity>,
        savedMeals: List<SavedMealEntity>,
        savedMealItems: List<SavedMealItemEntity>,
        suggestions: List<SuggestionEntity>,
    ) {
        clearMealSlots(); insertMealSlots(mealSlots)
        clearDiary(); insertDiary(diary)
        clearOwnFoods(); insertOwnFoods(ownFoods)
        clearCalibrations(); insertCalibrations(calibrations)
        clearFavourites(); insertFavourites(favourites)
        clearSavedMeals(); insertSavedMeals(savedMeals)
        clearSavedMealItems(); insertSavedMealItems(savedMealItems)
        clearSuggestions(); insertSuggestions(suggestions)
    }
}

@Database(
    entities = [
        MealSlotEntity::class, DiaryEntryEntity::class, OwnFoodEntity::class, CalibrationEntity::class,
        FavouriteEntity::class, SavedMealEntity::class, SavedMealItemEntity::class, HealthPendingEntity::class, SuggestionEntity::class,
    ],
    version = 1,
)
@TypeConverters(CookingConverter::class)
abstract class DiaryDatabase : RoomDatabase() {
    abstract fun diary(): DiaryDao
    abstract fun mealSlots(): MealSlotDao
    abstract fun foods(): FoodDao
    abstract fun savedMeals(): SavedMealDao
    abstract fun health(): HealthDao
    abstract fun suggestions(): SuggestionDao
    abstract fun backup(): BackupDao

    companion object {
        /** @param name null keeps the database in memory, for tests. */
        fun create(context: Context, name: String? = "diary.db", driver: SQLiteDriver = BundledSQLiteDriver()): DiaryDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, DiaryDatabase::class.java)
            } else {
                Room.databaseBuilder(context, DiaryDatabase::class.java, name)
            }
            return builder.setDriver(driver)
                .setQueryCoroutineContext(Dispatchers.IO)
                .addCallback(DefaultMeals)
                .build()
        }
    }

    private object DefaultMeals : Callback() {
        override fun onCreate(connection: SQLiteConnection) {
            listOf(
                "('Breakfast', 'Breakfast', 480)",
                "('Lunch', 'Lunch', 765)",
                "('Dinner', 'Dinner', 1110)",
                "('Snacks', 'Snack', 930)",
            ).forEach { connection.execSQL("INSERT INTO meal_slot(name, kind, minuteOfDay) VALUES $it") }
        }
    }
}
