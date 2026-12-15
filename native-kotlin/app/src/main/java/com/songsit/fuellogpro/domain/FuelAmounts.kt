package com.songsit.fuellogpro.domain

import com.songsit.fuellogpro.domain.model.FuelEntry
import kotlin.math.abs

// A fill-up's stored `amount` is always the NET spend (what was actually paid, after any
// discount — see LocalFuelRepository.toEntity), while the add/edit form's "ราคารวม" field is the
// GROSS total that the discount gets subtracted from on save. Pre-filling that field from the net
// `amount` when editing made every save subtract the discount a second time (e.g. a receipt of
// 1,450 with a 19 baht discount was saved as 1,431, then re-saving the edit form turned it into
// 1,412). This gives the gross value the form expects back.
fun fuelDiscountTotal(discountEnabled: Boolean, discountAmount: Double, discountPerLiter: Boolean, liters: Double): Double {
    if (!discountEnabled || discountAmount <= 0.0) return 0.0
    return if (discountPerLiter) discountAmount * liters else discountAmount
}

fun FuelEntry.grossAmount(): Double =
    amount + fuelDiscountTotal(discountEnabled, discountAmount, discountPerLiter, liters)

data class FuelScanValues(
    val liters: Double?,
    val pricePerLiter: Double?,
    // Gross total before discount (liters × price per liter).
    val total: Double?,
    // Total discount in baht read off the receipt, if any.
    val discount: Double?,
)

// Retail fuel in Thailand sits well inside this range; anything outside it is a misread (e.g. a
// total divided by a wrongly-read liters value) rather than a real price.
private const val MIN_PLAUSIBLE_PRICE_PER_LITER = 15.0
private const val MAX_PLAUSIBLE_PRICE_PER_LITER = 80.0
// How far liters × price may drift from the total before one of the three readings is treated
// as wrong. Real receipts reconcile to within a few satang (at most ~1 baht when the pump rounds
// the total to whole baht), so this only catches misreads — and stays tighter than a typical
// discount line, so a net total can still be told apart from the gross one.
private const val RECONCILE_TOLERANCE = 0.003
private const val RECONCILE_MIN_BAHT = 1.0

private fun plausiblePrice(value: Double?) =
    value != null && value in MIN_PLAUSIBLE_PRICE_PER_LITER..MAX_PLAUSIBLE_PRICE_PER_LITER

private fun positive(value: Double?) = value?.takeIf { it > 0.0 && it.isFinite() }

private fun roughlyEqual(a: Double, b: Double) = abs(a - b) <= maxOf(abs(b) * RECONCILE_TOLERANCE, RECONCILE_MIN_BAHT)

/**
 * Makes an OCR'd fuel receipt self-consistent before it reaches the form.
 *
 * The form used to apply the scanned liters, price and total one after another through its
 * "any two fields derive the third" handlers, so a misread liters value (e.g. 22.45 instead of
 * 37.85) ended up overwriting a correctly-read price: 1,450 ÷ 22.45 = 64.59 baht/L. Liters is
 * the reading OCR gets wrong most often (small digits, three decimals), while price per liter and
 * the baht total are large, clean numbers, so when the three disagree the price and total win and
 * liters is recomputed from them.
 */
fun reconcileFuelScan(scan: FuelScanValues): FuelScanValues {
    var liters = positive(scan.liters)
    var price = positive(scan.pricePerLiter)
    var total = positive(scan.total)
    val discount = positive(scan.discount)

    // The model is asked for the gross total, but if it returned the net amount paid instead
    // (gross minus the discount line), put the discount back so the form's net comes out right.
    if (discount != null && total != null && liters != null && price != null) {
        val computed = liters * price
        if (!roughlyEqual(total, computed) && roughlyEqual(total + discount, computed)) {
            total += discount
        }
    }

    if (price != null && !plausiblePrice(price) && liters != null && total != null) {
        // Price itself was misread; liters × price can't be trusted to reconcile.
        price = null
    }

    when {
        price != null && total != null -> {
            val litersFromTotal = total / price
            if (liters == null || !roughlyEqual(liters * price, total)) liters = litersFromTotal
        }
        liters != null && total != null -> {
            val derived = total / liters
            price = if (plausiblePrice(derived)) derived else null
        }
        liters != null && price != null -> total = liters * price
    }

    return FuelScanValues(liters = liters, pricePerLiter = price, total = total, discount = discount)
}
