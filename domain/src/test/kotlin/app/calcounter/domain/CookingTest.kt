package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CookingTest {
    private val nutrients = Nutrients(106.0, 24.0, 0.0, 1.1)
    private val raw = FoodState("Raw", StateKind.Uncooked, nutrients, 1.0)
    private val grilled = FoodState("Grilled", StateKind.Cooked, nutrients, 0.75)
    private val asEaten = FoodState(null, StateKind.AsEaten, nutrients)

    private fun food(name: String, category: String = "X", vararg states: FoodState = arrayOf(asEaten), liquid: Boolean = false, key: String = "off:1") =
        Food(key = key, name = name, category = category, isLiquid = liquid, states = states.toList())

    private val pantry = listOf(
        "olive-oil" to Nutrients(899.0, 0.0, 0.0, 99.9), "rapeseed-oil" to Nutrients(899.0, 0.0, 0.0, 99.9), "sunflower-oil" to Nutrients(899.0, 0.0, 0.0, 99.9),
        "butter" to Nutrients(745.0, 0.6, 0.6, 82.2, salt = 1.5), "salt" to Nutrients(0.0, 0.0, 0.0, 0.0, salt = 98.25), "black-pepper" to Nutrients(251.0, 10.4, 38.7, 3.3),
    ).associate { (slug, per100) -> "cofid:$slug" to Food("cofid:$slug", slug, states = listOf(FoodState(null, StateKind.AsEaten, per100))) }

    private fun plan(method: CookingMethod, grams: Double, type: CookedAs = CookedAs.Poultry, state: FoodState = raw, past: List<CookingPlan> = emptyList()) =
        CookingGuide.plan(type, method, state, CookingGuide.uncookedGrams(state, grams), past, pantry)

    private fun suggest(role: AdditionRole, method: CookingMethod, grams: Double, type: CookedAs = CookedAs.Poultry, state: FoodState = raw) =
        plan(method, grams, type, state).let { it.at(it.rawGrams).find(role)?.grams } ?: 0.0

    @Test
    fun `a chicken breast in a steel pan`() {
        assertEquals(6.0, suggest(AdditionRole.Fat, CookingMethod.StainlessSteel, 150.0))
        assertEquals(0.8, suggest(AdditionRole.Salt, CookingMethod.StainlessSteel, 150.0))
        assertEquals(0.2, suggest(AdditionRole.Pepper, CookingMethod.StainlessSteel, 150.0))
        assertEquals(3.0, suggest(AdditionRole.Fat, CookingMethod.NonStick, 150.0))
    }

    @Test
    fun `oil that coats a pan grows more slowly than oil that soaks in`() {
        assertTrue(suggest(AdditionRole.Fat, CookingMethod.StainlessSteel, 300.0) < 12.0)
        assertEquals(24.0, suggest(AdditionRole.Fat, CookingMethod.DeepFry, 300.0))
    }

    @Test
    fun `a cooked weight is judged by what it weighed raw`() {
        assertEquals(suggest(AdditionRole.Salt, CookingMethod.Grill, 200.0), suggest(AdditionRole.Salt, CookingMethod.Grill, 150.0, state = grilled))
    }

    @Test
    fun `oil is not added twice when the values already include it`() {
        val fried = FoodState("Stir-fried in oil", StateKind.Cooked, nutrients, 0.7)
        assertEquals(0.0, suggest(AdditionRole.Fat, CookingMethod.StirFry, 150.0, state = fried))
        assertFalse(CookingGuide.includesFat(FoodState("Dry-fried", StateKind.Cooked, nutrients)))
        assertFalse(CookingGuide.includesFat(FoodState("Boiled", StateKind.Cooked, nutrients)))
    }

    @Test
    fun `food that cooks in its own fat gets none`() {
        assertEquals(0.0, suggest(AdditionRole.Fat, CookingMethod.StainlessSteel, 125.0, CookedAs.Mince))
        assertEquals(0.0, suggest(AdditionRole.Fat, CookingMethod.AirFryer, 130.0, CookedAs.Breaded))
        assertEquals(10.0, suggest(AdditionRole.Fat, CookingMethod.DeepFry, 130.0, CookedAs.Breaded))
        assertEquals(0.0, suggest(AdditionRole.Salt, CookingMethod.Grill, 60.0, CookedAs.Sausage))
    }

    @Test
    fun `amounts the user settled on follow the weight, sauces don't`() {
        val steel = CookingMethod.StainlessSteel
        fun rescaled(role: AdditionRole, grams: Double, from: Double, to: Double) = CookingGuide.rescale(Addition(role, "", "", Nutrients.Zero, grams), steel, from, to)
        assertEquals(9.0, rescaled(AdditionRole.Fat, 9.0, 150.0, 150.0))
        assertEquals(1.6, rescaled(AdditionRole.Salt, 0.8, 150.0, 300.0))
        assertEquals(20.0, rescaled(AdditionRole.Sauce, 20.0, 150.0, 300.0))
        assertEquals(9.0, rescaled(AdditionRole.Fat, 9.0, 0.0, 300.0))
    }

    @Test
    fun `cooking spray is counted in sprays, and never stands in for a spoonful of oil gram for gram`() {
        val steel = CookingMethod.StainlessSteel
        fun chosen(key: String, instead: Addition?) =
            CookingGuide.gramsOfChosenFat(key, CookedAs.Poultry, steel, raw, 150.0, Cooking(steel, additions = listOfNotNull(instead)))
        fun fat(key: String, grams: Double) = Addition(AdditionRole.Fat, key, key, Nutrients.Zero, grams)
        fun rescaled(sprays: Int, to: Double) = fat(CookingGuide.SPRAY, sprays * CookingGuide.GRAMS_OF_A_SPRAY).let { it.copy(grams = CookingGuide.rescale(it, steel, 150.0, to)).amount }

        val oil = suggest(AdditionRole.Fat, steel, 150.0, CookedAs.Poultry)
        assertEquals("5 sprays", fat(CookingGuide.SPRAY, chosen(CookingGuide.SPRAY, fat("cofid:olive-oil", oil))).amount)
        assertEquals(oil, chosen("cofid:olive-oil", fat(CookingGuide.SPRAY, 1.0)))
        assertEquals(12.0, chosen(CookingGuide.BUTTER, fat("cofid:olive-oil", 12.0)))
        assertEquals(listOf("1 spray", "3 sprays", "10 sprays"), listOf(rescaled(1, 20.0), rescaled(3, 150.0), rescaled(6, 300.0)))
    }

    @Test
    fun `knows how foods are cooked`() {
        val expected = listOf(
            food("Chicken breast, skinless", "MCA", raw, grilled) to CookedAs.Poultry,
            food("Rump steak, lean", "MAC", raw) to CookedAs.Steak,
            food("Tuna steak", "JC", raw) to CookedAs.Fish,
            food("Pork loin steak, lean", "MAG", raw) to CookedAs.PorkOrLamb,
            food("Stewing beef, lean", "MAC", raw) to CookedAs.Stewing,
            food("Beef mince, lean 5% fat", "MAC", raw) to CookedAs.Mince,
            food("Breaded chicken", "MCA") to CookedAs.Breaded,
            food("Oven chips", "DR") to CookedAs.Chips,
            food("Back bacon", "MAA", raw) to CookedAs.Bacon,
            food("Egg", "CA", raw) to CookedAs.Egg,
            food("Egg noodles", "AD", raw) to CookedAs.Grain,
            food("Broccoli", "DG", raw) to CookedAs.Vegetable,
            food("Potatoes, white", "DAE", raw) to CookedAs.Potato,
            food("Halloumi", "BL") to CookedAs.MeatFree,
            food("Roast chicken, meat only", "MCA", raw, grilled) to CookedAs.Poultry,
            food("Tesco British Chicken Breast Fillets") to CookedAs.Poultry,
        )
        expected.forEach { (food, type) -> assertEquals(type, CookedAs.of(food), food.name) }
    }

    @Test
    fun `leaves everything else alone`() {
        listOf(
            food("Banana", "FA"), food("Cola", "PCA", liquid = true), food("Cheddar cheese", "BL"), food("Milk chocolate", "SEA"), food("Smoked salmon", "JA"),
            food("Tuna in brine, drained", "JA"), food("Chicken slices", "MCA"), food("Egg fried rice, takeaway", "AC"), food("Chicken tikka masala with rice"), food("Mayonnaise", "WC"),
            food("Olive oil", "OC"), food("Tomato soup"), food("Potato crisps", "SNA"), food("Peanut butter", "GA"), food("Chilli con carne", key = "meal:3"), food("Creme egg", "SEA"),
            food("White bread, sliced", "AF"), food("Coleslaw", "DR"), food("Baked beans", "DB"),
        ).forEach { assertNull(CookedAs.of(it), it.name) }
    }

    @Test
    fun `every kind has a first choice and sensible amounts`() {
        CookedAs.entries.forEach { type ->
            assertTrue(type.methods.isNotEmpty() && type.methods.distinct() == type.methods, type.name)
            type.methods.forEach { method ->
                val fat = CookingGuide.suggest(AdditionRole.Fat, type, method, raw, 150.0)
                assertTrue(fat in 0.0..15.0, "$type $method $fat")
            }
            if (type.finishesWithSplash || type.suitsBasting) assertTrue(type.methods.any { it.isPan }, type.name)
        }
        assertEquals(CookingMethod.entries.size, CookingMethod.entries.map { it.id }.toSet().size)
    }

    @Test
    fun `adds up what went in`() {
        val oil = Addition(AdditionRole.Fat, "cofid:olive-oil", "Olive oil", Nutrients(899.0, 0.0, 0.0, 99.9), 6.0)
        val salt = Addition(AdditionRole.Salt, CookingGuide.SALT, "Salt", Nutrients(0.0, 0.0, 0.0, 0.0, salt = 98.25), 0.8)
        val cooking = Cooking(CookingMethod.StainlessSteel, splash = true, listOf(oil, salt))
        assertEquals(53.94, cooking.nutrients.kcal, 0.01)
        assertEquals(0.786, cooking.nutrients.salt!!, 0.001)
        assertFalse(cooking.isEmpty)
        assertTrue(Cooking().isEmpty)
    }

    @Test
    fun `typing a weight digit by digit ends up where choosing it at once does`() {
        val early = plan(CookingMethod.StainlessSteel, 1.0)
        assertEquals(plan(CookingMethod.StainlessSteel, 150.0).at(150.0), early.at(150.0))
    }

    @Test
    fun `a correction is remembered for food of the same kind`() {
        val steel = CookingMethod.StainlessSteel
        val butter = pantry.getValue("cofid:butter")
        val sauce = Addition(AdditionRole.Sauce, "cofid:gravy", "Gravy", nutrients, 50.0)
        val mine = plan(steel, 150.0).let { it.copy(cooking = it.cooking.with(Addition(AdditionRole.Fat, butter.key, butter.name, butter.defaultState.per100, 12.0)).with(sauce)) }
        val again = plan(steel, 150.0, past = listOf(mine)).at(150.0)
        assertEquals("cofid:butter", again.find(AdditionRole.Fat)?.key)
        assertEquals(12.0, again.find(AdditionRole.Fat)?.grams)
        assertNull(again.find(AdditionRole.Sauce), "a sauce belongs to that meal only")
        assertEquals("cofid:butter", plan(CookingMethod.NonStick, 150.0, past = listOf(mine)).cooking.find(AdditionRole.Fat)?.key)
        assertNull(plan(steel, 150.0, state = FoodState("Fried in oil", StateKind.Cooked, nutrients, 0.7), past = listOf(mine)).cooking.find(AdditionRole.Fat))
    }

    @Test
    fun `methods start with what the state says, then with habit`() {
        assertEquals(CookingMethod.StainlessSteel, CookingGuide.methods(CookedAs.Poultry, raw, emptyList()).first())
        assertEquals(CookingMethod.Grill, CookingGuide.methods(CookedAs.Poultry, grilled, emptyList()).first())
        val habit = List(2) { CookingPlan(Cooking(CookingMethod.AirFryer), 150.0) } + CookingPlan(Cooking(CookingMethod.Oven), 150.0)
        assertEquals(listOf(CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.StainlessSteel), CookingGuide.methods(CookedAs.Poultry, raw, habit).take(3))
    }

    @Test
    fun `sauces add up while a new fat replaces the old one`() {
        fun some(role: AdditionRole, key: String, grams: Double) = Addition(role, key, key, nutrients, grams)
        val start = Cooking().with(some(AdditionRole.Sauce, "a", 15.0)).with(some(AdditionRole.Sauce, "b", 10.0)).with(some(AdditionRole.Fat, "oil", 5.0))
        assertEquals(listOf("oil", "a", "b"), start.additions.map { it.key })
        assertEquals(listOf("butter", "a", "b"), start.with(some(AdditionRole.Fat, "butter", 5.0)).additions.map { it.key })
        assertEquals(listOf("oil", "b"), start.with(some(AdditionRole.Sauce, "a", 0.0)).additions.map { it.key })
        assertEquals(listOf("a", "b"), start.without(AdditionRole.Fat).additions.map { it.key })
    }
}
