package app.calcounter.domain

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class FoodPictureTest {
    @Test
    fun `a food that looks unlike its kind has a picture of its own`() {
        val expected = mapOf(
            "Chicken breast, skinless" to OwnPicture.ChickenBreast, "Chicken drumsticks" to FoodKind.Chicken, "Breaded chicken breast" to FoodKind.Breaded, "Chicken breast sandwich" to FoodKind.Sandwich,
            "Doughnut, ring, iced" to OwnPicture.Doughnut, "Bagel" to FoodKind.Bagel, "Blueberry muffin" to OwnPicture.Muffin, "English muffin" to FoodKind.Roll, "Carrot cake" to FoodKind.Cake,
            "Waffle" to OwnPicture.Waffle, "Potato waffles" to FoodKind.Chips, "Pancake, sweet" to OwnPicture.Pancakes, "Duck pancake, filled" to FoodKind.Wrap, "Kiwi" to OwnPicture.Kiwi, "Watermelon" to FoodKind.Melon,
            "Lemonade" to OwnPicture.Lemonade, "Cola" to FoodKind.Cola, "Lime cordial" to FoodKind.Juice, "Peanut butter" to FoodKind.PeanutButter, "Olive oil" to FoodKind.Oil, "Popcorn chicken" to FoodKind.Breaded,
            "Doner kebab in pitta with salad" to FoodKind.Wrap, "Pitta bread, white" to OwnPicture.Naan, "Peppercorn cream sauce" to FoodKind.Sauce, "Double cream" to OwnPicture.Cream,
            "Iced latte with syrup" to OwnPicture.IcedCoffee, "Latte with syrup" to OwnPicture.Latte, "Coffee, black" to FoodKind.Coffee, "Prawn crackers" to FoodKind.Crisps, "Gyoza" to OwnPicture.Dumpling,
            "Fizzy Bears" to OwnPicture.GummyBears, "Marshmallows" to FoodKind.Sweets, "Vegetable medley" to FoodKind.Vegetables, "Vegetable soup" to FoodKind.Soup, "Colin the Caterpillar" to OwnPicture.Caterpillar,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (name, picture) -> FoodPicture.of(name).takeIf { it != picture }?.let { name to it } }.toMap())
    }

    @Test
    fun `every name leads to its picture`() {
        val lost = OwnPicture.entries.flatMap { picture -> picture.names.split('|').filter { FoodPicture.of(it) != picture } }
        assertEquals(emptyList(), lost)
    }

    @Test
    fun `no staple is served on an empty plate`() {
        val staples = File("../tools/staples.txt").readLines().filter { '|' in it && !it.startsWith("#") }.map { it.substringBefore(" |") }
        assertEquals(emptyList(), staples.filter { FoodPicture.of(it) == FoodKind.Plate })
    }
}
