package app.calcounter.domain

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class FoodPictureTest {
    @Test
    fun `the last word says what a food is`() {
        val expected = mapOf(
            "Chicken pie" to FoodPicture.Pie, "Apple" to FoodPicture.Apple, "Apple pie" to FoodPicture.Pie, "Apple juice" to FoodPicture.Juice, "Peanut butter" to FoodPicture.PeanutButter,
            "Egg fried rice, takeaway" to FoodPicture.Rice, "Fish cakes" to FoodPicture.Fish, "Fish fingers" to FoodPicture.Fish, "Sweet potato" to FoodPicture.SweetPotato, "Tomato soup, cream of" to FoodPicture.Soup,
            "Chocolate digestive" to FoodPicture.Biscuit, "Hot chocolate" to FoodPicture.Coffee, "Bacon, lettuce and tomato sandwich" to FoodPicture.Sandwich, "Tea with semi-skimmed milk" to FoodPicture.Tea,
            "Sardines in tomato sauce" to FoodPicture.Fish, "Tuna steak" to FoodPicture.Fish, "Chocolate brownies" to FoodPicture.Cake, "Sweet and sour chicken" to FoodPicture.Curry,
            "Black pepper" to FoodPicture.Seasoning, "Red pepper" to FoodPicture.Pepper, "Beanz Baked Beans in tomato sauce" to FoodPicture.Beans, "0% Fat Greek Yoghurt" to FoodPicture.Yogurt,
            "H J Heinz Beanz in a rich tomato sauce" to FoodPicture.Beans, "Lunch out" to FoodPicture.Plate,
            "7up Zero Sugar" to FoodPicture.Cola, "Muesli, no added sugar" to FoodPicture.Cereal, "Stonebaked pizza double cheese and ham" to FoodPicture.Pizza, "Pizza sauce" to FoodPicture.Sauce,
            "Olive oil & garlic" to FoodPicture.Oil, "Garlic" to FoodPicture.Garlic, "Ground cumin" to FoodPicture.Seasoning, "Onion salt" to FoodPicture.Seasoning, "Chorizo Mac & Cheese" to FoodPicture.Pasta,
            "Courgette, Feta & Pea Salad" to FoodPicture.Salad, "Egg Mayo & Cress on Malted Bread" to FoodPicture.Sandwich, "Jam sandwich biscuits" to FoodPicture.Biscuit, "Paneer Butter Masala" to FoodPicture.Curry,
            "McCrispy" to FoodPicture.Burger, "Chicken McNuggets" to FoodPicture.Breaded, "Meatball marinara (pork & beef) sub" to FoodPicture.Roll, "Oreo McFlurry" to FoodPicture.IceCream, "Steak bake" to FoodPicture.Pie, "Pasta bake" to FoodPicture.Pasta,
            "Butter chicken" to FoodPicture.Curry, "Saag aloo" to FoodPicture.Curry, "Duck pancake, filled" to FoodPicture.Wrap, "Doner meat" to FoodPicture.Steak, "Stollen" to FoodPicture.Cake,
            "Ice cream sandwich" to FoodPicture.IceCream, "Thai sweet chilli" to FoodPicture.Chilli, "Fizzy sweets" to FoodPicture.Sweets, "Porridge golden syrup flavour" to FoodPicture.Oats, "Cheese & onion flavour" to FoodPicture.Onion,
            "Masala dosa" to FoodPicture.Wrap, "Faggots in gravy" to FoodPicture.Mince, "Ice cream cone with a Flake" to FoodPicture.IceCream, "Crisp sandwich" to FoodPicture.Sandwich, "Curry goat" to FoodPicture.Curry,
            "Salt & vinegar" to FoodPicture.Crisps, "Sea salt and malt vinegar cashews" to FoodPicture.Nuts, "Thick White Toastie" to FoodPicture.Bread, "Ham & Cheese Toastie" to FoodPicture.Sandwich,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (name, picture) -> FoodPicture.of(name).takeIf { it != picture }?.let { name to it } }.toMap())
    }

    @Test
    fun `the food group decides when the name says nothing`() {
        assertEquals(FoodPicture.Chips, FoodPicture.of("Curly ones", "DAP"))
        assertEquals(FoodPicture.Potato, FoodPicture.of("King Edwards", "DAM"))
        assertEquals(FoodPicture.Plate, FoodPicture.of("Xyzzy", "X"))
    }

    @Test
    fun `every staple has its own drawing`() {
        val servedOnAPlainPlate = setOf("Bao bun, filled", "Gyoza")
        val names = File("../tools/staples.txt").readLines().filter { '|' in it && !it.startsWith("#") }.map { it.substringBefore(" |") }
        assertEquals(servedOnAPlainPlate, names.filter { FoodPicture.of(it) == FoodPicture.Plate }.toSet())
    }
}
