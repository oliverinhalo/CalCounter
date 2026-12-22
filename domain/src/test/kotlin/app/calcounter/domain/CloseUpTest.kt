package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloseUpTest {
    @Test
    fun `the less closely a lens focuses, the more it zooms, within reason`() {
        val focusesAt10cm = CloseUp.zoom(nearestFocusDioptres = 10f, widthPerDistance = 1f)
        val focusesAt15cm = CloseUp.zoom(nearestFocusDioptres = 6.7f, widthPerDistance = 1f)
        assertEquals(1.43f, focusesAt10cm, 0.01f)
        assertTrue(focusesAt15cm > focusesAt10cm)
        assertEquals(2f, CloseUp.zoom(nearestFocusDioptres = 3f, widthPerDistance = 1f))
    }

    @Test
    fun `a lens that says nothing about itself, or already sees little, is left near its usual view`() {
        assertEquals(1.43f, CloseUp.zoom(null, null), 0.01f)
        assertEquals(1.43f, CloseUp.zoom(0f, 1f), 0.01f)
        assertEquals(1f, CloseUp.zoom(10f, 0.5f))
    }
}
