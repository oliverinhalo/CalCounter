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
            "Tuna in brine, drained" to OwnPicture.TinnedFish, "Tuna steak" to FoodKind.Fish, "Cod in batter, chip shop" to OwnPicture.BatteredFish, "Salmon fish cakes" to OwnPicture.FishCake, "Baked beans on toast" to OwnPicture.BeansOnToast,
            "Scrambled eggs on toast" to OwnPicture.EggsOnToast, "Cheese on toast" to OwnPicture.CheeseOnToast, "Grapes, green" to OwnPicture.GreenGrapes, "Grapes, red" to FoodKind.Grapes, "Orange squash" to FoodKind.Juice,
            "Ribeye steak" to FoodKind.Steak, "Spare ribs, barbecue style" to OwnPicture.Ribs, "Smoked salmon and cream cheese bagel" to FoodKind.Bagel, "Macaroni cheese" to OwnPicture.MacaroniCheese, "Dough balls" to OwnPicture.Baguette,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (name, picture) -> FoodPicture.of(name).takeIf { it != picture }?.let { name to it } }.toMap())
    }

    @Test
    fun `the picture tells which weight is meant`() {
        val expected = mapOf(
            ("Rump steak, lean" to "Raw") to StatePicture.RawSteak, ("Rump steak, lean" to "Grilled") to FoodKind.Steak, ("White pasta" to "Dry") to StatePicture.DryPasta, ("White pasta" to "Boiled") to FoodKind.Pasta,
            ("Chicken breast, skinless" to "Raw") to StatePicture.RawChickenBreast, ("Chicken breast, skinless" to "Grilled") to OwnPicture.ChickenBreast, ("Egg" to "Raw") to StatePicture.WholeEgg, ("Egg" to "Boiled") to OwnPicture.BoiledEgg,
            ("Egg" to "Dry-fried") to FoodKind.Egg, ("Egg" to "Scrambled, no milk") to OwnPicture.ScrambledEgg, ("Potatoes, white" to "Raw") to FoodKind.Potato, ("Potatoes, white" to "Baked with skin") to OwnPicture.JacketPotato,
            ("Potatoes, white" to "Roasted in oil") to OwnPicture.RoastPotatoes, ("Potatoes, white" to "Boiled") to StatePicture.BoiledPotatoes, ("Beef burger" to "Raw") to StatePicture.RawPatty, ("Beef burger" to "Grilled") to StatePicture.Patty,
            ("Flame grilled burger" to null) to FoodKind.Burger, ("White bread, sliced" to "Toasted") to OwnPicture.Toast, ("White bread, sliced" to "Fresh") to FoodKind.Bread, ("Raw king prawns" to null) to StatePicture.RawPrawn,
            ("Smoked salmon" to null) to StatePicture.RawSalmon, ("Sun-dried tomato pasta" to null) to FoodKind.Pasta, ("Dried spaghetti" to "Boiled") to FoodKind.Pasta, ("Porridge oats" to "Made with water") to FoodKind.Oats,
        )
        assertEquals(emptyMap(), expected.mapNotNull { (food, picture) -> FoodPicture.of(food.first, state = food.second).takeIf { it != picture }?.let { food to it } }.toMap())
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
