package app.calcounter

import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.settings.SettingsStore
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What someone in the UK gets who only names a food. The ranges are what such a helping usually has, and don't come from the app. */
@RunWith(RobolectricTestRunner::class)
class EverydayFoodsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val foods = FoodRepository(database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()))
    private val reader = MealReader(foods, SettingsStore(context))

    @AfterTest
    fun close() = database.close()

    private fun check(kcalByFood: String) {
        val wrong = kcalByFood.trim().split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { line ->
            val name = line.substringBeforeLast(' ')
            val (low, high) = line.substringAfterLast(' ').split('-').map { it.toDouble() }
            val items = runBlocking { reader.read(name) }
            val kcal = items.sumOf { if (it is ReadItem.Found) it.portion.nutrients.kcal else Double.NaN }
            if (kcal in low..high) null
            else "$name should have $low-$high kcal, not ${kcal.toInt()}: " + items.joinToString { if (it is ReadItem.Found) "${it.portion.grams.toInt()} g ${it.portion.food.brand.orEmpty()} ${it.portion.food.name}" else it.toString() }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun `fruit and vegetables`() = check(
        """
        apple 60-110, banana 85-120, orange 50-90, satsuma 20-45, grapes 45-80, strawberries 20-40, melon 30-60, pineapple 30-60, mango 60-130, pear 60-100, plum 15-35
        peach 35-60, nectarine 40-70, kiwi 25-45, cherries 35-80, a cherry 3-8, avocado 120-250, dates 80-160, raisins 70-110, dried apricots 40-90, prunes 40-90, 3 radishes 2-6, 2 peaches 70-120, lemon 5-20, fig 15-45
        potato 130-200, baked potato 180-300, mash 180-280, roast potatoes 180-320, chips 230-420, french fries 250-400, sweet potato 130-220, carrots 20-40, peas 45-80, sweetcorn 50-80
        broccoli 15-35, tomato 10-20, onion 20-40, red pepper 12-30, cauliflower cheese 150-300, coleslaw 70-150, side salad 10-40
        baked beans 150-200, chickpeas 110-180, kidney beans 100-170, houmous 130-200, onion bhaji 80-180
        """,
    )

    @Test
    fun `meat fish and eggs`() = check(
        """
        chicken 160-270, chicken breast 160-270, roast chicken 150-280, chicken nuggets 220-350, chicken kiev 250-380, turkey 120-200, turkey mince 150-300, mince 130-300, steak 250-500
        burger patty 230-400, beefburger 230-400, lamb 180-300, pork chop 150-300, ham 25-60, bacon 120-220, sausages 280-420, sausage 140-210, pork pie 350-600, sausage roll 180-400, cornish pasty 380-700
        scotch egg 230-320, hot dog 250-400, liver 150-300, duck 180-450, meatballs 130-350
        salmon 220-320, smoked salmon 80-120, tuna 90-160, tinned tuna 90-160, cod 80-130, battered cod 350-600, fish fingers 150-240, prawns 60-110, kippers 220-400, scampi 220-400, mackerel 200-350
        egg 65-90, eggs 130-180, fried egg 85-130, boiled egg 65-90, scrambled eggs 200-350, omelette 180-350
        """,
    )

    @Test
    fun `dairy bread and cereal`() = check(
        """
        milk 60-130, cheese 110-180, cheddar 110-180, stilton 100-150, greek yogurt 110-220, yogurt 80-160, butter 35-100, double cream 100-180, ice cream 80-200, custard 90-160
        bread 75-110, toast 75-130, bagel 200-290, croissant 200-290, crumpet 80-120, naan 280-420, pitta 130-180, wrap 150-230, scone 180-350, pancakes 180-300, hot cross bun 170-230, garlic bread 180-300
        cereal 130-190, weetabix 120-150, cornflakes 110-190, frosties 110-190, coco pops 110-190, porridge 140-220, granola 170-260, muesli 180-250
        rice 200-330, pasta 270-400, noodles 200-350, couscous 180-300, macaroni 270-400
        """,
    )

    @Test
    fun meals() = check(
        """
        pizza 450-750, lasagne 500-800, spaghetti bolognese 450-750, chilli con carne 220-400, mac and cheese 350-600, cottage pie 330-500, fish pie 230-450, curry 350-600, chicken tikka masala 400-650
        chow mein 400-700, sushi 200-350, kebab 500-800, big mac 480-560, whopper 580-700, beef stew 250-450, goulash 200-450, greek salad 120-300
        sandwich 250-450, ham sandwich 250-400, 2 ham sandwiches 500-800, cheese sandwich 350-480, bacon sandwich 300-480, cheese toastie 330-480, soup 90-250, tomato soup 90-250
        full english breakfast 750-1300, a fry up 750-1300, sunday roast 500-1000, roast beef dinner 450-1000, beans on toast 300-500, bangers and mash 450-750, fish and chips 800-1400
        jacket potato with cheese 280-450, chicken and rice 350-600
        """,
    )

    @Test
    fun `lunches and pub meals`() = check(
        """
        burger 430-600, 2 burgers 900-1200, burger and chips 650-950, burger without the bun 230-400, cheeseburger 500-700, bacon cheeseburger 580-780, veggie burger 350-500, fish burger 380-600
        blt 330-480, prawn sandwich 300-450, chicken and bacon sandwich 380-520, club sandwich 500-700, bacon and egg sandwich 400-550, jam sandwich 250-370, peanut butter sandwich 300-430
        cheese and tomato sandwich 330-480, cheese toastie 400-520, ham and cheese toastie 380-520, tuna melt 450-600, 2 slices of cheese on toast 380-500, steak sandwich 430-620, pulled pork sandwich 420-560
        chicken wrap 380-500, chicken caesar wrap 450-580, 2 chicken fajitas 480-680, chicken salad 220-380, chicken caesar salad 380-550, jacket potato with tuna mayo 400-600
        pasta with tomato sauce 380-540, pesto pasta 430-620, tuna pasta 550-780, spaghetti carbonara 550-780, pasta bake 450-650, chicken stir fry 300-450, prawn stir fry 180-300, vegetable stir fry 150-280
        ham egg and chips 450-650, hunters chicken 400-600, sausage casserole 480-680, chicken casserole 260-400, sweet potato fries 230-340, halloumi fries 330-450, boiled eggs and soldiers 260-380
        kit kat 200-225, 2 fingers of kit kat 95-115, a twix 230-260, 2 rice cakes 50-75, a cookie 150-210, a slice of apple pie 230-320, a muffin 300-380
        """,
    )

    @Test
    fun `made at home`() = check(
        """
        leftover chilli 250-600, leftover curry 350-650, leftover roast potatoes 150-400, homemade chilli 250-600, homemade lasagne 400-800, homemade soup 100-250, homemade pizza 400-1000, homemade burger 400-800
        banana bread 180-350, a slice of banana bread 180-350, homemade banana bread 180-350, scotch broth 150-300, steak and kidney pudding 350-550, coronation chicken 250-550
        a welsh cake 100-200, 2 welsh cakes 200-400, a macaroon 100-220, gingerbread 120-250, a brandy snap 40-90
        """,
    )

    @Test
    fun `christmas and parties`() = check(
        """
        christmas dinner 900-1400, christmas dinner with all the trimmings 900-1400, turkey dinner 900-1400, roast turkey 130-220, 3 slices of turkey 80-180, a slice of gammon 70-130, nut roast dinner 800-1300
        2 pigs in blankets 100-180, stuffing 120-200, 2 stuffing balls 120-200, roast parsnips 120-220, 6 sprouts 25-50, cranberry sauce 25-60, bread sauce 40-120, braised red cabbage 40-90
        christmas pudding 280-400, brandy butter 100-200, brandy sauce 120-240, a slice of christmas cake 220-300, a slice of panettone 280-450, a slice of stollen 200-300, stollen bites 70-300
        prawn cocktail 150-300, 2 blinis 70-130, 3 cocktail sausages 60-110, vol au vent 60-250, 3 cheese straws 130-180, half a baked camembert 300-420
        a glass of port 70-130, sherry 50-90, a glass of eggnog 150-300, mulled cider 100-220, advent calendar chocolate 15-30, cheeseboard 250-500
        """,
    )

    @Test
    fun takeaways() = check(
        """
        chicken jalfrezi 350-550, chicken madras 350-550, lamb bhuna 380-600, beef madras 400-700, butter chicken 400-650, prawn dhansak 280-480, chicken vindaloo 400-700, chicken tikka 280-480
        saag aloo 200-330, bombay potatoes 130-250, aloo gobi 120-250, tarka dal 150-300, chana masala 130-280, paneer tikka masala 400-650, garlic naan 350-480, peshwari naan 300-420, 2 seekh kebabs 180-300
        beef chow mein 400-650, special fried rice 420-650, 6 sweet and sour chicken balls 380-600, 4 chicken balls 250-450, chicken satay 200-400, chicken in black bean sauce 300-480, singapore noodles 400-650
        chinese curry 330-520, 4 duck pancakes 380-600, 4 salmon nigiri 160-240, chicken teriyaki 250-420
        doner meat 450-800, donner wrap 500-800, kebab and chips 1000-1700, doner meat and chips 1000-1500, falafel wrap 350-550, fish supper 800-1400
        """,
    )

    @Test
    fun `snacks and sweet things`() = check(
        """
        crisps 120-180, nuts 140-200, popcorn 70-200, chocolate 200-280, mars bar 200-240, snickers 215-260, kit kat 200-225, maltesers 170-200, creme egg 165-185, bounty 260-285, dairy milk 130-280
        biscuit 60-90, biscuits 120-180, digestive 60-170, jaffa cakes 80-100, a jaffa cake 38-50, shortbread 90-190, cookie 50-250, haribo 80-150, jelly 60-120
        cake 230-450, chocolate cake 280-450, brownie 200-350, flapjack 150-350, doughnut 190-300, cheesecake 300-450, apple crumble 250-450, trifle 200-320, mince pie 200-260, bakewell tart 170-220
        pavlova 180-350, treacle tart 280-420, rice pudding 130-250, fruit salad 60-130
        """,
    )

    @Test
    fun `protein and what else the health shelf sells`() = check(
        """
        protein bar 180-260, protein shake 140-260, a protein shake with milk 220-300, a protein shake with water 90-140, a scoop of whey 90-130, 2 scoops of protein powder 190-260, a protein yogurt 110-190
        skyr 80-130, kefir 100-170, overnight oats 300-550, protein pudding 130-190, beef jerky 80-140, biltong 70-120, kombucha 30-70, lentil crisps 80-120, veg crisps 110-160, a nakd bar 110-160
        2 energy balls 130-220, breakfast biscuits 100-260, a yakult 35-55, herbal tea 0-10
        """,
    )

    @Test
    fun `sold by many and listed in no food table`() = check(
        """
        passata 25-60, red leicester 100-150, halloumi fries 200-400, microwave rice 150-200, a pack of microwave rice 300-400, half a pack of microwave rice 150-200, choc ice 120-200
        american pancakes 200-350, turkey burger 130-220, rhubarb crumble 300-480, yum yum 180-300, macarons 120-220, jelly beans 80-150, root beer 100-180, gochujang 20-60
        black bean sauce 40-120, croutons 40-90, a few croutons 20-80, crispy onions 50-120, pretzels 100-150, beef meatballs 250-450, 2 dumplings 170-280, dumplings 170-280
        crackers and cheese 220-320, cottage cheese with pineapple 160-240, chilli con carne with rice 400-600
        """,
    )

    @Test
    fun `from the fish counter to the sweet shop`() = check(
        """
        crab 80-160, a tin of crab 60-140, a tin of salmon 150-270, a mozzarella ball 270-350, swiss cheese 75-120, philadelphia light 25-50, 2 slices of pepperoni 30-70, garlic butter 80-120
        peppercorn sauce 40-110, mushroom sauce 50-120, parsley sauce 50-110, blue cheese dip 80-160, tabbouleh 130-280, dolmades 200-420, jollof rice 300-500, peri peri chips 400-500
        banoffee pie 330-480, key lime pie 330-480, chocolate fudge cake 320-480, toffee apple 180-300, banana fritter 180-320, chia pudding 180-320, chewing gum 0-8, fried bread 140-250
        horlicks 170-260, ovaltine 170-260, babyccino 30-80, a can of monster 220-250, white monster 5-20, frijj 220-380, a flake 160-175, a bar of dairy milk 200-260, a dairy milk bar 200-260, a galaxy bar 210-250
        """,
    )

    @Test
    fun `from all over the world`() = check(
        """
        laksa 500-800, poutine 600-900, banh mi 450-700, a summer roll 60-130, 2 summer rolls 120-260, bulgogi 250-450, huevos rancheros 450-700, tortilla de patatas 120-280, smashed avocado on sourdough 220-420
        """,
    )

    @Test
    fun `boards and teas`() = check(
        """
        cream tea 700-1100, afternoon tea 900-1400, charcuterie board 350-700, ploughmans 700-1100, a marmite sandwich 250-360, a banana sandwich 320-450, 2 banana sandwiches 640-900
        """,
    )

    @Test
    fun `shared, tasted or nearly finished`() = check(
        """
        shared a pizza with my wife 400-600, a bottle of wine between 2 250-320, family bag of crisps between 4 150-250, a bite of cake 35-80, a sip of wine 8-25, a row of dairy milk 130-220
        half a tub of ben and jerrys 400-650, ben and jerrys cookie dough 180-280, most of a pizza 650-900, an entire bag of doritos 850-1150, double portion of rice 350-520
        """,
    )

    @Test
    fun `counted by the piece`() = check(
        """
        2 hash browns 130-230, 2 potato waffles 180-240, 6 gyoza 180-330, 8 dough balls 220-350, 6 chicken nuggets 240-330, 3 birds eye fish fingers 150-210, 3 pigs in blankets 130-240
        2 richmond sausages 250-320, 2 warburtons crumpets 130-220, 2 slices of hovis 170-240, 2 slices of warburtons toastie 180-240, 2 weetabix 120-140, 2 babybels 90-130, 4 stuffed olives 15-90
        3 ferrero rocher 205-235, 4 quality street 150-200, 4 squares of dairy milk 120-210, 5 jelly babies 80-110, 10 skittles 35-50, 2 bourbons 120-150, 2 jammie dodgers 145-170, 6 oreos 300-330
        3 mcvities digestives 200-230, 2 penguins 200-260, 10 pringles 85-120, 2 packets of crisps 240-360, a tin of heinz tomato soup 190-240
        10 smarties 35-55, a tube of smarties 150-190, 6 maltesers 50-75, a bag of maltesers 170-190, 2 after eights 60-80, 12 cashews 90-120, 6 walnut halves 100-140, 5 brazil nuts 130-190
        3 roast potatoes 350-480, a slice of yule log 200-300, 2 slices of christmas cake 440-560, 3 slices of pepperoni pizza 600-750, half a baguette 300-370, half a chicago town pizza 200-600
        """,
    )

    @Test
    fun `packs jars and weights on the pack`() = check(
        """
        half a pack of digestives 850-1000, a pack of crumpets 550-750, half a tub of houmous 300-420, half a jar of pesto 350-500, a punnet of strawberries 100-150, half a loaf of bread 850-1100, half a pack of bacon 250-450
        half a pack of mince 400-500, half a cheesecake 850-1200, half a quiche 450-700, a pack of ham 120-190, half a block of feta 230-320, a tub of cottage cheese 200-350, half a jar of pasta sauce 80-200
        a 330ml can of coke 130-145, 2 330ml cans of coke 260-290, a 45g bag of crisps 220-260, a 100g bar of dairy milk 500-550, a 12oz steak 400-700, 2 150g chicken breasts 310-360, a 250ml glass of wine 170-230
        """,
    )

    @Test
    fun `small things`() = check(
        """
        a squirt of ketchup 10-30, a smear of butter 20-45, a pat of butter 60-90, a splash of milk 5-25, an egg white 10-25, an egg yolk 45-75, 3 pickled onions 5-25, maple syrup 40-80
        a 99 with a flake 180-300, an ice cream cone 100-250, an ice lolly 40-90, a teacake 150-220, a potato scone 80-250, a kinder bueno 230-260, eton mess 250-500, a custard tart 200-350, spaghetti hoops 90-250
        a fried egg sandwich 280-450, a bacon bagel 250-450, tuna salad 200-400, masala dosa 250-500, curry goat 300-600, a halloumi salad 300-600, a slice of melon 25-60
        """,
    )

    @Test
    fun `drinks and what goes on top`() = check(
        """
        tea 10-35, coffee 10-35, black coffee 0-10, latte 80-200, flat white 40-130, hot chocolate 150-300, water 0-0, orange juice 60-120, coke 130-145, diet coke 0-5, lemonade 50-130, squash 0-80
        beer 150-240, pint of lager 150-240, wine 120-160, prosecco 80-110, vodka 50-60, gin and tonic 80-150, cider 180-270, baileys 130-180
        sugar 15-20, honey 40-70, jam 35-60, marmalade 35-60, peanut butter 85-130, nutella 75-120, mayonnaise 90-120, ketchup 10-25, olive oil 40-130, gravy 15-50, pesto 90-150, soy sauce 3-15
        """,
    )

    private fun checkFirst(foodByName: Map<String, String>) {
        val first = foodByName.mapValues { (name, _) -> runBlocking { foods.search(name) }.foods.first().let { listOfNotNull(it.brand, it.name).joinToString(" ") } }
        assertEquals(foodByName, first)
    }

    @Test
    fun `a name that many shops use begins with the food and not with one shop`() = checkFirst(
        mapOf(
            "fusilli" to "White pasta", "penne" to "White pasta", "passata" to "Passata", "macarons" to "Macarons", "pastrami" to "Pastrami",
            "gochujang" to "Gochujang", "pretzels" to "Pretzels", "tart" to "Custard tart", "pakora" to "Vegetable pakora", "back bacon" to "Back bacon",
        ),
    )

    @Test
    fun `british organic or sliced it is the same food`() = checkFirst(
        mapOf(
            "british chicken breast fillets" to "Chicken breast, skinless", "organic bananas" to "Banana", "scottish salmon fillets" to "Salmon fillet",
            "thick cut back bacon" to "Back bacon", "wafer thin ham" to "Ham", "sliced mushrooms" to "Mushrooms", "tuna in water" to "Tuna in brine, drained",
        ),
    )

    @Test
    fun `fresh isn't always the usual one`() = checkFirst(
        mapOf(
            "chilli" to "Chilli con carne", "fresh chilli" to "Red chilli", "tuna" to "Tuna in brine, drained", "fresh tuna" to "Tuna steak",
            "peas" to "Peas, frozen", "fresh peas" to "Peas, fresh", "mint" to "Peppermints", "fresh mint" to "Mint, fresh",
        ),
    )
}
