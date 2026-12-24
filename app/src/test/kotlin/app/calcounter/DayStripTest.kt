package app.calcounter

import app.calcounter.ui.diary.DAYS_IN_STRIP
import app.calcounter.ui.diary.firstDayInStrip
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DayStripTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val first = LocalDate.of(2026, 12, 19)

    @Test
    fun `today and the days just past are in one strip that ends with tomorrow`() {
        for (day in 0 until DAYS_IN_STRIP) assertEquals(first, firstDayInStrip(first.plusDays(day), today))
        assertEquals(today.plusDays(1), first.plusDays(DAYS_IN_STRIP - 1))
    }

    @Test
    fun `strips join without a gap in the past and in the future`() {
        assertEquals(first.minusDays(DAYS_IN_STRIP), firstDayInStrip(first.minusDays(1), today))
        assertEquals(first.minusDays(DAYS_IN_STRIP), firstDayInStrip(first.minusDays(DAYS_IN_STRIP), today))
        assertEquals(today.plusDays(2), firstDayInStrip(today.plusDays(2), today))
        assertEquals(today.plusDays(2), firstDayInStrip(today.plusDays(8), today))
    }
}
