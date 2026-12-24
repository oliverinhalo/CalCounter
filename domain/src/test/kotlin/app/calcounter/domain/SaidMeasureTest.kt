package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SaidMeasureTest {
    private fun food(name: String, category: String = "X", isLiquid: Boolean = false, pack: Double? = null, pieces: String? = null) = Food(
        key = "off:1", name = name, category = category, states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(50.0, 1.0, 5.0, 1.0))), isLiquid = isLiquid, packGrams = pack,
        pieces = pieces.orEmpty().split("; ").filter { it.isNotEmpty() }.map { it.split("=").let { (label, grams) -> Piece(label, grams.toDouble()) } },
    )

    private fun Food.withKcal(kcal: Double) = copy(states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(kcal, 0.0, 0.0, 0.0))))

    private fun Food.having(said: String): String {
        val read = MealText.read(CommonNames.inFull(said).text).first().food()!!
        val counted = SaidMeasure.find(this, defaultState, read.amount, read.name, MeasureCatalog.forFood(this, defaultState)) ?: return "nothing"
        return "${Amounts.format(counted.quantity)} ${counted.measure.label}, ${Amounts.format(counted.grams)} g"
    }

    @Test
    fun `a can or a bottle is one that can be bought, and not a pack of eight`() {
        assertEquals("330 ml, 330 g", food("Cola", "P", isLiquid = true, pack = 2640.0).having("a can of cola"))
        assertEquals("1 Whole pack, 250 g", food("Energy drink", "P", isLiquid = true, pack = 250.0).having("a can of energy drink"))
        assertEquals("750 ml, 750 g", food("Merlot wine", "Q", isLiquid = true).having("a bottle of merlot wine"))
        assertEquals("330 ml, 330 g", food("Craft lager", "Q", isLiquid = true).having("a bottle of craft lager"))
        assertEquals("500 ml, 500 g", food("Golden ale", "Q", isLiquid = true).having("a bottle of golden ale"))
        assertEquals("440 ml, 440 g", food("Craft lager", "Q", isLiquid = true).having("a can of craft lager"))
    }

    @Test
    fun `a pizza is a large one unless it is called small`() {
        val pizza = food("Pizza", pieces = "Slice=100; Small whole pizza=170; Large whole pizza=400")
        assertEquals("1 Large whole pizza, 400 g", pizza.having("a pizza"))
        assertEquals("0.5 Large whole pizza, 200 g", pizza.having("half a pizza"))
        assertEquals("1 Large whole pizza, 400 g", pizza.having("12 inch pizza"))
        assertEquals("1 Small whole pizza, 170 g", pizza.having("a 7 inch pizza"))
        assertEquals("0.5 Whole pack, 175 g", food("Goodfella's margherita pizza", pack = 350.0).having("half a goodfella's margherita pizza"))
    }

    @Test
    fun `a few are some of them, not some helpings`() {
        val chips = food("Chips", pieces = "Medium portion=240; Chip=12")
        assertEquals("3 Chip, 36 g", chips.having("a few chips"))
        assertEquals("10 Chip, 120 g", chips.having("10 chips"))
        assertEquals("nothing", chips.having("a chips"), "a portion of them")
        assertEquals("1 Medium portion, 240 g", chips.having("medium chips"))
        assertEquals("nothing", food("Oven chips", pieces = "Chip=8").having("large oven chips"), "more than the usual helping of them")
        assertEquals("8 Almond, 9.6 g", food("Almonds", pieces = "Almond=1.2").having("a few almonds"))
        assertEquals("nothing", food("Baked beans", pieces = "Whole tin=415").having("a few baked beans"))
        assertEquals("nothing", food("Fries", pieces = "Medium fries=115").having("a few fries"))
        assertEquals("3 Pint, 1704 g", food("Lager", "Q", isLiquid = true, pieces = "Pint=568").having("a few lagers"))
        assertEquals(0.5, SaidMeasure.helpingsIn(MealText.read("a few fries").single().food()!!.amount))
    }

    @Test
    fun `several of a size are two at least, and a mini one is less than a usual one`() {
        assertEquals("2 Large egg, 114 g", food("Egg", pieces = "Medium egg=50; Large egg=57").having("large eggs"))
        assertEquals("1 Large egg, 57 g", food("Egg", pieces = "Medium egg=50; Large egg=57").having("large egg"))
        assertEquals("1 Large fries, 150 g", food("Fries", pieces = "Medium fries=115; Large fries=150").having("large fries"))
        val roll = food("Sausage roll", pieces = "Mini roll=15; Medium roll=60")
        assertEquals("3 Mini roll, 45 g", roll.having("mini sausage rolls"))
        assertEquals("1 Mini roll, 15 g", roll.having("a mini sausage roll"))
        assertEquals("22 g, 22 g", food("Mince pie", pieces = "Mince pie=55").having("a mini mince pie"))
        assertEquals("1 Slice, 90 g", food("Quiche", pieces = "Slice=90").having("a mini quiche"))
        assertEquals("1 Doughnut, 25 g", food("Mini doughnuts", pieces = "Doughnut=25").having("a mini doughnut"), "it's a mini one already")
    }

    @Test
    fun `spirits are poured by the measure, not by the glass`() {
        val whisky = food("Whisky", "Q", isLiquid = true, pieces = "Single=25; Double=50").withKcal(222.0)
        assertEquals("1 Double, 50 g", whisky.having("a glass of whisky"))
        assertEquals("1 Double, 50 g", whisky.having("a large whisky"))
        assertEquals("1 Single, 25 g", whisky.having("a small glass of whisky"))
        assertEquals("1 Glass, 75 g", food("Port", "Q", isLiquid = true, pieces = "Measure=50; Glass=75").withKcal(157.0).having("a glass of port"))
        assertEquals("1 Glass, 250 g", food("Ginger ale", "P", isLiquid = true).having("a glass of ginger ale"))
    }

    @Test
    fun `half a tub is half of all that's in it`() {
        val houmous = food("Houmous", pieces = "Quarter tub=50")
        assertEquals("1 Quarter tub, 50 g", houmous.having("quarter of a tub of houmous"))
        assertEquals("100 g, 100 g", houmous.having("half a tub of houmous"))
        assertEquals("200 g, 200 g", houmous.having("a tub of houmous"))
        assertEquals("250 g, 250 g", houmous.having("a 250g tub of houmous"))
        assertEquals("1 Half baguette, 100 g", food("Garlic bread", pieces = "Slice=20; Half baguette=100").having("half a garlic bread"))
    }

    @Test
    fun `a pack is all of it, in pieces where it has some`() {
        val ham = food("Ham", pieces = "Slice=25").copy(key = "cofid:ham")
        assertEquals("60 g, 60 g", ham.having("half a pack of ham"))
        assertEquals("2 Slice, 50 g", ham.having("2 slices of ham"))
        assertEquals("3 Crumpet, 150 g", food("Crumpets", pieces = "Crumpet=50").copy(key = "cofid:crumpets").having("half a pack of crumpets"))
        val cheesecake = food("Cheesecake", pieces = "Slice=110").copy(key = "cofid:cheesecake")
        assertEquals("300 g, 300 g", cheesecake.having("half a cheesecake"))
        assertEquals("1 Slice, 110 g", cheesecake.having("a slice of cheesecake"))
    }

    @Test
    fun `six nuggets aren't six portions of nine`() {
        val nuggets = food("Chicken McNuggets", pieces = "Portion of 6=66; Portion of 9=99; McNugget=11")
        assertEquals("6 McNugget, 66 g", nuggets.having("6 nuggets from mcdonalds"))
        assertEquals("1 McNugget, 11 g", nuggets.having("1 mcnugget"))
    }

    @Test
    fun `a finger is one, although a bar has four of them`() {
        val wafer = food("Chocolate wafer biscuit, Kit Kat type", pieces = "Finger=10.5; Two fingers=21; Four fingers=42")
        assertEquals("2 Finger, 21 g", wafer.having("2 fingers of kit kat"))
        assertEquals("4 Finger, 42 g", wafer.having("4 finger kit kat"))
    }

    @Test
    fun `cups have the size that was said, and extra large is the largest there is`() {
        val latte = food("Latte", "P", isLiquid = true, pieces = "Small cup=240; Large cup=470; Extra large cup=590")
        assertEquals("1 Extra large cup, 590 g", latte.having("a venti latte"))
        assertEquals("1 Large cup, 470 g", latte.having("a large latte"))
        assertEquals("1 Large cup, 470 g", latte.copy(pieces = latte.pieces.dropLast(1)).having("an extra large latte"))
    }

    @Test
    fun `what is carved or served with a spoon was cooked before`() {
        fun raw(name: String, category: String, vararg cooked: String) = Food(
            key = "staple:x", name = name, category = category,
            states = listOf(FoodState("Raw", StateKind.Uncooked, Nutrients(100.0, 24.0, 0.0, 1.0))) + cooked.map { FoodState(it, StateKind.Cooked, Nutrients(150.0, 34.0, 0.0, 2.0)) },
        )
        val turkey = raw("Turkey breast", "MCO", "Grilled", "Roasted")
        assertEquals("Roasted", SaidMeasure.stateWhenServed("slice", turkey)?.label)
        assertEquals("Boiled", SaidMeasure.stateWhenServed("slice", raw("Gammon", "MAA", "Boiled"))?.label)
        assertEquals(null, SaidMeasure.stateWhenServed(null, turkey))
        assertEquals(null, SaidMeasure.stateWhenServed("slice", food("Christmas cake")))
    }
}
