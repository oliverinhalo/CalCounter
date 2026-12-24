package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class FoodKindTest {
    @Test
    fun `the last word says what a food is`() {
        val expected = mapOf(
            "Chicken pie" to FoodKind.Pie, "Apple" to FoodKind.Apple, "Apple pie" to FoodKind.Pie, "Apple juice" to FoodKind.Juice, "Peanut butter" to FoodKind.PeanutButter,
            "Egg fried rice, takeaway" to FoodKind.Rice, "Fish cakes" to FoodKind.Fish, "Fish fingers" to FoodKind.Fish, "Sweet potato" to FoodKind.SweetPotato, "Tomato soup, cream of" to FoodKind.Soup,
            "Chocolate digestive" to FoodKind.Biscuit, "Hot chocolate" to FoodKind.Coffee, "Bacon, lettuce and tomato sandwich" to FoodKind.Sandwich, "Tea with semi-skimmed milk" to FoodKind.Tea,
            "Sardines in tomato sauce" to FoodKind.Fish, "Tuna steak" to FoodKind.Fish, "Chocolate brownies" to FoodKind.Cake, "Sweet and sour chicken" to FoodKind.Curry,
            "Black pepper" to FoodKind.Seasoning, "Red pepper" to FoodKind.Pepper, "Beanz Baked Beans in tomato sauce" to FoodKind.Beans, "0% Fat Greek Yoghurt" to FoodKind.Yogurt,
            "H J Heinz Beanz in a rich tomato sauce" to FoodKind.Beans, "Lunch out" to FoodKind.Plate,
            "7up Zero Sugar" to FoodKind.Cola, "Muesli, no added sugar" to FoodKind.Cereal, "Stonebaked pizza double cheese and ham" to FoodKind.Pizza, "Pizza sauce" to FoodKind.Sauce,
            "Olive oil & garlic" to FoodKind.Oil, "Garlic" to FoodKind.Garlic, "Ground cumin" to FoodKind.Seasoning, "Onion salt" to FoodKind.Seasoning, "Chorizo Mac & Cheese" to FoodKind.Pasta,
            "Courgette, Feta & Pea Salad" to FoodKind.Salad, "Egg Mayo & Cress on Malted Bread" to FoodKind.Sandwich, "Jam sandwich biscuits" to FoodKind.Biscuit, "Paneer Butter Masala" to FoodKind.Curry,
            "McCrispy" to FoodKind.Burger, "Chicken McNuggets" to FoodKind.Breaded, "Meatball marinara (pork & beef) sub" to FoodKind.Roll, "Oreo McFlurry" to FoodKind.IceCream, "Steak bake" to FoodKind.Pie, "Pasta bake" to FoodKind.Pasta,
            "Butter chicken" to FoodKind.Curry, "Saag aloo" to FoodKind.Curry, "Duck pancake, filled" to FoodKind.Wrap, "Doner meat" to FoodKind.Steak, "Stollen" to FoodKind.Cake,
            "Ice cream sandwich" to FoodKind.IceCream, "Thai sweet chilli" to FoodKind.Chilli, "Fizzy sweets" to FoodKind.Sweets, "Porridge golden syrup flavour" to FoodKind.Oats, "Cheese & onion flavour" to FoodKind.Onion,
            "Masala dosa" to FoodKind.Wrap, "Faggots in gravy" to FoodKind.Mince, "Ice cream cone with a Flake" to FoodKind.IceCream, "Crisp sandwich" to FoodKind.Sandwich, "Curry goat" to FoodKind.Curry,
            "Dark chocolate 70% cocoa" to FoodKind.Chocolate, "100% cocoa powder" to FoodKind.Coffee, "Monster Munch" to FoodKind.Crisps, "Sushi roll, vegetable or California" to FoodKind.Sushi,
            "Salt & vinegar" to FoodKind.Crisps, "Sea salt and malt vinegar cashews" to FoodKind.Nuts, "Thick White Toastie" to FoodKind.Bread, "Ham & Cheese Toastie" to FoodKind.Sandwich,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (name, kind) -> FoodKind.of(name).takeIf { it != kind }?.let { name to it } }.toMap())
    }

    @Test
    fun `a hint counts when nothing else tells`() {
        val expected = mapOf(
            "Tropical Fruit Explosion" to FoodKind.Fruit, "Fruit bread" to FoodKind.Bread, "Impact Protein" to FoodKind.Supplement, "Protein chocolate bar" to FoodKind.Chocolate, "Chilled Protein, chocolate yogurt" to FoodKind.Yogurt,
            "Raspberry fizz" to FoodKind.Raspberry, "Berry Energy" to FoodKind.Blueberry, "Original Energy" to FoodKind.Cola, "Chocolat au lait" to FoodKind.Chocolate, "Pain au chocolat" to FoodKind.Croissant,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (name, kind) -> FoodKind.of(name).takeIf { it != kind }?.let { name to it } }.toMap())
        assertEquals(FoodKind.Milk, FoodKind.of("Protein Original", "BA"))
    }

    @Test
    fun `the food group decides when the name says nothing`() {
        assertEquals(FoodKind.Chips, FoodKind.of("Curly ones", "DAP"))
        assertEquals(FoodKind.Potato, FoodKind.of("King Edwards", "DAM"))
        assertEquals(FoodKind.Plate, FoodKind.of("Xyzzy", "X"))
    }
}
