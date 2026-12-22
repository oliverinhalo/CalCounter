package app.calcounter.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenMealTest {
    /** A Tuesday. */
    private val today = LocalDate.of(2026, 12, 22)

    /** "yesterday breakfast|two eggs" */
    private fun read(text: String) = with(SpokenMeal.read(text, today, listOf("Breakfast", "Lunch", "Dinner", "Snacks", "Post-gym"))) {
        val date = day?.let { "${today.toEpochDay() - it.toEpochDay()} ago" }
        listOfNotNull(listOfNotNull(date, meal).joinToString(" ").ifEmpty { null }, foods).joinToString("|")
    }

    private fun check(vararg expected: Pair<String, String>) =
        assertEquals(emptyList(), expected.mapNotNull { (text, wanted) -> read(text).takeIf { it != wanted }?.let { "$text: $it" } })

    @Test
    fun `the command is no food`() = check(
        "Cal add red apple" to "red apple", "add red apple" to "red apple", "Hey Google, cal add red apple" to "red apple", "Hey Bixby Cal-Add a banana" to "a banana",
        "call add two eggs" to "two eggs", "calad a banana" to "a banana", "cal ad an apple" to "an apple", "log a coffee please" to "a coffee", "add 200g chicken to my food diary" to "200g chicken",
        "Cal add 250 gram sirloin steak in frying pan with a large plate of chips" to "250 gram sirloin steak in frying pan with a large plate of chips",
        "red apple" to "red apple", "Open CalCounter and add toast" to "toast", "put a banana in CalCounter" to "a banana", "can you add an orange for me" to "an orange", "cal add" to "", "cal" to "",
    )

    @Test
    fun `foods that sound like a command stay whole`() = check(
        "calamari" to "calamari", "additional cheese" to "additional cheese", "callaloo" to "callaloo", "calzone" to "calzone", "logan berries" to "logan berries", "caldo verde" to "caldo verde",
    )

    @Test
    fun `the meal is where it goes`() = check(
        "add porridge for breakfast" to "Breakfast|porridge", "add chips to lunch" to "Lunch|chips", "add a yogurt to my snacks" to "Snacks|a yogurt", "a biscuit as a snack" to "snack|a biscuit",
        "for lunch I had soup and bread" to "Lunch|i had soup and bread", "cal add protein shake to post-gym" to "Post-gym|protein shake", "steak for dinner with chips" to "Dinner|steak with chips",
        "fish and chips for tea" to "dinner|fish and chips", "breakfast was two eggs" to "Breakfast|two eggs", "a sandwich at lunchtime" to "Lunch|a sandwich", "toast for brekkie" to "breakfast|toast",
    )

    @Test
    fun `foods named after a meal stay whole`() = check(
        "breakfast tea" to "breakfast tea", "english breakfast" to "english breakfast", "a breakfast muffin" to "a breakfast muffin", "add milk to tea" to "milk to tea", "tea with milk" to "tea with milk",
        "snack bar" to "snack bar", "sunday roast" to "sunday roast", "christmas dinner" to "christmas dinner",
    )

    @Test
    fun `the day can be another one`() = check(
        "add two eggs to yesterday's breakfast" to "1 ago Breakfast|two eggs", "pizza last night" to "1 ago dinner|pizza", "yesterday I had a curry" to "1 ago|i had a curry",
        "a croissant this morning" to "0 ago breakfast|a croissant", "soup yesterday for lunch" to "1 ago Lunch|soup", "a burger on Saturday" to "3 ago|a burger", "fish on Tuesday" to "0 ago|fish",
        "stew the day before yesterday" to "2 ago|stew", "chicken tonight" to "0 ago dinner|chicken", "overnight oats for tomorrow" to "-1 ago|overnight oats", "an apple today" to "0 ago|an apple", "an apple, just now" to "0 ago|an apple",
        "yesterday" to "1 ago|",
    )
}
