package com.songsit.fuellogpro.data

import android.util.Base64
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class ReceiptScanResult(
    val date: String? = null,
    // Receipt/pump time as HH:mm (24-hour), when the image shows one.
    val time: String? = null,
    val liters: Double? = null,
    val pricePerLiter: Double? = null,
    val total: Double? = null,
    val station: String? = null,
    val title: String? = null,
    val amount: Double? = null,
    val odometer: Double? = null,
    // Sum of discount lines on a fuel receipt, in baht (positive number).
    val discount: Double? = null,
)

private val TIME_PATTERN = Regex("^([01]?\\d|2[0-3]):[0-5]\\d$")

/**
 * Calls the `scanReceipt` Cloud Function (functions/index.js), Claude/Anthropic-backed receipt
 * OCR. The Anthropic API key is
 * a server-side Secret the function reads via defineSecret('ANTHROPIC_API_KEY'); the app only
 * ever sends a base64 image to an authenticated callable and gets structured JSON back — no key
 * ever reaches the client. Requires the user to be signed in (the function itself rejects
 * unauthenticated calls); callers should fall back to on-device OcrRepository otherwise.
 */
class ClaudeOcrRepository {
    private val functions = FirebaseFunctions.getInstance("asia-southeast1")

    suspend fun scanReceipt(filePath: String, type: String): ReceiptScanResult? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = File(filePath).readBytes()
            val imageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val data = mapOf(
                "imageBase64" to imageBase64,
                "mediaType" to "image/jpeg",
                "type" to type,
            )
            val result = functions.getHttpsCallable("scanReceipt").call(data).await()
            @Suppress("UNCHECKED_CAST")
            val payload = result.data as? Map<String, Any?> ?: return@withContext null
            ReceiptScanResult(
                date = payload["date"] as? String,
                time = (payload["time"] as? String)?.trim()?.takeIf { TIME_PATTERN.matches(it) }?.padStart(5, '0'),
                liters = (payload["liters"] as? Number)?.toDouble(),
                pricePerLiter = (payload["pricePerLiter"] as? Number)?.toDouble(),
                total = (payload["total"] as? Number)?.toDouble(),
                station = payload["station"] as? String,
                title = payload["title"] as? String,
                amount = (payload["amount"] as? Number)?.toDouble(),
                odometer = (payload["odometer"] as? Number)?.toDouble(),
                discount = (payload["discount"] as? Number)?.toDouble()?.let { kotlin.math.abs(it) }?.takeIf { it > 0.0 },
            )
        }.getOrNull()
    }
}
