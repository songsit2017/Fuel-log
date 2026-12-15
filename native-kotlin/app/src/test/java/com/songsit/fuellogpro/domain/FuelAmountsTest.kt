package com.songsit.fuellogpro.domain

import com.songsit.fuellogpro.domain.model.FuelEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelAmountsTest {
    @Test
    fun grossAmountAddsFlatDiscountBackOntoNetAmount() {
        val entry = entry(liters = 37.85, amount = 1_431.0, discountEnabled = true, discountAmount = 19.0)

        assertEquals(1_450.0, entry.grossAmount(), 0.001)
    }

    @Test
    fun grossAmountAddsPerLiterDiscountBackOntoNetAmount() {
        val entry = entry(liters = 40.0, amount = 1_480.0, discountEnabled = true, discountAmount = 0.5, discountPerLiter = true)

        assertEquals(1_500.0, entry.grossAmount(), 0.001)
    }

    @Test
    fun grossAmountIgnoresDisabledDiscount() {
        val entry = entry(liters = 30.0, amount = 1_000.0, discountEnabled = false, discountAmount = 19.0)

        assertEquals(1_000.0, entry.grossAmount(), 0.001)
    }

    @Test
    fun scanWithMisreadLitersKeepsPriceAndTotalAndRecomputesLiters() {
        // PT receipt: 37.85 L × 38.31 = 1,450.00, read as 22.45 L.
        val result = reconcileFuelScan(FuelScanValues(liters = 22.45, pricePerLiter = 38.31, total = 1_450.0, discount = null))

        assertEquals(37.85, result.liters!!, 0.01)
        assertEquals(38.31, result.pricePerLiter!!, 0.001)
        assertEquals(1_450.0, result.total!!, 0.001)
    }

    @Test
    fun pumpPhotoWithMisreadLitersIsReconciled() {
        // Pump display: 1,400.00 baht, 36.62 L, 38.23 baht/L, read as 11.93 L.
        val result = reconcileFuelScan(FuelScanValues(liters = 11.93, pricePerLiter = 38.23, total = 1_400.0, discount = null))

        assertEquals(36.62, result.liters!!, 0.01)
        assertEquals(38.23, result.pricePerLiter!!, 0.001)
    }

    @Test
    fun consistentScanIsLeftAlone() {
        val result = reconcileFuelScan(FuelScanValues(liters = 37.85, pricePerLiter = 38.31, total = 1_450.0, discount = null))

        assertEquals(37.85, result.liters!!, 0.0001)
        assertEquals(38.31, result.pricePerLiter!!, 0.0001)
        assertEquals(1_450.0, result.total!!, 0.0001)
    }

    @Test
    fun netTotalWithDiscountLineIsTurnedBackIntoGross() {
        val result = reconcileFuelScan(FuelScanValues(liters = 37.85, pricePerLiter = 38.31, total = 1_431.0, discount = 19.0))

        assertEquals(1_450.0, result.total!!, 0.001)
        assertEquals(37.85, result.liters!!, 0.01)
        assertEquals(19.0, result.discount!!, 0.001)
    }

    @Test
    fun implausiblePriceDerivedFromLitersIsDropped() {
        val result = reconcileFuelScan(FuelScanValues(liters = 22.45, pricePerLiter = null, total = 2_450.0, discount = null))

        assertNull(result.pricePerLiter)
        assertEquals(22.45, result.liters!!, 0.0001)
    }

    @Test
    fun missingTotalIsComputedFromLitersAndPrice() {
        val result = reconcileFuelScan(FuelScanValues(liters = 30.0, pricePerLiter = 40.0, total = null, discount = null))

        assertEquals(1_200.0, result.total!!, 0.001)
    }

    private fun entry(
        liters: Double,
        amount: Double,
        discountEnabled: Boolean,
        discountAmount: Double,
        discountPerLiter: Boolean = false,
    ) = FuelEntry(
        id = "1",
        vehicleId = "v",
        date = "2026-12-07",
        time = "17:46",
        odometerKm = 1_000.0,
        liters = liters,
        pricePerLiter = 38.31,
        amount = amount,
        fullTank = true,
        discountEnabled = discountEnabled,
        discountAmount = discountAmount,
        discountPerLiter = discountPerLiter,
    )
}
