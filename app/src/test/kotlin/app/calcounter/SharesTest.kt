package app.calcounter

import app.calcounter.ui.components.shares
import kotlin.test.Test
import kotlin.test.assertEquals

class SharesTest {
    @Test
    fun `choices are equally wide until a text needs more`() {
        assertEquals(listOf(100, 100, 100), shares(300, listOf(40..100, 30..30, 40..40)))
        assertEquals(listOf(160, 70, 70), shares(300, listOf(60..130, 40..40, 40..40)))
    }

    @Test
    fun `texts that don't fit on one line keep their words whole`() {
        assertEquals(listOf(50, 80, 90, 80), shares(300, listOf(50..50, 40..120, 90..90, 40..120)))
        assertEquals(listOf(100, 200), shares(300, listOf(200..200, 400..400)))
    }
}
