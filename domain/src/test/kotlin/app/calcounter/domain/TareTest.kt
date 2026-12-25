package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class TareTest {
    private fun after(vararg typed: String) = typed.fold(emptyList(), Tare::learn)
    private fun offered(typed: String, vararg before: String) = Tare.fitting(after(*before), typed).map { it.grams }

    @Test
    fun `a pan is offered once it was taken off`() {
        assertEquals(listOf(380.0), offered("900", "1250−380"))
        assertEquals(listOf(380.0), offered("900", "1250-380"))
        assertEquals(listOf(380.0), offered("1250−", "1250−380"))
        assertEquals(listOf(512.0, 380.0), offered("1400", "1250−380", "900−512"))
        assertEquals(listOf(380.0, 512.0), offered("1400", "1250−380", "900−512", "1000−380"))
    }

    @Test
    fun `only what is lighter than the typed weight is offered`() {
        for (typed in listOf("200", "380", "", "1250−380")) assertEquals(emptyList(), offered(typed, "1250−380"), typed)
    }

    @Test
    fun `left-overs and jars are offered only if the same weight comes again`() {
        assertEquals(emptyList(), offered("400", "250−40", "340−312"))
        assertEquals(listOf(40.0), offered("400", "250−40", "310−40"))
        assertEquals(emptyList(), offered("400", "250−2", "310−2"))
    }

    @Test
    fun `scales are a gram or two out`() {
        assertEquals(listOf(379.0), offered("900", "1250−380", "980−379"))
    }

    @Test
    fun `sums without anything taken off teach nothing`() {
        assertEquals(emptyList(), after("250", "3×35", "250+120", "", "250−", "100−380"))
        assertEquals(listOf(45.0, 380.0), after("1250−380−45").map { it.grams })
    }

    @Test
    fun `the pans used last are kept`() {
        val many = (1..20).map { "2000−${100 + 10 * it}" }.toTypedArray()
        assertEquals((20 downTo 9).map { 100.0 + 10 * it }, after(*many).map { it.grams })
        assertEquals(listOf(300.0, 290.0, 280.0), offered("900", *many))
    }
}
