package app.calcounter.domain

/** What should still be there of a dish that was made for several servings. */
data class Leftover(val cookedOn: Long, val servings: Double) {
    private fun isThereOn(day: Long): Boolean = servings >= LEAST_SERVINGS && day - cookedOn <= DAYS_KEPT

    class Helping(val day: Long, val servings: Double)

    companion object {
        private const val DAYS_KEPT = 4
        private const val LEAST_SERVINGS = 0.5
        private const val SEVERAL_SERVINGS = 2.0

        /** @param eaten oldest first. After a batch is finished or too old, the next helping is from a new one. */
        fun of(makes: Double, eaten: List<Helping>, today: Long): Leftover? {
            if (makes < SEVERAL_SERVINGS) return null
            val batch = eaten.fold(null as Leftover?) { last, helping ->
                val batch = last?.takeIf { it.isThereOn(helping.day) } ?: Leftover(helping.day, makes)
                batch.copy(servings = batch.servings - helping.servings)
            }
            return batch?.takeIf { it.isThereOn(today) }
        }
    }
}
