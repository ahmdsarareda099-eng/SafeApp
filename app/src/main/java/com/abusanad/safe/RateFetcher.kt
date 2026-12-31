package com.abusanad.safe

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object RateFetcher {
    private const val API_KEY = "fcbfa8f42890c9870503858e7fee7579"

    private fun getJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
            }
            if (conn.responseCode in 200..299) {
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun fetchUsdToSyp(): Double? {
        // 1. OpenExchangeRates
        getJson("https://openexchangerates.org/api/latest.json?app_id=$API_KEY&symbols=SYP")?.let { j ->
            val r = j.optJSONObject("rates")?.optDouble("SYP", 0.0) ?: 0.0
            if (r > 100.0 && !r.isNaN()) return r
        }
        // 2. CurrencyLayer
        getJson("https://api.currencylayer.com/live?access_key=$API_KEY&currencies=SYP&source=USD")?.let { j ->
            val r = j.optJSONObject("quotes")?.optDouble("USDSYP", 0.0) ?: 0.0
            if (r > 100.0 && !r.isNaN()) return r
        }
        // 3. CurrencyFreaks
        getJson("https://api.currencyfreaks.com/v2.0/rates/latest?apikey=$API_KEY&symbols=SYP")?.let { j ->
            val r = j.optJSONObject("rates")?.optString("SYP", "")?.toDoubleOrNull() ?: 0.0
            if (r > 100.0 && !r.isNaN()) return r
        }
        // 4. Public fallbacks
        getJson("https://open.er-api.com/v6/latest/USD")?.let { j ->
            val r = j.optJSONObject("rates")?.optDouble("SYP", 0.0) ?: 0.0
            if (r > 100.0 && !r.isNaN()) return r
        }
        getJson("https://api.exchangerate-api.com/v4/latest/USD")?.let { j ->
            val r = j.optJSONObject("rates")?.optDouble("SYP", 0.0) ?: 0.0
            if (r > 100.0 && !r.isNaN()) return r
        }
        return null
    }
}
