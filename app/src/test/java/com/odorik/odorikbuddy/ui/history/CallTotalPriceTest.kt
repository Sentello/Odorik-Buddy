package com.odorik.odorikbuddy.ui.history

import com.odorik.odorikbuddy.model.HistoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallTotalPriceTest {

    @Test
    fun `forwarded incoming call costs what its leg cost`() {
        // Seen 2026-12-04: incoming part free, the leg to a mobile 0.0688 Kč.
        val call = HistoryItem(id = "829604228", direction = "in", price = 0.0)
        val leg = HistoryItem(id = "829604229", direction = "redirected", redirectionParentId = "829604228", price = 0.0688)
        assertEquals(0.0688, callTotalPrice(call, listOf(leg)), 1e-9)
    }

    @Test
    fun `call without legs keeps its own price`() {
        val call = HistoryItem(id = "1", direction = "out", price = 0.0417)
        assertEquals(0.0417, callTotalPrice(call, emptyList()), 1e-9)
    }

    @Test
    fun `every leg adds to the call`() {
        val call = HistoryItem(id = "1", direction = "in", price = 0.1)
        val legs = listOf(
            HistoryItem(id = "2", direction = "redirected", redirectionParentId = "1", price = 0.5),
            HistoryItem(id = "3", direction = "redirected", redirectionParentId = "1", price = 0.25)
        )
        assertEquals(0.85, callTotalPrice(call, legs), 1e-9)
    }

    private fun leg(id: String, price: Double) =
        HistoryItem(id = id, direction = "redirected", redirectionParentId = "1", price = price)

    @Test
    fun `only paid leg of a free incoming call shows no price of its own`() {
        val call = HistoryItem(id = "1", direction = "in", price = 0.0)
        val paid = leg("2", 0.0688)
        assertTrue(legCarriesWholePrice(call, listOf(paid), paid))
    }

    @Test
    fun `legs keep their share when the price is split`() {
        val freeCall = HistoryItem(id = "1", direction = "in", price = 0.0)
        val a = leg("2", 0.5)
        val b = leg("3", 0.25)
        assertFalse(legCarriesWholePrice(freeCall, listOf(a, b), a))

        val paidCall = HistoryItem(id = "1", direction = "in", price = 0.1)
        assertFalse(legCarriesWholePrice(paidCall, listOf(a), a))
    }

    @Test
    fun `free leg never counts as carrying the price`() {
        val call = HistoryItem(id = "1", direction = "in", price = 0.0)
        val free = leg("2", 0.0)
        assertFalse(legCarriesWholePrice(call, listOf(free), free))
    }

    @Test
    fun `forwarded call shows the paid leg's rate`() {
        // Seen 2026-12-04: incoming part 0 Kč/min, the leg to a mobile 0.59 Kč/min.
        val call = HistoryItem(id = "1", direction = "in", price = 0.0, pricePerMinute = 0.0)
        val paid = leg("2", 0.0688).copy(pricePerMinute = 0.59)
        assertEquals(0.59, callPricePerMinute(call, listOf(paid))!!, 1e-9)
    }

    @Test
    fun `split price keeps the call's own rate`() {
        val call = HistoryItem(id = "1", direction = "in", price = 0.0, pricePerMinute = 0.0)
        val a = leg("2", 0.5).copy(pricePerMinute = 0.59)
        val b = leg("3", 0.25).copy(pricePerMinute = 0.25)
        assertEquals(0.0, callPricePerMinute(call, listOf(a, b))!!, 1e-9)
    }
}
