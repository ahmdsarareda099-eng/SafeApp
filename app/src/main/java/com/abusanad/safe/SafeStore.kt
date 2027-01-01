package com.abusanad.safe

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Payment(
    val id: String = UUID.randomUUID().toString(),
    val amountMinor: Long,
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String = ""
)

data class DebtEntry(
    val id: String = UUID.randomUUID().toString(),
    val personName: String,
    val currency: String, // "USD" or "SYP"
    val direction: String, // "FOR_ME" or "ON_ME"
    val amountMinor: Long,
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    val payments: MutableList<Payment> = mutableListOf()
) {
    fun paidMinor(): Long = payments.sumOf { it.amountMinor }
    fun remainingMinor(): Long = (amountMinor - paidMinor()).coerceAtLeast(0L)
    fun isSettled(): Boolean = remainingMinor() == 0L
}

data class PersonSummary(
    val name: String,
    val forMeUsd: Long,
    val onMeUsd: Long,
    val forMeSyp: Long,
    val onMeSyp: Long,
    val entryCount: Int,
    val lastDate: Long
) {
    val netUsd: Long get() = forMeUsd - onMeUsd
    val netSyp: Long get() = forMeSyp - onMeSyp
}

object SafeFmt {
    private val sySymbols = DecimalFormatSymbols(Locale.US)
    private val intFmt = DecimalFormat("#,###", sySymbols)
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun money(minor: Long, currency: String): String {
        val abs = kotlin.math.abs(minor)
        val sign = if (minor < 0) "-" else ""
        return if (currency == "USD") {
            val dollars = abs / 100
            val cents = abs % 100
            if (cents == 0L) "${sign}$${intFmt.format(dollars)}"
            else "${sign}$${intFmt.format(dollars)}.${cents.toString().padStart(2, '0')}"
        } else {
            "${sign}${intFmt.format(abs)} \u0644.\u0633"
        }
    }

    fun parseMinor(raw: String, currency: String): Long? {
        val clean = raw.trim().replace(",", "").replace(" ", "")
        if (clean.isEmpty()) return null
        return try {
            if (currency == "USD") {
                val bd = clean.toBigDecimal()
                if (bd <= java.math.BigDecimal.ZERO) null
                else bd.multiply(java.math.BigDecimal(100)).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
            } else {
                val v = clean.toBigDecimal().setScale(0, java.math.RoundingMode.HALF_UP).toLong()
                if (v <= 0L) null else v
            }
        } catch (_: Exception) {
            null
        }
    }

    fun date(millis: Long): String = dateFmt.format(Date(millis))
}

class SafeStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("safe_app_store", Context.MODE_PRIVATE)
    val entries: MutableList<DebtEntry> = mutableListOf()

    init {
        load()
    }

    var isDarkTheme: Boolean
        get() = prefs.getBoolean("is_dark", true)
        set(v) = prefs.edit().putBoolean("is_dark", v).apply()

    var salaryCurrency: String
        get() = if (prefs.getString("salary_curr", "USD") == "SYP") "SYP" else "USD"
        set(v) = prefs.edit().putString("salary_curr", if (v == "SYP") "SYP" else "USD").apply()

    var salaryMinor: Long
        get() = prefs.getLong("salary_minor", 0L).coerceAtLeast(0L)
        set(v) = prefs.edit().putLong("salary_minor", v.coerceAtLeast(0L)).apply()

    var rateSypPerUsd: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong("rate_syp", java.lang.Double.doubleToRawLongBits(142.13))
        ).let { if (it > 0.0 && !it.isNaN()) it else 142.13 }
        set(v) {
            val safe = if (v > 0.0 && !v.isNaN()) v else 142.13
            prefs.edit().putLong("rate_syp", java.lang.Double.doubleToRawLongBits(safe)).apply()
        }

    var autoUpdateRate: Boolean
        get() = prefs.getBoolean("auto_rate", true)
        set(v) = prefs.edit().putBoolean("auto_rate", v).apply()

    var rateBuy: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong("rate_buy", java.lang.Double.doubleToRawLongBits(142.0)))
        set(v) = prefs.edit().putLong("rate_buy", java.lang.Double.doubleToRawLongBits(v)).apply()

    var rateSell: Double
        get() = java.lang.Double.longBitsToDouble(prefs.getLong("rate_sell", java.lang.Double.doubleToRawLongBits(142.5)))
        set(v) = prefs.edit().putLong("rate_sell", java.lang.Double.doubleToRawLongBits(v)).apply()

    var rateLastFetchMs: Long
        get() = prefs.getLong("rate_fetch_ms", 0L)
        set(v) = prefs.edit().putLong("rate_fetch_ms", v).apply()

    var rateLastUpdated: String
        get() = prefs.getString("rate_updated", "") ?: ""
        set(v) = prefs.edit().putString("rate_updated", v).apply()

    fun convertMinor(minor: Long, fromCurr: String, toCurr: String): Long {
        if (fromCurr == toCurr) return minor
        val rate = java.math.BigDecimal.valueOf(rateSypPerUsd)
        return try {
            if (fromCurr == "USD") {
                java.math.BigDecimal(minor).divide(java.math.BigDecimal(100), 8, java.math.RoundingMode.HALF_UP)
                    .multiply(rate).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
            } else {
                java.math.BigDecimal(minor).divide(rate, 8, java.math.RoundingMode.HALF_UP)
                    .multiply(java.math.BigDecimal(100)).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
            }
        } catch (_: Exception) {
            0L
        }
    }

    fun hasPin(): Boolean = !prefs.getString("pin_hash", null).isNullOrEmpty()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        prefs.edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun clearPin() {
        prefs.edit().remove("pin_salt").remove("pin_hash").apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = prefs.getString("pin_salt", null) ?: return true
        val hashB64 = prefs.getString("pin_hash", null) ?: return true
        return try {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val expected = Base64.decode(hashB64, Base64.NO_WRAP)
            val actual = pbkdf2(pin, salt)
            actual.contentEquals(expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 12000, 256)
        val factory = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        } catch (_: Exception) {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        }
        return factory.generateSecret(spec).encoded
    }

    fun load() {
        entries.clear()
        val raw = prefs.getString("entries_json", "[]") ?: "[]"
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val payments = mutableListOf<Payment>()
                val pArr = o.optJSONArray("payments") ?: JSONArray()
                for (j in 0 until pArr.length()) {
                    val po = pArr.getJSONObject(j)
                    payments.add(
                        Payment(
                            id = po.optString("id", UUID.randomUUID().toString()),
                            amountMinor = po.optLong("amountMinor", 0L),
                            dateMillis = po.optLong("dateMillis", System.currentTimeMillis()),
                            note = po.optString("note", "")
                        )
                    )
                }
                entries.add(
                    DebtEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        personName = o.optString("personName", "").trim(),
                        currency = if (o.optString("currency") == "USD") "USD" else "SYP",
                        direction = if (o.optString("direction") == "ON_ME") "ON_ME" else "FOR_ME",
                        amountMinor = o.optLong("amountMinor", 0L),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        note = o.optString("note", ""),
                        payments = payments
                    )
                )
            }
        } catch (_: Exception) {
            entries.clear()
        }
    }

    fun save() {
        prefs.edit().putString("entries_json", exportJson()).apply()
    }

    fun exportJson(): String {
        val arr = JSONArray()
        for (e in entries) {
            val pArr = JSONArray()
            for (p in e.payments) {
                pArr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("amountMinor", p.amountMinor)
                        .put("dateMillis", p.dateMillis)
                        .put("note", p.note)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("personName", e.personName)
                    .put("currency", e.currency)
                    .put("direction", e.direction)
                    .put("amountMinor", e.amountMinor)
                    .put("dateMillis", e.dateMillis)
                    .put("note", e.note)
                    .put("payments", pArr)
            )
        }
        return arr.toString(2)
    }

    fun importJson(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        return try {
            val parsed = mutableListOf<DebtEntry>()
            if (text.startsWith("[")) {
                val arr = JSONArray(text)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("personName", "").trim()
                    val amount = o.optLong("amountMinor", 0L)
                    if (name.isEmpty() || amount <= 0L) continue
                    val pays = mutableListOf<Payment>()
                    val pArr = o.optJSONArray("payments") ?: JSONArray()
                    for (j in 0 until pArr.length()) {
                        val po = pArr.getJSONObject(j)
                        pays.add(Payment(
                            id = po.optString("id", UUID.randomUUID().toString()),
                            amountMinor = po.optLong("amountMinor", 0L),
                            dateMillis = po.optLong("dateMillis", System.currentTimeMillis()),
                            note = po.optString("note", "")
                        ))
                    }
                    parsed.add(DebtEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        personName = name,
                        currency = if (o.optString("currency") == "USD") "USD" else "SYP",
                        direction = if (o.optString("direction") == "ON_ME") "ON_ME" else "FOR_ME",
                        amountMinor = amount,
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        note = o.optString("note", ""),
                        payments = pays
                    ))
                }
            } else {
                // Legacy pfm_offline_v2 backup format
                val root = JSONObject(text)
                val personMap = mutableMapOf<String, String>()
                val personsArr = root.optJSONArray("persons") ?: JSONArray()
                for (i in 0 until personsArr.length()) {
                    val po = personsArr.getJSONObject(i)
                    val id = po.optString("id", "")
                    val name = po.optString("name", "").trim()
                    if (id.isNotEmpty() && name.isNotEmpty()) personMap[id] = name
                }
                val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val txArr = root.optJSONArray("transactions") ?: JSONArray()
                val debtMap = mutableMapOf<String, DebtEntry>()
                for (i in 0 until txArr.length()) {
                    val to = txArr.getJSONObject(i)
                    val type = to.optString("type", "")
                    if (type != "DEBT_TO_ME" && type != "DEBT_ON_ME") continue
                    val pid = to.optString("personId", "")
                    val name = personMap[pid] ?: continue
                    val amt = to.optLong("amountMinor", 0L)
                    if (amt <= 0L) continue
                    val dateStr = to.optString("date", "")
                    val ms = try { df.parse(dateStr)?.time ?: System.currentTimeMillis() } catch (_: Exception) { System.currentTimeMillis() }
                    val e = DebtEntry(
                        id = to.optString("id", UUID.randomUUID().toString()),
                        personName = name,
                        currency = if (to.optString("currency") == "SYP") "SYP" else "USD",
                        direction = if (type == "DEBT_ON_ME") "ON_ME" else "FOR_ME",
                        amountMinor = amt,
                        dateMillis = ms,
                        note = to.optString("description", "")
                    )
                    debtMap[e.id] = e
                    parsed.add(e)
                }
                val payArr = root.optJSONArray("payments") ?: JSONArray()
                for (i in 0 until payArr.length()) {
                    val po = payArr.getJSONObject(i)
                    val debt = debtMap[po.optString("transactionId", "")] ?: continue
                    val amt = po.optLong("amountMinor", 0L)
                    if (amt <= 0L) continue
                    val pDate = po.optString("paidAt", "")
                    val ms = try { df.parse(pDate)?.time ?: System.currentTimeMillis() } catch (_: Exception) { System.currentTimeMillis() }
                    debt.payments.add(Payment(amountMinor = amt, dateMillis = ms, note = po.optString("notes", "")))
                }
                root.optJSONObject("settings")?.let { st ->
                    val sal = st.optLong("salaryMinor", -1L)
                    if (sal >= 0L) {
                        salaryMinor = sal
                        salaryCurrency = if (st.optString("salaryCurrency", st.optString("baseCurrency")) == "SYP") "SYP" else "USD"
                    }
                }
                root.optJSONObject("ratesVsUSD")?.optDouble("SYP", 0.0)?.let { r ->
                    if (r > 0.0 && !r.isNaN()) rateSypPerUsd = r
                }
            }
            entries.clear()
            entries.addAll(parsed)
            save()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun summaries(filter: String = "ALL", query: String = ""): List<PersonSummary> {
        val q = query.trim().lowercase(Locale.getDefault())
        return entries
            .groupBy { it.personName.trim() }
            .filterKeys { it.isNotEmpty() && (q.isEmpty() || it.lowercase(Locale.getDefault()).contains(q)) }
            .map { (name, list) ->
                var fUsd = 0L; var oUsd = 0L; var fSyp = 0L; var oSyp = 0L
                for (e in list) {
                    val rem = e.remainingMinor()
                    if (e.currency == "USD") {
                        if (e.direction == "FOR_ME") fUsd += rem else oUsd += rem
                    } else {
                        if (e.direction == "FOR_ME") fSyp += rem else oSyp += rem
                    }
                }
                PersonSummary(name, fUsd, oUsd, fSyp, oSyp, list.size, list.maxOfOrNull { it.dateMillis } ?: 0L)
            }
            .filter {
                when (filter) {
                    "FOR_ME" -> it.netUsd > 0 || it.netSyp > 0
                    "ON_ME" -> it.netUsd < 0 || it.netSyp < 0
                    else -> true
                }
            }
            .sortedByDescending { it.lastDate }
    }

    fun buildPersonReport(name: String): String {
        val list = entries.filter { it.personName.equals(name, ignoreCase = true) }.sortedByDescending { it.dateMillis }
        val sb = StringBuilder()
        sb.append("Safe - \u0643\u0634\u0641 \u062D\u0633\u0627\u0628: ").append(name).append("\n")
        sb.append("\u0627\u0644\u062A\u0627\u0631\u064A\u062E: ").append(SafeFmt.date(System.currentTimeMillis())).append("\n")
        sb.append("----------------\n")
        var fUsd = 0L; var oUsd = 0L; var fSyp = 0L; var oSyp = 0L
        for (e in list) {
            val rem = e.remainingMinor()
            if (e.currency == "USD") {
                if (e.direction == "FOR_ME") fUsd += rem else oUsd += rem
            } else {
                if (e.direction == "FOR_ME") fSyp += rem else oSyp += rem
            }
            val dir = if (e.direction == "FOR_ME") "\u0644\u064A" else "\u0639\u0644\u064A\u0651"
            sb.append("[").append(SafeFmt.date(e.dateMillis)).append("] ")
                .append(dir).append(": ").append(SafeFmt.money(e.amountMinor, e.currency))
                .append(" | \u0627\u0644\u0645\u062A\u0628\u0642\u064A: ").append(SafeFmt.money(rem, e.currency))
            if (e.note.isNotEmpty()) sb.append(" (").append(e.note).append(")")
            sb.append("\n")
        }
        sb.append("----------------\n")
        sb.append("\u0627\u0644\u0635\u0627\u0641\u064A USD: ").append(SafeFmt.money(fUsd - oUsd, "USD")).append("\n")
        sb.append("\u0627\u0644\u0635\u0627\u0641\u064A SYP: ").append(SafeFmt.money(fSyp - oSyp, "SYP")).append("\n")
        sb.append("\u062A\u0645 \u062A\u0637\u0648\u064A\u0631\u0647 \u0628\u0648\u0627\u0633\u0637\u0629 \u0627\u0628\u0648 \u0633\u0646\u062F")
        return sb.toString()
    }
}
