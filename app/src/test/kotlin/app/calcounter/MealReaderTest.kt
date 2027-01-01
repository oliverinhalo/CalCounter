package app.calcounter

import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Amounts
import app.calcounter.domain.CommonNames
import app.calcounter.domain.StateKind
import app.calcounter.ui.amountText
import java.io.File
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MealReaderTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val catalog = FoodCatalog { File("src/main/assets/foods.db") }
    private val foods = FoodRepository(database, catalog, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()))
    private val reader = MealReader(foods, SettingsStore(context))

    @AfterTest
    fun close() = database.close()

    private fun read(text: String) = runBlocking { reader.read(text) }

    /** "2 medium egg", "150 g white rice, basmati (boiled)". */
    private fun ReadItem.short(): String = when (this) {
        is ReadItem.Found -> with(portion) {
            val amount = if (measure.isWeight) "${Amounts.grams(grams)} g" else "${Amounts.format(quantity)} ${measure.label.lowercase()} of"
            "$amount ${food.name.lowercase()}" + if (food.hasCookingChoice || state.label == "Toasted") " (${state.label?.lowercase()})" else ""
        }
        is ReadItem.Calories -> "${Amounts.format(nutrients.kcal)} kcal $name"
        is ReadItem.Unknown -> "? ${said.name}"
    }

    private fun check(vararg expected: Pair<String, String>) =
        assertEquals(emptyList(), expected.mapNotNull { (text, wanted) -> read(text).joinToString("; ") { it.short() }.takeIf { it != wanted }?.let { "$text: $it" } })

    @Test
    fun `foods that were said without a pause are told apart`() = check(
        "crisps chocolate sausage roll" to "1 small bag of potato crisps; 1 small bar of milk chocolate; 1 medium roll of sausage roll",
        "sandwich crisps coke" to "1 sandwich of ham salad sandwich; 1 small bag of potato crisps; 1 can of cola",
        "2 eggs toast butter" to "2 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted); 1 thin spread per slice of butter",
        "cheese and onion crisps" to "1 small bag of potato crisps",
    )

    @Test
    fun `an amount before the next food is that of the last one`() = check(
        "porridge 50g with honey" to "50 g porridge oats (dry); 15 g honey",
        "steak 200g and chips" to "200 g sirloin steak, lean (raw); 150 g oven chips",
        "sausages 3 with mash" to "3 sausage, raw of pork sausages (raw); 200 g mashed potato",
        "2 chicken breasts 300g with rice" to "300 g chicken breast, skinless (raw); 60 g white rice, basmati (dry)",
        "cheese 30g on toast" to "30 g cheddar cheese; 2 medium slice of white bread, sliced (toasted)",
        "mushroom omelette 3 eggs" to "1 omelette, 3 eggs of omelette, plain",
        "scrambled eggs made with 2 eggs" to "2 egg of scrambled egg with milk",
        "about a cup of rice" to "1 cup of white rice, basmati (boiled)", "half a cup of oats" to "0.5 cup of porridge oats (dry)",
        "turkey mince 200g" to "200 g turkey mince (raw)", "5% fat turkey mince 250g" to "250 g turkey mince (raw)",
    )

    @Test
    fun `a pizza is as large as its inches`() = check(
        "pepperoni pizza 12 inch" to "1 large whole pizza of pizza, pepperoni or meat", "12\" pepperoni pizza" to "1 large whole pizza of pizza, pepperoni or meat",
        "half a 12 inch margherita" to "0.5 large whole pizza of pizza, cheese and tomato", "9 inch pizza" to "1 small whole pizza of pizza, cheese and tomato",
        "margherita 10\"" to "1 large whole pizza of pizza, cheese and tomato",
    )

    @Test
    fun `what was left out isn't a food, nor part of the name`() {
        check(
            "tea no sugar" to "1 mug of tea with milk", "tea no milk" to "1 mug of tea, black", "chips no salt" to "150 g oven chips",
            "burger without cheese" to "1 burger of burger in a bun", "no added sugar squash" to "1 glass of squash, no added sugar", "a cheeky pint" to "1 pint of lager",
        )
        fun isSafe(text: String) = (read(text).single() as ReadItem.Found).isSafeToLogUnseen
        assertEquals(listOf(true, false), listOf(isSafe("tea no sugar"), isSafe("burger without cheese")))
    }

    @Test
    fun `notes of a whole day are read without their headings`() = check(
        "Breakfast: 2 eggs, toast. Lunch: ham sandwich, crisps. Dinner: pie and mash" to
            "2 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted); 1 sandwich of ham sandwich, buttered white bread; 1 small bag of potato crisps; " +
            "1 individual pie of steak pie; 200 g mashed potato",
        "approx. 200g chicken" to "200 g chicken breast, skinless (raw)",
    )

    @Test
    fun `what comes after a meal's name was eaten then`() = check(
        "lunch with Sarah, a burger and fries" to "1 burger of burger in a bun; 1 medium fries of fries, fast food",
        "breakfast at work, toast" to "1 medium slice of white bread, sliced (toasted)",
        "breakfast was toast" to "1 medium slice of white bread, sliced (toasted)",
        "tea, toast" to "1 mug of tea with milk; 1 medium slice of white bread, sliced (toasted)",
    )

    @Test
    fun `what something is stirred into has a weight of its own`() = check(
        "30g whey in 300ml milk" to "30 g protein powder; 300 g milk, semi-skimmed",
        "1 scoop whey mixed with 250ml whole milk" to "1 scoop of protein powder; 250 g milk, whole",
        "40g oats in 200ml milk" to "40 g porridge oats (dry); 200 g milk, semi-skimmed",
        "a teaspoon of honey in a mug of tea" to "1 teaspoon of honey; 1 mug of tea with milk",
        "200g pasta in 100g tomato sauce" to "200 g white pasta (dry); 100 g tomato pasta sauce",
        "coke in a 330ml can" to "330 g cola",
    )

    @Test
    fun `it is clear what was eaten, whatever else is said about it`() = check(
        "buttered crumpets" to "2 crumpet of crumpets; 2 thin spread per slice of butter",
        "a few chips off my wife's plate" to "4 chip of oven chips",
        "cottage pie ready meal 400g" to "400 g cottage pie",
        "12 inch pizza cut into 8 slices" to "1 large whole pizza of pizza, cheese and tomato",
        "1 sugar in my tea" to "1 mug of tea with milk; 1 cube of white sugar",
    )

    @Test
    fun `nothing is counted twice`() = check(
        "tesco meal deal chicken sandwich, crisps and a coke" to "1 sandwich of chicken mayonnaise sandwich, white bread; 1 small bag of potato crisps; 1 can of cola",
        "porridge made with milk 40g oats" to "40 g porridge oats (dry); 150 g milk, semi-skimmed",
        "porridge with milk and banana" to "40 g porridge oats (dry); 150 g milk, semi-skimmed; 1 medium banana of banana",
    )

    @Test
    fun `it's read the way people talk`() = check(
        "so I had just a coffee" to "1 mug of coffee with milk", "I've only had a banana" to "1 medium banana of banana", "nothing but a coffee" to "1 mug of coffee with milk",
        "2 eggs, one fried one boiled" to "1 medium egg of egg (fried in oil); 1 medium egg of egg (boiled)", "20% of a pizza" to "0.2 large whole pizza of pizza, cheese and tomato",
        "sandwich with ham" to "1 sandwich of ham sandwich, buttered white bread",
        "a sandwich with ham cheese and tomato" to "2 medium slice of white bread, sliced; 3 wafer-thin slice of ham; 30 g cheddar cheese; 1 medium tomato of tomatoes (raw)",
        "a burger but without the bun" to "1 patty, raw of beef burger (raw)", "my mum's lasagne" to "1 medium portion of lasagne", "vodka lime and soda" to "1 single of spirits, 40%",
        "cup of tea, splash of milk" to "1 cup of tea with milk", "a pint and a half of bitter" to "1.5 pint of bitter",
    )

    @Test
    fun `a meal that was skipped is no food`() = listOf("I skipped breakfast", "nothing for lunch", "didn't have any lunch", "no lunch").forEach {
        assertTrue(read(it).single() is ReadItem.Unknown, it)
    }

    @Test
    fun `what even packs misspell is still the everyday food`() = mapOf(
        "mozarella" to "Mozzarella", "capuccino" to "Cappuccino", "ceasar salad" to "Chicken Caesar salad", "lasanga" to "Lasagne", "yoghert" to "Natural yogurt, whole milk", "weetbix" to "Wheat biscuits, Weetabix type",
        "cous cous" to "Couscous", "spagetti bolognaise" to "Spaghetti bolognese", "expresso" to "Espresso",
    ).forEach { (typed, food) -> assertEquals(food, runBlocking { reader.search(typed) }.foods.first().name, typed) }

    @Test
    fun `a chain alone finds what it is known for`() = mapOf(
        "greggs" to "Sausage roll", "mcdonalds" to "Big Mac", "dominos" to "Pepperoni passion pizza", "nandos" to "Quarter chicken", "costa" to "Latte", "papa johns" to "Double pepperoni pizza",
    ).forEach { (typed, food) -> assertEquals(food, runBlocking { reader.search(typed) }.foods.first().name, typed) }

    @Test
    fun `food from a place that isn't named is asked about`() {
        val (fromThere, drink) = read("subway and a coke")
        assertTrue(fromThere is ReadItem.Unknown)
        assertEquals("Cola", (drink as ReadItem.Found).portion.food.name)
        assertEquals(listOf("Big Mac", "Fries"), read("mcdonalds, big mac and fries").map { (it as ReadItem.Found).portion.food.name })
    }

    @Test
    fun `plain names find the everyday food before any brand`() = mapOf(
        "strawberry jam" to "Jam", "pine nuts" to "Pine nuts, kernel only", "quark" to "Quark", "lasagne sheets" to "Lasagne sheets", "raisins" to "Raisins", "mango chunks" to "Mango", "jasmine rice" to "Jasmine rice",
        "organic chia seeds" to "Chia seeds", "drinking chocolate" to "Hot chocolate", "bacon rashers" to "Back bacon",
    ).forEach { (typed, food) -> assertEquals(food, runBlocking { reader.search(typed) }.foods.first().name, typed) }

    @Test
    fun `a place alone says nothing about the food`() = listOf("nandos", "mcdonalds", "greggs").forEach { place ->
        val item = read(place).single()
        assertTrue(item is ReadItem.Unknown && item.nearest.isNotEmpty(), place)
    }

    @Test
    fun `what was done with it isn't a food`() {
        check("drank two coffees" to "2 mug of coffee with milk", "just drank a can of coke" to "1 can of cola")
        assertEquals(emptyList(), read("I burned 300 calories").filterNot { it is ReadItem.Unknown })
    }

    @Test
    fun `raw or cooked is said beside an amount and not in it`() {
        val (sausages) = read("2 pork sausages").filterIsInstance<ReadItem.Found>()
        assertEquals("2 × sausage (114 g)" to "Raw", sausages.portion.amountText() to sausages.portion.state.label)
    }

    @Test
    fun `an and doesn't always mean two foods, nor one`() = check(
        "walkers cheese and onion" to "30 g walkers cheese and onion",
        "a pint of beer and crisps" to "1 pint of lager; 1 small bag of potato crisps",
        "coffee and cake" to "1 mug of coffee with milk; 1 slice of victoria sponge",
        "twix and coffee" to "1 bar of caramel biscuit fingers, twix type; 1 mug of coffee with milk",
        "cheese and biscuits" to "30 g cheddar cheese; 4 cracker of cream crackers",
        "chicken and rice" to "1 medium breast of chicken breast, skinless (raw); 60 g white rice, basmati (dry)",
        "chicken rice and broccoli" to "1 medium breast of chicken breast, skinless (raw); 60 g white rice, basmati (dry); 60 g broccoli (raw)",
        "3 sausages and mash" to "3 sausage, raw of pork sausages (raw); 200 g mashed potato",
        "jam on wholemeal toast" to "2 medium slice of wholemeal bread, sliced (toasted); 2 spread per slice of jam",
        "ham egg and chips" to "3 wafer-thin slice of ham; 2 medium egg of egg (fried in oil); 150 g oven chips",
        "king prawn stir fry with noodles" to "1 medium portion of prawn stir fry; 70 g egg noodles (dry)",
        "poached eggs on wholemeal toast" to "2 medium egg of egg (poached); 2 medium slice of wholemeal bread, sliced (toasted)",
        "2 eggs on toast with butter" to "2 medium egg of egg (raw); 2 medium slice of white bread, sliced (toasted); 2 thin spread per slice of butter",
        "egg on toast" to "1 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted)",
        "avocado on toast with a poached egg" to "1 slice of avocado on toast; 1 medium egg of egg (poached)",
    )

    @Test
    fun `a meal that was guessed is shown before it's logged`() {
        assertEquals(listOf(false), read("full english breakfast").filterIsInstance<ReadItem.Found>().map { it.isSafeToLogUnseen }.distinct())
        assertEquals(listOf(true), read("fish and chips").filterIsInstance<ReadItem.Found>().map { it.isSafeToLogUnseen }.distinct())
        assertEquals(1, read("english breakfast tea").size)
    }

    @Test
    fun `whole meals are read in one go`() = check(
        "2 eggs, 2 slices of toast with butter and a flat white" to
            "2 medium egg of egg (raw); 2 medium slice of white bread, sliced (toasted); 2 thin spread per slice of butter; 1 cup of flat white",
        "fish and chips" to "1 small of cod in batter, chip shop; 240 g chips, chip shop",
        "200g chicken breast, 150g cooked rice, 80g broccoli" to "200 g chicken breast, skinless (raw); 150 g white rice, basmati (boiled); 80 g broccoli (raw)",
        "two eggs two slices of toast a banana" to "2 medium egg of egg (raw); 2 medium slice of white bread, sliced (toasted); 1 medium banana of banana",
        "3 fish fingers, chips and beans" to "3 fish finger of fish fingers; 150 g oven chips; 1 half tin of baked beans",
        "cornflakes with milk" to "1 medium bowl of cornflakes; 125 g milk, semi-skimmed",
        "greek yogurt with berries and granola" to "150 g greek yogurt; 80 g strawberries; 45 g granola",
        "2 eggs, toast and butter" to "2 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted); 1 thin spread per slice of butter",
        "gin and tonic" to "1 single of spirits, 40%; 150 g tonic water",
        "tea with 2 sugars" to "1 mug of tea with milk; 2 cube of white sugar",
    )

    @Test
    fun `one food stays one food however many words it has`() = check(
        "macaroni and cheese" to "1 medium portion of macaroni cheese",
        "ham and cheese sandwich" to "1 sandwich of ham and cheese sandwich, buttered white bread",
        "3 egg omelette with cheese" to "1 omelette, 3 eggs of omelette, cheese",
        "chicken tikka masala with pilau rice" to "1 medium portion of chicken tikka masala; 1 takeaway tub of pilau rice",
        "lemon and ginger tea" to "1 mug of herbal or fruit tea",
    )

    @Test
    fun `a food that is also a flavour is still a food of its own after an and`() = check(
        "strawberry ice cream" to "2 scoop of strawberry ice cream",
        "strawberries and ice cream" to "80 g strawberries; 1 scoop of vanilla ice cream",
        "chicken gravy" to "70 g gravy",
        "roast chicken and gravy" to "120 g roast chicken, meat only (roasted); 70 g gravy",
        "banana and milk" to "1 medium banana of banana; 150 g milk, semi-skimmed",
        "greek yogurt with honey" to "150 g greek style yogurt with honey",
    )

    @Test
    fun `the brand can come before how many there are`() = check(
        "mcdonalds 6 nuggets" to "6 mcnugget of chicken mcnuggets",
        "richmond 3 sausages" to "3 sausage of richmond sausages (raw)",
        "hovis 2 slices of wholemeal bread" to "2 slice of wholemeal bread",
        "birds eye 4 fish fingers and chips" to "4 fish finger of fish fingers; 150 g oven chips",
        "weetabix 2 eggs" to "2 biscuit of wheat biscuits, weetabix type; 2 medium egg of egg (raw)",
        "twix 2 eggs" to "1 bar of caramel biscuit fingers, twix type; 2 medium egg of egg (raw)",
    )

    @Test
    fun `the name on a pack is one food, and what people cook is not`() {
        check(
            "tomato, aubergine & basil pasta sauce" to "1 serving of tomato, aubergine & basil pasta sauce",
            "chicken and rice" to "1 medium breast of chicken breast, skinless (raw); 60 g white rice, basmati (dry)",
            "chips with salt and vinegar" to "150 g oven chips; 1 pinch of salt; 15 g vinegar",
            "salt and vinegar" to "1 small bag of potato crisps",
            "vegan sausages and mash" to "2 sausage of vegetarian sausages; 200 g mashed potato",
        )
    }

    @Test
    fun `an everyday food stands in for that of a brand nobody knows, but not unseen`() {
        val nuts = assertIs<ReadItem.Found>(read("kp cashew nuts").single())
        assertEquals("Cashew nuts", nuts.portion.food.name)
        assertEquals(false, nuts.isSafeToLogUnseen)
        assertEquals(true, assertIs<ReadItem.Found>(read("cashew nuts").single()).isSafeToLogUnseen)
        check("walls 2 sausages" to "2 sausage, raw of pork sausages (raw)")
    }

    @Test
    fun `an own meal is meant when its whole name is said`() = runBlocking {
        check("eggs, toast and beans" to "2 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted); 1 half tin of baked beans")
        val entries = read("2 eggs and beans").filterIsInstance<ReadItem.Found>().map { it.portion.toEntry(LocalDate.of(2026, 12, 21), 1) }
        SavedMealRepository(database.savedMeals()).saveFromDiary("Eggs, toast and beans", entries)
        reader.forgetResults()
        check("eggs, toast and beans" to "1 serving of eggs, toast and beans")
    }

    @Test
    fun `amounts use the food's own pieces and sensible spoons`() = check(
        "half an avocado" to "0.5 whole of avocado", "2 rashers of bacon" to "2 rasher, raw of back bacon (raw)", "large banana" to "1 large banana of banana",
        "a tin of tuna" to "1 tin, drained of tuna in brine, drained", "half a tin of baked beans" to "0.5 whole tin of baked beans", "a handful of almonds" to "1 handful of almonds",
        "pint of lager" to "1 pint of lager", "4 chicken nuggets" to "4 nugget of breaded chicken", "4 squares of dark chocolate" to "4 square of dark chocolate",
        "double vodka" to "1 double of spirits, 40%", "2 chocolate digestives" to "2 biscuit of chocolate digestive", "5 lychees" to "5 lychee of lychees, flesh only", "a fishcake" to "1 large fish cake of fish cakes", "2 coffees" to "2 mug of coffee with milk",
    )

    @Test
    fun `how it was cooked decides which values are used`() = check(
        "2 fried eggs" to "2 medium egg of egg (fried in oil)", "150g grilled salmon" to "150 g salmon fillet (grilled)", "150g raw salmon" to "150 g salmon fillet (raw)",
        "large spoon of rice" to "1 large serving spoon of white rice, basmati (boiled)", "bowl of pasta" to "200 g white pasta (boiled)", "bowl of porridge" to "40 g porridge oats (dry)",
        "3 slices of turkey" to "3 slice of turkey breast (roasted)", "2 slices of gammon" to "2 slice of gammon (roasted or baked)", "turkey breast" to "1 steak of turkey breast (raw)",
    )

    @Test
    fun `a food that was only measured cooked another way goes by the closest`() = check(
        "150g grilled chicken thighs" to "150 g chicken thighs, skinless (roasted)",
        "150g grilled duck breast" to "150 g duck breast, with skin (roasted)",
        "100g steamed cauliflower" to "100 g cauliflower (boiled)",
        "2 toasted crumpets" to "2 crumpet of crumpets",
        "200g roasted carrots" to "200 g carrots (raw)",
        "150g fried trout" to "150 g trout, rainbow, flesh only (raw)",
        "steamed vegetables" to "80 g vegetables, mixed, frozen",
        "fried rice" to "1 takeaway tub of egg fried rice, takeaway",
        "roast lamb" to "90 g roast lamb, leg",
    )

    @Test
    fun `a cooked food and its cut stay together in a list without commas`() = check(
        "150g grilled chicken thighs 100g steamed broccoli" to "150 g chicken thighs, skinless (roasted); 100 g broccoli (steamed)",
        "roast chicken roast potatoes carrots gravy" to "120 g roast chicken, meat only (roasted); 145 g potatoes, white (roasted in oil); 80 g carrots (raw); 70 g gravy",
        "a roast lamb shank" to "1 shank, raw, no bone of lamb shank (raw)",
    )

    @Test
    fun `the skin belongs to the chicken, and the ham to the toastie`() = check(
        "150g roast chicken with skin" to "150 g whole roast chicken, with skin (roasted)",
        "2 chicken thighs with skin on" to "2 thigh, raw, no bone of chicken thighs, with skin (raw)",
        "150g chicken breast without skin" to "150 g chicken breast, skinless (raw)",
        "toasted ham and cheese sandwich" to "1 toastie of ham and cheese toastie",
        "corn on the cob" to "1 cob, kernels only of corn on the cob (raw)",
        "a slice of toasted fruit bread" to "1 slice of fruit loaf",
    )

    /** "250 g sirloin steak: stainless steel, 8.5 g olive oil". */
    private fun cooked(text: String): String {
        val food = read(text).filterIsInstance<ReadItem.Found>().first().portion
        val fat = food.cooking.find(AdditionRole.Fat)?.let { "${Amounts.grams(it.grams)} g ${it.name.lowercase()}" } ?: "no fat"
        return "${Amounts.grams(food.grams)} g ${food.food.name.lowercase()}: ${food.cooking.method}, $fat"
    }

    @Test
    fun `the pan and what goes in it are read with the food`() {
        val expected = mapOf(
            "250 gram sirloin steak in frying pan with a large plate of chips" to "250 g sirloin steak, lean: StainlessSteel, 8.5 g olive oil",
            "pan fried 150g salmon" to "150 g salmon fillet: NonStick, 3 g olive oil",
            "chicken breast in the air fryer" to "165 g chicken breast, skinless: AirFryer, 2 g olive oil",
            "200g chicken breast fried in 10g butter" to "200 g chicken breast, skinless: StainlessSteel, 10 g butter",
            "200g chicken breast in a pan without oil" to "200 g chicken breast, skinless: StainlessSteel, no fat",
            "200g roasted carrots" to "200 g carrots: Oven, 5.5 g olive oil",
            "200g boiled halloumi" to "200 g halloumi: Boil, no fat",
        )
        assertEquals(expected, expected.keys.associateWith { cooked(it) })
        assertEquals(1, read("pan fried 150g salmon").size)
    }

    @Test
    fun `helpings are as big as they sound`() = check(
        "a large plate of chips" to "225 g oven chips",
        "chicken stir fry with stir fried vegetables" to "1 medium portion of chicken stir fry; 150 g vegetables, mixed, stir-fry type, frozen",
        "a big bowl of porridge" to "60 g porridge oats (dry)",
        "beef stew" to "350 g stew, beef, homemade",
    )

    @Test
    fun `second helpings, last slices and ice are read as people mean them`() = check(
        "baileys on ice" to "1 measure of cream liqueur, baileys type",
        "vodka and coke with ice" to "1 single of spirits, 40%; 150 g cola",
        "second helping of roast potatoes" to "145 g potatoes, white (roasted in oil)",
        "leftover turkey and stuffing sandwich" to "1 sandwich of turkey and stuffing sandwich",
        "glass of gin and tonic" to "1 double of spirits, 40%; 150 g tonic water",
        "one more mince pie" to "1 mince pie of mince pie",
        "mince pies" to "2 mince pie of mince pie",
        "mini sausage rolls" to "3 mini roll of sausage roll",
        "last slice of pizza" to "1 slice of pizza, cheese and tomato",
        "a few more chips" to "4 chip of oven chips",
        "a few nuts" to "13 g mixed nuts",
        "large chips" to "225 g oven chips",
        "biscuits" to "2 biscuit of digestive biscuits",
        "cheese and crackers" to "30 g cheddar cheese; 4 cracker of cream crackers",
        "4 crackers with butter" to "4 cracker of cream crackers; 2 thin spread per slice of butter",
        "devils on horseback" to "3 piece of devils on horseback",
        "baked camembert" to "1 half of camembert, baked",
        "jug of pimms" to "1 jug of pimm's and lemonade",
    )

    @Test
    fun `a meat and its sauce are two foods`() = check(
        "steak and peppercorn sauce" to "1 steak, raw of sirloin steak, lean (raw); 50 g peppercorn sauce",
        "chicken in mushroom sauce" to "1 medium breast of chicken breast, skinless (raw); 75 g mushroom sauce",
        "fish in parsley sauce" to "1 fillet, raw of cod fillet (raw); 75 g parsley sauce",
        "tortellini with tomato sauce" to "300 g pasta, egg, fresh, filled with cheese only; 125 g tomato pasta sauce",
    )

    @Test
    fun `a pint by itself is lager, unless it says how much there was`() = check(
        "stew and a pint" to "350 g stew, beef, homemade; 1 pint of lager",
        "3 pints" to "3 pint of lager",
        "milk, 1 pint" to "568 g milk, semi-skimmed",
        "stella, 2 pints" to "1136 g premium lager",
    )

    @Test
    fun `several drinks have a mixer each`() = check(
        "two double vodka cokes" to "2 double of spirits, 40%; 300 g cola",
        "3 g&ts" to "3 single of spirits, 40%; 450 g tonic water",
        "vodka coke" to "1 single of spirits, 40%; 150 g cola",
    )

    @Test
    fun `slices have sizes`() = check(
        "small slice of cake" to "0.7 slice of victoria sponge",
        "2 large slices of bread" to "2 thick slice of white bread, sliced",
        "black pudding slice" to "1 slice of black pudding (raw)",
        "jacket potato cheese and beans large" to "1 large of jacket potato; 30 g cheddar cheese; 1 half tin of baked beans",
    )

    @Test
    fun `where it was can come first`() = check(
        "mcdonalds, big mac, fries" to "1 portion of big mac; 1 medium of fries",
        "starbucks, grande latte" to "1 large cup of latte",
        "chicken, rice" to "1 medium breast of chicken breast, skinless (raw); 60 g white rice, basmati (dry)",
    )

    @Test
    fun `a dish a chain's menu here doesn't have is that of anywhere, but not unseen`() {
        val (pizza) = read("pizza hut stuffed crust pepperoni 2 slices").filterIsInstance<ReadItem.Found>()
        assertEquals("2 slice of pizza, pepperoni or meat", pizza.short())
        assertFalse(pizza.isSafeToLogUnseen)
    }

    @Test
    fun `a brand that was said with its food is what was meant`() {
        for (name in listOf("mcdonalds cheeseburger", "greggs sausage roll", "terrys chocolate orange")) assertTrue((read(name).single() as ReadItem.Found).isSafeToLogUnseen, name)
        for (name in listOf("chicken bacon caesar wrap", "ploughmans lunch")) assertTrue(read(name).none { (it as ReadItem.Found).isSafeToLogUnseen }, name)
    }

    @Test
    fun `a large or small one goes by the usual amount, unless the food comes in that size`() = check(
        "large bacon" to "3 rasher, raw of back bacon (raw)",
        "a large bacon sandwich" to "1 sandwich of bacon sandwich, buttered white bread",
        "a small korma" to "0.7 medium portion of chicken korma",
        "a large cornish pasty" to "1 large pasty of cornish pasty",
        "a large popcorn" to "1.5 cinema medium of popcorn, salted",
        "a small fillet steak" to "1 steak, raw of fillet steak, lean (raw)",
        "a chocolate digestive" to "1 biscuit of chocolate digestive",
        "a garlic baguette" to "60 g garlic bread",
        "a whole chicken" to "500 g roast chicken, meat only (roasted)",
        "half a roast chicken" to "250 g roast chicken, meat only (roasted)",
        "a fillet steak" to "1 steak, raw of fillet steak, lean (raw)",
        "cold meats" to "3 wafer-thin slice of ham",
    )

    @Test
    fun `a takeaway is what the shop would hand over`() = check(
        "4 chicken balls" to "4 ball of chicken balls, battered",
        "6 sweet and sour chicken balls" to "6 ball in sauce of sweet and sour chicken",
        "4 salmon nigiri" to "4 nigiri of sushi, salmon nigiri",
        "kebab and chips" to "1 small kebab of doner kebab in pitta with salad; 240 g chips, chip shop",
        "large donner kebab" to "1 large kebab of doner kebab in pitta with salad",
        "chicken madras, pilau rice and a garlic naan" to "1 medium portion of chicken madras; 1 takeaway tub of pilau rice; 1 naan of garlic naan",
    )

    @Test
    fun `a christmas dinner is everything on the plate, shown before it's logged`() {
        val dinner = read("christmas dinner").filterIsInstance<ReadItem.Found>()
        assertEquals(
            listOf("Turkey breast", "Potatoes, white", "Pigs in blankets", "Sage and onion stuffing", "Parsnips", "Brussels sprouts", "Carrots", "Gravy", "Cranberry sauce"),
            dinner.map { it.portion.food.name },
        )
        assertEquals(listOf(false), dinner.map { it.isSafeToLogUnseen }.distinct())
        check("a glass of port" to "1 glass of port", "a slice of christmas cake" to "1 slice of christmas cake", "half a baked camembert" to "0.5 whole of camembert, baked")
    }

    @Test
    fun `a chain's meal comes with fries and a drink`() = check(
        "big mac meal" to "1 portion of big mac; 1 medium of fries; 1 medium cup of cola",
        "a large big mac meal with a diet coke" to "1 portion of big mac; 1 large of fries; 1 large cup of cola, diet",
        "2 big mac meals" to "2 portion of big mac; 2 medium of fries; 2 medium cup of cola",
        "chicken nugget happy meal" to "4 mcnugget of chicken mcnuggets; 1 small of fries; 1 small cup of cola",
        "tesco meal deal with a chicken wrap, crisps and a coke" to read("chicken wrap, crisps and a coke").joinToString("; ") { it.short() },
    )

    @Test
    fun `a drink nobody named is shown before it's logged`() {
        assertEquals(listOf(true, true, false), read("big mac meal").map { (it as ReadItem.Found).isSafeToLogUnseen })
        assertEquals(listOf(true, true, true), read("big mac meal with a diet coke").map { (it as ReadItem.Found).isSafeToLogUnseen })
    }

    @Test
    fun `cups are as large as the coffee shop calls them`() = check(
        "costa large latte" to "1 large cup of latte",
        "venti caramel latte" to "1 extra large cup of latte with syrup",
        "tall cappuccino" to "1 medium cup of cappuccino",
        "double espresso" to "1 double espresso of espresso",
        "can of coke" to "1 can of cola",
        "small coke" to "1 small cup of cola",
    )

    @Test
    fun `the milk in the last coffee is the milk in the next`() = runBlocking {
        val latte = assertIs<ReadItem.Found>(read("latte with oat milk").single())
        assertEquals("Oat milk", latte.portion.state.label)
        database.diary().insert(latte.portion.toEntry(LocalDate.of(2026, 12, 23), mealId = 1))
        assertEquals("Oat milk", assertIs<ReadItem.Found>(read("flat white").single()).portion.state.label)
        assertEquals("Whole milk", assertIs<ReadItem.Found>(read("flat white with whole milk").single()).portion.state.label)
        assertEquals(2, read("porridge with oat milk").size)
    }

    @Test
    fun `calories alone are enough`() {
        check("lunch out 650 kcal" to "650 kcal Lunch out", "200 cals" to "200 kcal Quick calories")
        val entry = assertNotNull(read("lunch out 650 kcal").single().toEntry(LocalDate.of(2026, 12, 21), 2, 0))
        assertEquals(650.0, entry.nutrients.kcal)
        assertEquals("Lunch out", entry.name)
    }

    @Test
    fun `cooking spray is counted in sprays`() {
        check(
            "frylight" to "5 spray of cooking spray, 1 cal", "10 sprays of olive oil" to "10 spray of cooking spray, 1 cal", "one cal spray" to "1 spray of cooking spray, 1 cal",
            "a tablespoon of olive oil" to "1 tablespoon of olive oil",
        )
        val eggs = assertIs<ReadItem.Found>(read("2 eggs fried in 10 sprays of frylight").single()).portion
        assertEquals("10 sprays", eggs.cooking!!.find(AdditionRole.Fat)!!.amount)
        assertEquals("5 sprays", assertIs<ReadItem.Found>(read("chicken breast fried in frylight").single()).portion.cooking!!.find(AdditionRole.Fat)!!.amount)
    }

    private fun caloriesIn(text: String) = assertIs<ReadItem.Calories>(read(text).last())

    @Test
    fun `calories from a menu bring what is typical for the dish`() {
        val typed = caloriesIn("fish and chips 1240 kcal")
        assertTrue(typed.isRestGuessed)
        assertEquals(1240.0, typed.nutrients.kcal)
        assertEquals(1240.0, with(typed.nutrients) { protein * 4 + carbs * 4 + fat * 9 }, absoluteTolerance = 150.0)
        val entry = assertNotNull(typed.toEntry(LocalDate.of(2026, 12, 25), 2, 0))
        assertEquals("Protein, carbs and fat guessed", entry.amountText())
        assertEquals(620.0 to typed.nutrients.protein / 2, typed.having(620.0).nutrients.run { kcal to protein })
    }

    @Test
    fun `what a dish without a name is made of isn't guessed`() {
        for (text in listOf("dinner 900 kcal", "dinner at the pub 900 kcal", "flurble 300 kcal", "coffee 300 kcal", "cake 0 kcal")) {
            val typed = caloriesIn(text)
            assertFalse(typed.isRestGuessed, text)
            assertEquals("Calories only", assertNotNull(typed.toEntry(LocalDate.of(2026, 12, 25), 2, 0)).amountText())
        }
        assertEquals(250.0, caloriesIn("cake 0 kcal").having(250.0).nutrients.kcal)
    }

    @Test
    fun `the calories tell how much of the line is the dish`() = check(
        "steak, chips and peas 950 kcal" to "950 kcal Steak, chips and peas",
        "a burger, a coke 139 kcal" to "1 burger of burger in a bun; 139 kcal Coke",
        "2 eggs, 200ml milk, cake 800 kcal" to "2 medium egg of egg (raw); 200 g milk, semi-skimmed; 800 kcal Cake",
        "burger 850 kcal and fries 400 kcal and a coke" to "850 kcal Burger; 400 kcal Fries; 1 can of cola",
    )

    @Test
    fun `food from a place without a menu here is found by its own name`() {
        check(
            "five guys cheeseburger" to "1 burger of cheeseburger, homemade or pub",
            "curry at the local indian" to "1 medium portion of chicken curry",
            "doughnut from joes bakery van" to "1 doughnut of doughnut, jam",
            "big mac at the airport" to "1 portion of big mac",
        )
        assertEquals(listOf(false, true), listOf("five guys cheeseburger", "cheeseburger").map { assertIs<ReadItem.Found>(read(it).single()).isSafeToLogUnseen })
    }

    @Test
    fun `drinks are found by the name on the pump`() = check(
        "pint of carling" to "1 pint of lager", "2 pints of madri" to "2 pint of premium lager", "doom bar" to "1 pint of bitter", "bottle of kopparberg" to "1 bottle of cider, sweet",
        "jack daniels and coke" to "1 single of spirits, 40%; 150 g cola", "gordons and slimline tonic" to "1 single of spirits, 40%; 150 g slimline tonic water", "glass of rioja" to "1 medium glass of red wine",
        "guinness 0.0" to "1 bottle of alcohol-free lager",
    )

    @Test
    fun `a food nobody knows is never guessed`() {
        val item = assertIs<ReadItem.Unknown>(read("subway meatball marinara xyzzy").single())
        assertTrue(item.nearest.isNotEmpty())
        assertEquals(emptyList(), read("  ").map { it.short() })
    }

    @Test
    fun `what was logged last time is what's meant next time`() = runBlocking {
        val egg = foods.search("egg").foods.first()
        val state = egg.states.first { it.label == "Poached" }
        val large = Portion.initial(egg, StateKind.Uncooked).copy(state = state, quantity = 3.0)
        repeat(2) { database.diary().insert(large.toEntry(LocalDate.of(2026, 12, 20), 1)) }
        check("eggs" to "3 medium egg of egg (poached)", "2 eggs" to "2 medium egg of egg (poached)")

        val oat = foods.search("oat milk").foods.first()
        repeat(3) { database.diary().insert(Portion.initial(oat, StateKind.Uncooked).toEntry(LocalDate.of(2026, 12, 18 + it), 1)) }
        reader.forgetResults()
        assertEquals(oat.key, assertIs<ReadItem.Found>(read("milk").single()).portion.food.key)
    }

    @Test
    fun `every common name points to a food that exists`() = runBlocking {
        assertEquals(emptyList(), CommonNames.keys.filter { catalog.get(it) == null })
    }

    private fun checkIngredients(vararg expected: Pair<String, String>) = assertEquals(
        emptyList(),
        expected.mapNotNull { (line, wanted) -> runBlocking { reader.readIngredients(listOf(line)) }.items.joinToString("; ") { it.short() }.takeIf { it != wanted }?.let { "$line: $it" } },
    )

    @Test
    fun `ingredients of recipes are found with their raw weight`() = checkIngredients(
        "1 tbsp olive oil" to "1 tablespoon of olive oil",
        "500g lean beef mince" to "500 g beef mince, lean 5% fat (raw)",
        "1 large onion, finely chopped" to "1 large onion of onions (raw)",
        "2 garlic cloves, crushed" to "2 clove of garlic",
        "2 x 400g tins chopped tomatoes" to "800 g chopped tomatoes, canned",
        "400g can red kidney beans, drained and rinsed" to "240 g kidney beans (canned, drained)",
        "1 red pepper, deseeded and diced" to "1 whole pepper of red pepper (raw)",
        "1 heaped tsp hot chilli powder" to "1 heaped teaspoon of hot chilli powder",
        "1 tsp ground cumin" to "1 teaspoon of ground cumin",
        "2 tbsp tomato purée" to "2 tablespoon of tomato puree",
        "1 beef stock cube" to "1 cube of stock cube",
        "300ml hot chicken stock" to "300 g stock, ready made",
        "200g long grain rice" to "200 g white rice, long grain (dry)",
        "4 skinless, boneless chicken breasts (about 600g)" to "600 g chicken breast, skinless (raw)",
        "250g plain flour, plus extra for dusting" to "250 g plain flour",
        "100g unsalted butter, softened" to "100 g butter",
        "2 large free-range eggs, beaten" to "2 large egg of egg (raw)",
        "150g caster sugar" to "150 g white sugar",
        "1 tsp baking powder" to "1 teaspoon of baking powder",
        "250ml semi-skimmed milk" to "250 g milk, semi-skimmed",
        "juice of 1 lemon" to "35 g lemon juice, fresh",
        "thumb-sized piece ginger, grated" to "15 g ginger, fresh",
        "300g dried spaghetti" to "300 g spaghetti (dry)",
        "75g parmesan, finely grated" to "75 g parmesan",
        "150g smoked streaky bacon rashers, chopped" to "150 g streaky bacon (raw)",
        "2 carrots, peeled and chopped" to "2 medium carrot of carrots (raw)",
        "2 celery sticks, sliced" to "2 stick of celery (raw)",
        "1kg Maris Piper potatoes, peeled" to "1000 g potatoes, white (raw)",
        "2 tbsp soy sauce" to "2 tablespoon of soy sauce",
        "1 tbsp clear honey" to "1 tablespoon of honey",
        "200ml double cream" to "200 g double cream",
        "1 tbsp cornflour" to "1 tablespoon of cornflour",
        "2 tbsp vegetable or sunflower oil" to "2 tablespoon of vegetable oil",
        "100g mature cheddar, grated" to "100 g cheddar cheese",
        "4 salmon fillets (about 120g each)" to "480 g salmon fillet (raw)",
        "2 tbsp Thai green curry paste" to "2 tablespoon of thai curry paste",
        "150g green beans, trimmed" to "150 g green beans (raw)",
        "200g dark chocolate, melted" to "200 g dark chocolate",
        "1 tin chickpeas" to "240 g chickpeas (canned, drained)",
        "200g red lentils" to "200 g red lentils (dry)",
        "2 sweet potatoes" to "2 medium of sweet potato (raw)",
        "3 spring onions" to "3 spring onion of spring onions, bulbs and tops",
        "2 red chillies, deseeded" to "2 chilli of red chilli",
        "400g diced lamb" to "400 g lamb, stewing, lean and fat (raw)",
        "1 whole chicken (about 1.5kg)" to "1020 g whole roast chicken, with skin (raw)", "1 medium chicken" to "1020 g whole roast chicken, with skin (raw)",
        "500g chicken" to "500 g chicken breast, skinless (raw)",
        "500g pork shoulder" to "500 g pork, shoulder joint (collar), lean and fat (raw)",
        "2 tbsp crème fraîche" to "2 tablespoon of crème fraîche",
        "100g light brown soft sugar" to "100 g brown sugar",
        "375g pack ready-rolled puff pastry" to "375 g pastry, flaky/puff, retail (raw)",
        "1 egg yolk" to "1 egg yolk of egg yolk (raw)",
        "2 corn on the cob" to "2 cob, kernels only of corn on the cob (raw)",
        "200g cooked prawns" to "200 g prawns, small, cooked",
        "300g egg noodles" to "300 g egg noodles (dry)",
        "1 butternut squash" to "1 whole squash, peeled of butternut squash (raw)",
        "200g spinach" to "200 g spinach (raw)",
        "100g porridge oats" to "100 g porridge oats (dry)",
        "4 burger buns" to "4 medium roll of white roll, soft",
        "8 pork sausages" to "8 sausage, raw of pork sausages (raw)",
        "12 rashers streaky bacon" to "12 rasher, raw of streaky bacon (raw)",
        "200g basmati rice" to "200 g white rice, basmati (dry)",
        "1 leek, sliced" to "1 medium leek of leeks (raw)",
        "1 x 160g can tuna in spring water, drained" to "112 g tuna in brine, drained",
        "150g icing sugar" to "150 g white sugar",
        "half a white cabbage" to "0.5 whole cabbage of cabbage (raw)",
        "1 cauliflower, cut into florets" to "1 whole head of cauliflower (raw)",
        "1 lemon" to "35 g lemon juice, fresh",
        "150ml soured cream" to "150 g soured cream",
        "100g breadcrumbs" to "100 g white bread, sliced",
        "200ml vegetable stock" to "200 g stock, ready made",
        "7g sachet dried yeast" to "7 g yeast, dried",
        "3 tbsp Greek yogurt" to "3 tablespoon of greek yogurt",
        "200g smoked haddock" to "200 g haddock, flesh only, smoked (raw)",
        "half a savoy cabbage" to "0.5 whole cabbage of cabbage (raw)",
        "400g tin coconut milk" to "400 g coconut milk, retail",
        "400g tin tomatoes" to "400 g chopped tomatoes, canned",
        "1 pack of tofu (about 280g), drained" to "280 g tofu",
        "250g pouch cooked puy lentils" to "250 g green lentils (boiled)",
        "100g chorizo, sliced" to "100 g chorizo",
    )

    @Test
    fun `ingredients that shops sell ready to eat too are the dry ones`() = checkIngredients(
        "200g soba noodles" to "200 g soba noodles (dry)",
        "200g vermicelli noodles" to "200 g rice noodles (dry)",
        "100g polenta" to "100 g polenta (dry)",
        "200g puy lentils" to "200 g green lentils (dry)",
        "1 pouch puy lentils" to "250 g green lentils (boiled)",
        "8 chicken drumsticks" to "8 drumstick, raw, no bone of chicken drumsticks (raw)",
        "2 vegetable stock pots" to "2 pot of stock pot",
        "1 tbsp instant coffee" to "1 tablespoon of coffee, powder, instant",
    )

    @Test
    fun `ingredients that were taken for something else`() = checkIngredients(
        "6 quails' eggs" to "6 egg of quail egg (raw)",
        "100ml rice wine" to "100 g rice wine",
        "1 tbsp kecap manis" to "1 tablespoon of sweet soy sauce",
        "1 tsp Chinese five spice" to "1 teaspoon of chinese five spice",
        "1 tbsp doubanjiang" to "1 tablespoon of toban djan",
        "2 preserved lemons" to "2 lemon of preserved lemon",
        "1 ham hock" to "1 hock, no bone of ham hock",
        "1 whole sea bass" to "180 g sea bass fillet (raw)",
        "2 kaffir lime leaves" to "",
    )

    @Test
    fun `jars, cartons and loaves in recipes`() = checkIngredients(
        "1 jar passata" to "680 g passata",
        "1 jar roasted red peppers, drained" to "290 g roasted red peppers",
        "1 jar butter beans" to "420 g butter beans (canned, drained)",
        "1 x 190g jar pesto" to "190 g pesto, green",
        "1 carton chopped tomatoes" to "390 g chopped tomatoes, canned",
        "1 loaf ciabatta" to "1 loaf of ciabatta",
        "half a loaf of sourdough" to "250 g sourdough bread",
    )

    @Test
    fun `ingredients that recipes don't weigh`() = checkIngredients(
        "1 stick butter" to "113 g butter",
        "1/3 cup butter" to "0.33 cup of butter",
        "4 lamb shanks" to "4 shank, raw, no bone of lamb shank (raw)",
        "2 ribeye steaks" to "2 steak, raw of ribeye steak (raw)",
        "8 chicken thighs" to "8 thigh, raw, no bone of chicken thighs, with skin (raw)",
        "8 boneless, skinless chicken thighs" to "8 boneless thigh of chicken thighs, skinless (raw)",
        "500g beef mince" to "500 g beef mince, 12% fat (raw)",
        "500g beef mince (20% fat)" to "500 g beef mince, standard (raw)",
        "1 lb ground beef (93% lean)" to "454 g beef mince, lean 5% fat (raw)",
        "2 heaped tsp cocoa powder" to "2 heaped teaspoon of cocoa powder",
        "1 level tsp baking powder" to "1 teaspoon of baking powder",
        "4 level tablespoons cornflour" to "4 tablespoon of cornflour",
        "6 sheets filo pastry" to "6 sheet of pastry, filo, retail (raw)",
        "1 tbsp cornflour mixed with 2 tbsp water" to "1 tablespoon of cornflour",
        "12 lasagne sheets" to "12 sheet of lasagne sheets (dry)",
        "1 bulb of garlic" to "1 bulb of garlic",
        "1 head of lettuce" to "1 whole lettuce of lettuce",
        "2 fennel bulbs" to "2 bulb of fennel, florence (raw)",
        "6 sun-dried tomatoes in oil" to "6 tomato of sundried tomatoes",
        "2 tins of tuna in sunflower oil" to "204 g tuna in oil, drained",
        "1 pint heavy cream" to "568 g double cream",
        "3/4 cup powdered sugar" to "90 g white sugar",
        "1/2 cup peanut butter" to "0.5 cup of peanut butter",
        "1 cup shredded cheddar" to "1 cup of cheddar cheese",
        "1 cup diced ham" to "1 cup of ham",
        "200g rice noodles" to "200 g rice noodles (dry)",
        "1 packet of jelly" to "1 packet of jelly, not made up",
        "1 block feta" to "200 g feta",
        "1 pouch cooked basmati rice" to "250 g white rice, basmati (boiled)",
        "4 brioche burger buns" to "4 bun of brioche bun",
        "3 green onions, sliced" to "3 spring onion of spring onions, bulbs and tops",
        "1 zucchini" to "1 medium courgette of courgette (raw)",
        "150g red lentils (or you can use a tin of green lentils)" to "150 g red lentils (dry)",
    )

    @Test
    fun `an ingredient is never what was eaten last, and its size is only guessed openly`() {
        val rice = runBlocking { foods.search("white rice, long grain") }.foods.first()
        val eaten = Portion.initial(rice, StateKind.Cooked).toEntry(LocalDate.of(2026, 12, 20), 3)
        runBlocking { repeat(3) { database.diary().insert(eaten) } }
        val read = runBlocking { reader.readIngredients(listOf("300g long grain rice", "1 small kohl rabi", "1 tsp of flurble", "salt, to taste", "500ml boiling water")) }
        assertEquals(listOf("300 g white rice, long grain (dry)", "100 g kohl rabi (raw)", "? flurble"), read.items.map { it.short() })
        assertEquals(listOf(false, true), read.items.filterIsInstance<ReadItem.Found>().map { it.isAmountGuessed })
        assertEquals(listOf("salt", "boiling water"), read.withoutEnergyWorthCounting)
    }

    @Test
    fun `whatever is typed or said is read, and never fails`() {
        val random = Random(20_261_225)
        val parts = listOf("ryż", "寿司", "коко", "карамел", "🍎", "é", "with", "some", "of", "the", "in my", "and", "for", "a", "half", "2", "80%", "roast", "fried", "pie", "sandwich", "chicken", "chi", "milk", "pan", "small", ",", "+", "'s")
        val typed = listOf("фізі коко карамел", "коко and карамел", "寿司 と 茶", "with some", "for the") + List(400) { List(random.nextInt(1, 6)) { parts.random(random) }.joinToString(" ") }
        val failures = typed.mapNotNull { said -> runCatching { read(said) }.exceptionOrNull()?.let { "“$said”: $it at ${it.stackTrace.first { line -> "calcounter" in line.className }}" } }
        assertEquals("", failures.joinToString("\n"))
    }
}
