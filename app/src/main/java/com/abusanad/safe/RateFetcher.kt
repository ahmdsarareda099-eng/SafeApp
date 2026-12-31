package com.abusanad.safe

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SypRateQuote(
    val mid: Double,
    val buy: Double,
    val sell: Double,
    val updatedAt: String
)

object RateFetcher {
    private const val API_KEY = "spn_4XPiDgtn9chBralBYWyTwGX4bfOEP1zc"
    private const val ENDPOINT = "https://sypnow.com/api/v1/rates/latest?type=market&pair=USD_SYP"

    fun fetchUsdToSyp(): SypRateQuote? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
                setRequestProperty("X-API-Key", API_KEY)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val data = root.optJSONArray("data") ?: return null
                if (data.length() == 0) return null
                val item = data.getJSONObject(0)
                val mid = item.optDouble("mid", 0.0)
                val buy = item.optDouble("buy", mid)
                val sell = item.optDouble("sell", mid)
                val ts = item.optString("timestamp", root.optJSONObject("meta")?.optString("lastUpdated", "") ?: "")
                val cleanDate = if (ts.length >= 16) ts.substring(0, 10) + " " + ts.substring(11, 16) else SafeFmt.date(System.currentTimeMillis())
                if (mid > 0.0 && !mid.isNaN()) SypRateQuote(mid, buy, sell, cleanDate) else null
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
