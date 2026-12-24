package app.calcounter.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeightAndExerciseTest {
    private val today = 20_000L

    /** Four weeks of weigh-ins that really change by [perDay], with [noise] kilograms of water and food on top. */
    private fun weighIns(perDay: Double, noise: Double, days: IntRange = 0..28, random: Random = Random(7)) =
        days.map { WeighIn(today - 28 + it, 80 + perDay * it + noise * (random.nextDouble() * 2 - 1)) }

    /** From before the weigh-ins, so that nothing has just begun. */
    private fun eaten(kcal: Double, days: IntRange = -7..27) = days.associate { today - 28 + it to kcal }

    @Test
    fun `weight reads the way scales show it`() {
        assertEquals("78.4 kg", WeightUnit.Kilograms.text(78.42))
        assertEquals("172.9 lb", WeightUnit.Pounds.text(78.42))
        assertEquals("12 st 4.9 lb", WeightUnit.Stones.text(78.42))
        assertEquals("12 st 0.0 lb", WeightUnit.Stones.text(167.99 / WeightUnit.POUNDS_PER_KG))
    }

    @Test
    fun `a change in stones is given in pounds until it is a stone`() {
        assertEquals("0.6 kg", WeightUnit.Kilograms.changeWithoutSign(-0.6))
        assertEquals("1.3 lb", WeightUnit.Stones.changeWithoutSign(-0.6))
        assertEquals("1 st 1.4 lb", WeightUnit.Stones.changeWithoutSign(7.0))
    }

    @Test
    fun `what is typed in any unit comes back the same`() {
        WeightUnit.entries.forEach { assertEquals(81.3, it.toKg(it.value(81.3)), 1e-9) }
    }

    @Test
    fun `the trend keeps close to the real weight through noisy days`() {
        val noisy = weighIns(perDay = -0.07, noise = 1.0)
        val trend = WeightTrend.of(noisy)
        val misses = trend.map { abs(it.kg - (80 - 0.07 * (it.day - today + 28))) }
        assertTrue(misses.average() < 0.25, "off by ${misses.average()}")
        assertTrue(misses.max() < 0.7, "at worst off by ${misses.max()}")
    }

    @Test
    fun `the trend doesn't lag behind a steady loss`() {
        val now = assertNotNull(WeightTrend.at(today, weighIns(perDay = -0.1, noise = 0.0)))
        assertEquals(77.2, now, 0.12)
    }

    @Test
    fun `one weigh-in is its own trend and two don't make it swing`() {
        assertEquals(80.0, WeightTrend.at(today, listOf(WeighIn(today, 80.0))))
        val after = assertNotNull(WeightTrend.at(today, listOf(WeighIn(today - 1, 80.0), WeighIn(today, 81.0))))
        assertEquals(80.5, after, 0.05)
        assertNull(WeightTrend.at(today, listOf(WeighIn(today - 60, 80.0))))
    }

    @Test
    fun `days until a goal weight, if it is being approached`() {
        assertEquals(50, WeightTrend.daysUntil(75.0, 80.0, perDay = -0.1))
        assertNull(WeightTrend.daysUntil(75.0, 80.0, perDay = 0.1))
        assertNull(WeightTrend.daysUntil(75.0, 80.0, perDay = -0.001))
    }

    @Test
    fun `what is burned follows from food and weight`() {
        // Half a kilogram a week is 550 kcal a day more than was eaten.
        val need = assertIs<EnergyNeed.Measured>(EnergyNeed.measure(weighIns(-0.5 / 7, noise = 0.8), eaten(1800.0), today))
        assertEquals(2350, need.kcal, need.margin.toDouble())
        assertTrue(need.margin <= 200, "margin ${need.margin}")
        assertEquals(28, need.days)
    }

    private fun assertEquals(expected: Int, actual: Int, tolerance: Double) = assertEquals(expected.toDouble(), actual.toDouble(), tolerance)

    @Test
    fun `half-logged days don't count as eating little`() {
        val patchy = eaten(2200.0) + listOf(3, 9, 15, 21).associate { today - 28 + it to 400.0 } + (today to 300.0)
        val need = assertIs<EnergyNeed.Measured>(EnergyNeed.measure(weighIns(0.0, noise = 0.0), patchy, today))
        assertEquals(2200, need.kcal)
    }

    @Test
    fun `too little to go on says how much is missing`() {
        assertEquals(EnergyNeed.NotYet(moreWeighIns = 8, moreLoggedDays = 21, isSettling = true), EnergyNeed.measure(emptyList(), emptyMap(), today))
        val week = EnergyNeed.measure(weighIns(0.0, 0.0, 21..28), eaten(2000.0, 14..28), today)
        assertEquals(EnergyNeed.NotYet(moreWeighIns = 1, moreLoggedDays = 7), week)
        val unlogged = EnergyNeed.measure(weighIns(0.0, 0.0), eaten(2000.0, -7..9), today)
        assertEquals(EnergyNeed.NotYet(moreWeighIns = 0, moreLoggedDays = 11), unlogged)
        val begunYesterday = EnergyNeed.measure(weighIns(0.0, 0.0), eaten(2000.0, 27..28), today)
        assertEquals(EnergyNeed.NotYet(moreWeighIns = 8, moreLoggedDays = 20, isSettling = true), begunYesterday)
    }

    @Test
    fun `water lost at the start of a diet isn't taken for energy burned`() {
        val burned = 2350.0
        for (begun in listOf(0, 7)) {
            val onDiet = (begun..28).map { day ->
                val water = 1.8 * (1 - exp(-(day - begun) / 3.0))
                WeighIn(today - 28 + day, 80 - 0.5 / 7 * (day - begun) - water)
            }
            val need = assertIs<EnergyNeed.Measured>(EnergyNeed.measure(onDiet, eaten(1800.0, begun..27), today))
            assertEquals(burned, need.kcal.toDouble(), 100.0, "begun ${28 - begun} days ago")
        }
    }

    @Test
    fun `a diary taken up again after a break begins anew`() {
        val today = 100L
        fun logged(vararg days: IntRange) = days.flatMap { it }.associate { it.toLong() to 2000.0 }
        assertEquals(null, EnergyNeed.settledFrom(emptyMap()))
        assertEquals(97, EnergyNeed.settledFrom(logged(90..100)))
        assertEquals(97, EnergyNeed.settledFrom(logged(65..80, 90..100)))
        assertEquals(72, EnergyNeed.settledFrom(logged(65..80, 87..100)), "a few days without don't change much")
        assertEquals(72, EnergyNeed.settledFrom(logged(65..100) + (60L to 0.0)), "a day without food isn't logged")
        assertIs<EnergyNeed.NotYet>(EnergyNeed.measure(emptyList(), logged(90..100), today))
    }

    @Test
    fun `figures nobody lives on are not reported`() {
        assertEquals(EnergyNeed.Unclear, EnergyNeed.measure(weighIns(0.0, 0.0), eaten(600.0), today))
        assertEquals(EnergyNeed.Unclear, EnergyNeed.measure(weighIns(0.0, noise = 6.0), eaten(2000.0), today))
    }

    @Test
    fun `goals from a measured need`() {
        val goals = GoalCalculator.suggest(burnedInADay = 2350.0, weightKg = 80.0, pace = Pace.Lose, sex = Sex.Male)
        assertEquals(1800, goals.kcal)
        assertEquals(144, goals.protein)
        assertEquals(1200, GoalCalculator.suggest(burnedInADay = 1500.0, weightKg = 50.0, pace = Pace.LoseFaster, sex = null).kcal)
        assertEquals(1500, GoalCalculator.suggest(burnedInADay = 1900.0, weightKg = 60.0, pace = Pace.LoseFaster, sex = Sex.Male).kcal)
    }

    @Test
    fun `exercise counts only what it adds to resting`() {
        // Running at 8 MET for half an hour, of which one MET would have been burned anyway.
        assertEquals(7 * 80 * 0.5, Exercise.Running.extraKcal(minutes = 30.0, kg = 80.0), 1e-9)
    }

    private fun workout(id: String, source: String, from: Int, to: Int, active: Double? = null, total: Double? = null) =
        RecordedWorkout(id, source, Exercise.Running, from * 60_000L, to * 60_000L, active, total)

    @Test
    fun `resting is taken off a recorded total`() {
        assertEquals(300.0, workout("a", "watch", 0, 30, total = 340.0).extraKcal(kg = 80.0), 1e-9)
        assertEquals(300.0, workout("a", "watch", 0, 30, active = 300.0, total = 340.0).extraKcal(kg = 80.0), 1e-9)
        assertEquals(280.0, workout("a", "watch", 0, 30).extraKcal(kg = 80.0), 1e-9)
        assertEquals(280.0, workout("a", "watch", 0, 30, total = 44.0).extraKcal(kg = 80.0), 1e-9)
    }

    @Test
    fun `a workout two apps recorded counts once`() {
        val watch = workout("w", "watch", 0, 30, total = 340.0)
        val copy = workout("c", "phone", 1, 32)
        val later = workout("l", "phone", 60, 90)
        val again = workout("s", "watch", 10, 20)
        assertEquals(listOf(watch, later), RecordedWorkout.withoutRepeats(listOf(later, copy, watch)))
        assertEquals(2, RecordedWorkout.withoutRepeats(listOf(watch, again)).size)
    }
}
