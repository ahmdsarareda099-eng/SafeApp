package com.abusanad.safe

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var store: SafeStore
    private lateinit var rootFrame: FrameLayout
    private lateinit var auroraBg: AuroraBackgroundView
    private lateinit var contentHost: FrameLayout

    private var unlocked = false
    private var activeTab = "HOME" // HOME, DEBTS, RECORDS, SETTINGS, ADD_DEBT, PERSON
    private var selectedPerson = ""
    private var debtFilter = "ALL" // ALL, FOR_ME, ON_ME
    private var debtSort = "NEWEST" // NEWEST, AMOUNT, NAME
    private var debtSearch = ""
    private var recordCurrency = "ALL" // ALL, USD, SYP

    private val p: Palette get() = SafeTheme.get(store.isDarkTheme)
    private fun dp(v: Int): Int = SafeTheme.dp(this, v)
    private val rateFmt = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SafeStore(this)
        unlocked = !store.hasPin()

        rootFrame = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        auroraBg = AuroraBackgroundView(this)
        contentHost = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        rootFrame.addView(auroraBg, matchParent())
        rootFrame.addView(contentHost, matchParent())
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (activeTab) {
                    "ADD_DEBT", "PERSON" -> { activeTab = "DEBTS"; render() }
                    "DEBTS", "RECORDS", "SETTINGS" -> { activeTab = "HOME"; render() }
                    else -> finish()
                }
            }
        })

        render()
        if (store.autoUpdateRate) refreshRateAsync(silent = true, respectCache = true)
    }

    private fun applySystemBars() {
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg
        val ctrl = WindowInsetsControllerCompat(window, window.decorView)
        ctrl.isAppearanceLightStatusBars = !p.isDark
        ctrl.isAppearanceLightNavigationBars = !p.isDark
        auroraBg.palette = p
    }

    private fun render() {
        applySystemBars()
        contentHost.removeAllViews()
        if (!unlocked) { renderPinLock(); return }

        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val showNav = activeTab in listOf("HOME", "DEBTS", "RECORDS", "SETTINGS")
        if (showNav) shell.addView(buildTopBar())

        val bodyWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val bottomPad = if (activeTab in listOf("HOME", "DEBTS")) dp(88) else dp(28)
            setPadding(dp(16), dp(10), dp(16), bottomPad)
        }

        when (activeTab) {
            "DEBTS" -> buildDebtsTab(col)
            "RECORDS" -> buildRecordsTab(col)
            "SETTINGS" -> buildSettingsTab(col)
            "ADD_DEBT" -> buildAddDebtScreen(col)
            "PERSON" -> buildPersonScreen(col, selectedPerson)
            else -> buildHomeTab(col)
        }

        if (showNav) col.addView(creditFooter().apply { setPadding(0, dp(20), 0, dp(4)) })
        scroll.addView(col, matchParent())
        scroll.alpha = 0f
        scroll.animate().alpha(1f).setDuration(150).start()
        bodyWrap.addView(scroll, matchParent())

        if (activeTab in listOf("HOME", "DEBTS")) {
            val fab = primaryBtn("+ \u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646") {
                selectedPerson = ""
                activeTab = "ADD_DEBT"
                render()
            }
            val fabLp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                setMargins(dp(16), 0, dp(16), dp(16))
            }
            bodyWrap.addView(fab, fabLp)
        }

        shell.addView(bodyWrap)
        if (showNav) shell.addView(buildBottomNav())
        contentHost.addView(shell, matchParent())
    }

    private fun buildTopBar(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            val icon = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) }
            }
            addView(icon)
            val titleCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val pageTitle = when (activeTab) {
                "DEBTS" -> "\u0627\u0644\u062F\u064A\u0648\u0646"
                "RECORDS" -> "\u0627\u0644\u0633\u062C\u0644\u0627\u062A"
                "SETTINGS" -> "\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
                else -> "Safe"
            }
            titleCol.addView(TextView(this@MainActivity).apply {
                text = pageTitle
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
            })
            if (activeTab == "HOME") {
                titleCol.addView(TextView(this@MainActivity).apply {
                    text = "\u0625\u062F\u0627\u0631\u0629 \u0627\u0644\u062F\u064A\u0648\u0646 \u0627\u0644\u0634\u062E\u0635\u064A\u0629"
                    textSize = 11f
                    setTextColor(p.textSecondary)
                })
            }
            addView(titleCol)

            if (activeTab != "RECORDS") {
                addView(pillBtn("\u0627\u0644\u0633\u062C\u0644\u0627\u062A", p.textSecondary) {
                    activeTab = "RECORDS"; render()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
                })
            }
            if (activeTab != "SETTINGS") {
                addView(pillBtn("\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A", p.cyan) {
                    activeTab = "SETTINGS"; render()
                })
            }
        }
    }

    private fun buildBottomNav(): LinearLayout {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = SafeTheme.roundRect(p.navBg, p.stroke, dp(1), 0f)
            setPadding(dp(10), dp(8), dp(10), dp(12))
        }
        val tabs = listOf(
            "HOME" to "\u0627\u0644\u0631\u0626\u064A\u0633\u064A\u0629",
            "DEBTS" to "\u0627\u0644\u062F\u064A\u0648\u0646",
            "RECORDS" to "\u0627\u0644\u0633\u062C\u0644\u0627\u062A",
            "SETTINGS" to "\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
        )
        for ((key, label) in tabs) {
            val act = activeTab == key
            nav.addView(TextView(this).apply {
                text = label
                textSize = 12f
                typeface = if (act) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (act) Color.WHITE else p.textSecondary)
                background = if (act) SafeTheme.auroraButton(p, dp(13).toFloat()) else null
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener { if (activeTab != key) { activeTab = key; render() } }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        return nav
    }

    private fun totals(): LongArray {
        var fUsd = 0L; var oUsd = 0L; var fSyp = 0L; var oSyp = 0L
        for (e in store.entries) {
            val rem = e.remainingMinor()
            if (e.currency == "USD") {
                if (e.direction == "FOR_ME") fUsd += rem else oUsd += rem
            } else {
                if (e.direction == "FOR_ME") fSyp += rem else oSyp += rem
            }
        }
        return longArrayOf(fUsd, oUsd, fSyp, oSyp)
    }

    private fun buildHomeTab(col: LinearLayout) {
        val (fUsd, oUsd, fSyp, oSyp) = totals()

        // 1. Separated Currency Summary Cards (USD & SYP)
        col.addView(sectionLabel("\u0645\u0644\u062E\u0635 \u0627\u0644\u0648\u0636\u0639 \u0627\u0644\u0645\u0627\u0644\u064A"))
        col.addView(currencyDashboardCard("USD", fUsd, oUsd, "SYP"), mb(10))
        col.addView(currencyDashboardCard("SYP", fSyp, oSyp, "USD"), mb(14))

        // 2. SYPNow Exchange Rate Card
        val rateCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(18).toFloat())
            setPadding(dp(15), dp(13), dp(15), dp(13))
        }
        val rTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val rInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rInfo.addView(TextView(this).apply {
            text = "\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 (USD / SYP)"
            textSize = 11.5f
            setTextColor(p.textSecondary)
        })
        rInfo.addView(TextView(this).apply {
            text = "1 USD = ${rateFmt.format(store.rateSypPerUsd)} SYP"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.cyan)
            fontFeatureSettings = "tnum"
            setPadding(0, dp(2), 0, dp(2))
        })
        rTop.addView(rInfo)
        rTop.addView(pillBtn("\u062A\u062D\u062F\u064A\u062B", p.cyan) {
            refreshRateAsync(silent = false, respectCache = false)
        })
        rateCard.addView(rTop)
        val rBot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, 0) }
        rBot.addView(TextView(this).apply {
            text = if (store.rateLastUpdated.isNotEmpty()) "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${store.rateLastUpdated}" else "\u0627\u0644\u0633\u0639\u0631 \u0627\u0644\u0627\u0641\u062A\u0631\u0627\u0636\u064A \u0623\u0648 \u0627\u0644\u064A\u062F\u0648\u064A"
            textSize = 11f
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        rBot.addView(TextView(this).apply {
            text = "\u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A \u0645\u0646 SYPNow"
            textSize = 10.5f
            setTextColor(p.violet)
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sypnow.com")))
            }
        })
        rateCard.addView(rBot)
        col.addView(rateCard, mb(14))

        // 3. Salary & Obligations Card
        val base = store.salaryCurrency
        val totalObligations = store.convertMinor(oUsd, "USD", base) + store.convertMinor(oSyp, "SYP", base)
        val remaining = store.salaryMinor - totalObligations
        val pct = if (store.salaryMinor > 0L) ((totalObligations.toDouble() / store.salaryMinor.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0

        col.addView(sectionLabel("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0627\u0644\u0627\u0644\u062A\u0632\u0627\u0645\u0627\u062A"))
        val salCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(18).toFloat())
            setPadding(dp(15), dp(14), dp(15), dp(14))
            setOnClickListener { openFinanceSettingsDialog() }
        }
        val sGrid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sGrid.addView(miniStat("\u0627\u0644\u0631\u0627\u062A\u0628 \u0627\u0644\u0623\u0633\u0627\u0633\u064A", SafeFmt.money(store.salaryMinor, base), p.textPrimary),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sGrid.addView(miniStat("\u0627\u0644\u0645\u062A\u0628\u0642\u064A", SafeFmt.money(remaining, base), if (remaining < 0) p.red else p.green),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sGrid.addView(miniStat("\u0627\u0644\u0627\u0644\u062A\u0632\u0627\u0645\u0627\u062A", SafeFmt.money(totalObligations, base), p.red),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        salCard.addView(sGrid)

        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(6)) }
        pRow.addView(TextView(this).apply {
            text = "\u0646\u0633\u0628\u0629 \u0627\u0644\u0627\u0644\u062A\u0632\u0627\u0645\u0627\u062A \u0645\u0646 \u0627\u0644\u0631\u0627\u062A\u0628"
            textSize = 11.5f
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        pRow.addView(TextView(this).apply {
            text = "$pct%"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (pct >= 80) p.red else p.cyan)
        })
        salCard.addView(pRow)

        val track = FrameLayout(this).apply {
            background = SafeTheme.roundRect(p.chipBg, Color.TRANSPARENT, 0, dp(6).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
        }
        val fill = (pct / 100f).coerceIn(0f, 1f)
        if (fill > 0f) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(View(this).apply {
                background = if (pct >= 80) SafeTheme.roundRect(p.red, Color.TRANSPARENT, 0, dp(6).toFloat()) else SafeTheme.auroraButton(p, dp(6).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fill)
            })
            if (fill < 1f) row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fill) })
            track.addView(row, matchParent())
        }
        salCard.addView(track)
        col.addView(salCard, mb(14))

        // 4. Compact Preview of Active Debts
        val hRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        hRow.addView(TextView(this).apply {
            text = "\u0623\u062D\u062F\u062B \u0627\u0644\u062F\u064A\u0648\u0646"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        hRow.addView(TextView(this).apply {
            text = "\u0639\u0631\u0636 \u0627\u0644\u0643\u0644"
            textSize = 12f
            setTextColor(p.cyan)
            setOnClickListener { activeTab = "DEBTS"; render() }
        })
        col.addView(hRow)
        val preview = store.summaries("ALL", "").take(3)
        if (preview.isEmpty()) {
            col.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u062F\u064A\u0648\u0646 \u0645\u0633\u062C\u0644\u0629 \u062D\u0627\u0644\u064A\u0627\u064B"))
        } else {
            for (ps in preview) col.addView(personCard(ps), mb(8))
        }
    }

    private fun currencyDashboardCard(currency: String, forMe: Long, onMe: Long, otherCurrency: String): LinearLayout {
        val net = forMe - onMe
        val eqNet = store.convertMinor(net, currency, otherCurrency)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (p.isDark) intArrayOf(p.cardElevated, p.card) else intArrayOf(p.card, p.card)
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), p.stroke)
            }
            setPadding(dp(15), dp(14), dp(15), dp(14))

            val head = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(TextView(this@MainActivity).apply {
                text = if (currency == "USD") "\u0627\u0644\u062F\u0648\u0644\u0627\u0631 \u0627\u0644\u0623\u0645\u0631\u064A\u0643\u064A (USD)" else "\u0627\u0644\u0644\u064A\u0631\u0629 \u0627\u0644\u0633\u0648\u0631\u064A\u0629 (SYP)"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.cyan)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(this@MainActivity).apply {
                text = "\u0627\u0644\u0635\u0627\u0641\u064A"
                textSize = 11f
                setTextColor(p.textSecondary)
            })
            addView(head)

            val netRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                setPadding(0, dp(6), 0, dp(10))
            }
            netRow.addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(net, currency)
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (net > 0) p.green else if (net < 0) p.red else p.textPrimary)
                fontFeatureSettings = "tnum"
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            netRow.addView(TextView(this@MainActivity).apply {
                text = "\u2248 ${SafeFmt.money(eqNet, otherCurrency)}"
                textSize = 11.5f
                setTextColor(p.textSecondary)
                fontFeatureSettings = "tnum"
            })
            addView(netRow)

            val cols = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            cols.addView(miniStat("\u0645\u0633\u062A\u062D\u0642 \u0644\u064A", SafeFmt.money(forMe, currency), p.green),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            cols.addView(miniStat("\u0645\u0633\u062A\u062D\u0642 \u0639\u0644\u064A\u0651", SafeFmt.money(onMe, currency), p.red),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(cols)
        }
    }

    private fun buildDebtsTab(col: LinearLayout) {
        val search = styledInput("\u0628\u062D\u062B \u0639\u0646 \u0627\u0633\u0645...", InputType.TYPE_CLASS_TEXT).apply {
            setText(debtSearch)
            setSelection(text.length)
        }
        col.addView(search, mb(10))

        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        for ((k, lbl) in listOf("ALL" to "\u0627\u0644\u0643\u0644", "FOR_ME" to "\u0644\u064A", "ON_ME" to "\u0639\u0644\u064A\u0651")) {
            val act = debtFilter == k
            tools.addView(TextView(this).apply {
                text = lbl
                textSize = 12f
                typeface = if (act) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (act) Color.WHITE else p.textSecondary)
                background = if (act) SafeTheme.auroraButton(p, dp(14).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { debtFilter = k; render() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        tools.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        val sortLabel = when (debtSort) { "AMOUNT" -> "\u0627\u0644\u0623\u0639\u0644\u0649"; "NAME" -> "\u0627\u0644\u0627\u0633\u0645"; else -> "\u0627\u0644\u0623\u062D\u062F\u062B" }
        tools.addView(pillBtn("\u062A\u0631\u062A\u064A\u0628: $sortLabel", p.cyan) {
            debtSort = when (debtSort) { "NEWEST" -> "AMOUNT"; "AMOUNT" -> "NAME"; else -> "NEWEST" }
            render()
        })
        col.addView(tools, mb(12))

        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listBox)

        fun populate(q: String) {
            listBox.removeAllViews()
            var items = store.summaries(debtFilter, q)
            items = when (debtSort) {
                "AMOUNT" -> items.sortedByDescending { kotlin.math.abs(it.netUsd) + kotlin.math.abs(store.convertMinor(it.netSyp, "SYP", "USD")) }
                "NAME" -> items.sortedBy { it.name.lowercase(Locale.getDefault()) }
                else -> items.sortedByDescending { it.lastDate }
            }
            if (items.isEmpty()) {
                listBox.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u062F\u064A\u0648\u0646 \u0645\u0637\u0627\u0628\u0642\u0629"))
                return
            }
            for (ps in items) listBox.addView(personCard(ps), mb(8))
        }
        populate(debtSearch)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { debtSearch = s?.toString() ?: ""; populate(debtSearch) }
        })
    }

    private fun personCard(ps: PersonSummary): LinearLayout {
        val statusText = when {
            ps.netUsd > 0 || ps.netSyp > 0 -> "\u0644\u064A"
            ps.netUsd < 0 || ps.netSyp < 0 -> "\u0639\u0644\u064A\u0651"
            else -> "\u0645\u0633\u062F\u062F"
        }
        val statusColor = when (statusText) {
            "\u0644\u064A" -> p.green
            "\u0639\u0644\u064A\u0651" -> p.red
            else -> p.textSecondary
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setOnClickListener { selectedPerson = ps.name; activeTab = "PERSON"; render() }

            val left = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
            }
            val nameRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            nameRow.addView(TextView(this@MainActivity).apply {
                text = ps.name
                textSize = 15.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            })
            nameRow.addView(TextView(this@MainActivity).apply {
                text = statusText
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(statusColor)
                background = SafeTheme.roundRect(p.chipBg, statusColor, dp(1), dp(10).toFloat())
                setPadding(dp(8), dp(2), dp(8), dp(2))
            })
            left.addView(nameRow)
            left.addView(TextView(this@MainActivity).apply {
                text = "${ps.entryCount} \u0633\u062C\u0644 \u2022 ${SafeFmt.date(ps.lastDate)}"
                textSize = 11.5f
                setTextColor(p.textSecondary)
                setPadding(0, dp(3), 0, 0)
            })

            val right = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
            if (ps.netUsd != 0L || ps.netSyp == 0L) {
                right.addView(TextView(this@MainActivity).apply {
                    text = SafeFmt.money(ps.netUsd, "USD")
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    fontFeatureSettings = "tnum"
                    setTextColor(if (ps.netUsd > 0) p.green else if (ps.netUsd < 0) p.red else p.textSecondary)
                })
            }
            if (ps.netSyp != 0L) {
                right.addView(TextView(this@MainActivity).apply {
                    text = SafeFmt.money(ps.netSyp, "SYP")
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    fontFeatureSettings = "tnum"
                    setTextColor(if (ps.netSyp > 0) p.green else p.red)
                })
            }
            addView(left)
            addView(right)
        }
    }

    private fun buildRecordsTab(col: LinearLayout) {
        val fRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, lbl) in listOf("ALL" to "\u0627\u0644\u0643\u0644", "USD" to "USD", "SYP" to "SYP")) {
            val act = recordCurrency == k
            fRow.addView(TextView(this).apply {
                text = lbl
                textSize = 12f
                typeface = if (act) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (act) Color.WHITE else p.textSecondary)
                background = if (act) SafeTheme.auroraButton(p, dp(14).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener { recordCurrency = k; render() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        col.addView(fRow, mb(12))

        val list = store.entries
            .filter { recordCurrency == "ALL" || it.currency == recordCurrency }
            .sortedByDescending { it.dateMillis }
        if (list.isEmpty()) {
            col.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u0639\u0645\u0644\u064A\u0627\u062A \u0645\u0633\u062C\u0644\u0629"))
            return
        }
        for (e in list) {
            val rem = e.remainingMinor()
            val c = if (e.direction == "FOR_ME") p.green else p.red
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(15).toFloat())
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setOnClickListener { selectedPerson = e.personName; activeTab = "PERSON"; render() }
            }
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            }
            left.addView(TextView(this).apply {
                text = e.personName
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            left.addView(TextView(this).apply {
                text = "${if (e.direction == "FOR_ME") "\u0644\u064A" else "\u0639\u0644\u064A\u0651"} \u2022 ${SafeFmt.date(e.dateMillis)}" + (if (e.note.isNotEmpty()) " \u2022 ${e.note}" else "")
                textSize = 11.5f
                setTextColor(p.textSecondary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
            right.addView(TextView(this).apply {
                text = SafeFmt.money(e.amountMinor, e.currency)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                fontFeatureSettings = "tnum"
                setTextColor(c)
            })
            right.addView(TextView(this).apply {
                text = if (e.isSettled()) "\u0645\u0633\u062F\u062F" else "\u0645\u062A\u0628\u0642\u064A ${SafeFmt.money(rem, e.currency)}"
                textSize = 10.5f
                setTextColor(if (e.isSettled()) p.cyan else p.textSecondary)
            })
            card.addView(left)
            card.addView(right)
            col.addView(card, mb(8))
        }
    }

    private fun buildAddDebtScreen(col: LinearLayout) {
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(16)) }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") { activeTab = "DEBTS"; render() })
        top.addView(TextView(this).apply {
            text = "\u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646 \u062C\u062F\u064A\u062F"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(20).toFloat())
            setPadding(dp(16), dp(18), dp(16), dp(18))
        }
        var selCurr = "USD"
        var selDir = "FOR_ME"

        form.addView(fieldLabel("\u0627\u0633\u0645 \u0627\u0644\u0634\u062E\u0635"))
        val nameIn = styledInput("\u0645\u062B\u0627\u0644: \u0623\u062D\u0645\u062F", InputType.TYPE_CLASS_TEXT).apply { setText(selectedPerson) }
        form.addView(nameIn, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u0645\u0628\u0644\u063A"))
        val amtIn = styledInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addView(amtIn, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u0639\u0645\u0644\u0629"))
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bUsd = TextView(this); val bSyp = TextView(this)
        fun syncCur() {
            bUsd.apply {
                text = "USD ($)"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(12), dp(11), dp(12), dp(11))
                setTextColor(if (selCurr == "USD") Color.WHITE else p.textSecondary)
                background = if (selCurr == "USD") SafeTheme.auroraButton(p, dp(13).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(13).toFloat())
            }
            bSyp.apply {
                text = "SYP (\u0644.\u0633)"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(12), dp(11), dp(12), dp(11))
                setTextColor(if (selCurr == "SYP") Color.WHITE else p.textSecondary)
                background = if (selCurr == "SYP") SafeTheme.auroraButton(p, dp(13).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(13).toFloat())
            }
        }
        bUsd.setOnClickListener { selCurr = "USD"; syncCur() }
        bSyp.setOnClickListener { selCurr = "SYP"; syncCur() }
        syncCur()
        curRow.addView(bUsd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        curRow.addView(bSyp, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        form.addView(curRow, mb(12))

        form.addView(fieldLabel("\u0646\u0648\u0639 \u0627\u0644\u062F\u064A\u0646"))
        val dirRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bFor = TextView(this); val bOn = TextView(this)
        fun syncDir() {
            bFor.apply {
                text = "\u0645\u0633\u062A\u062D\u0642 \u0644\u064A"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(12), dp(11), dp(12), dp(11))
                setTextColor(if (selDir == "FOR_ME") Color.WHITE else p.textSecondary)
                background = SafeTheme.roundRect(if (selDir == "FOR_ME") p.green else p.chipBg, if (selDir == "FOR_ME") p.green else p.stroke, dp(1), dp(13).toFloat())
            }
            bOn.apply {
                text = "\u0645\u0633\u062A\u062D\u0642 \u0639\u0644\u064A\u0651"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(12), dp(11), dp(12), dp(11))
                setTextColor(if (selDir == "ON_ME") Color.WHITE else p.textSecondary)
                background = SafeTheme.roundRect(if (selDir == "ON_ME") p.red else p.chipBg, if (selDir == "ON_ME") p.red else p.stroke, dp(1), dp(13).toFloat())
            }
        }
        bFor.setOnClickListener { selDir = "FOR_ME"; syncDir() }
        bOn.setOnClickListener { selDir = "ON_ME"; syncDir() }
        syncDir()
        dirRow.addView(bFor, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        dirRow.addView(bOn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        form.addView(dirRow, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u062A\u0627\u0631\u064A\u062E"))
        val dateIn = styledInput("yyyy-MM-dd", InputType.TYPE_CLASS_TEXT).apply { setText(SafeFmt.date(System.currentTimeMillis())) }
        form.addView(dateIn, mb(12))

        form.addView(fieldLabel("\u0645\u0644\u0627\u062D\u0638\u0627\u062A (\u0627\u062E\u062A\u064A\u0627\u0631\u064A)"))
        val noteIn = styledInput("\u062A\u0641\u0627\u0635\u064A\u0644 \u0625\u0636\u0627\u0641\u064A\u0629...", InputType.TYPE_CLASS_TEXT)
        form.addView(noteIn, mb(18))

        form.addView(primaryBtn("\u062D\u0641\u0638 \u0627\u0644\u062F\u064A\u0646") {
            val name = nameIn.text.toString().trim()
            val minor = SafeFmt.parseMinor(amtIn.text.toString(), selCurr)
            if (name.isEmpty() || minor == null) {
                toast("\u062A\u0623\u0643\u062F \u0645\u0646 \u0627\u0644\u0627\u0633\u0645 \u0648\u0627\u0644\u0645\u0628\u0644\u063A")
                return@primaryBtn
            }
            val parsedMillis = try {
                java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIn.text.toString().trim())?.time ?: System.currentTimeMillis()
            } catch (_: Exception) { System.currentTimeMillis() }
            store.entries.add(DebtEntry(personName = name, currency = selCurr, direction = selDir, amountMinor = minor, dateMillis = parsedMillis, note = noteIn.text.toString().trim()))
            store.save()
            toast("\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u062F\u064A\u0646 \u0628\u0646\u062C\u0627\u062D")
            selectedPerson = name
            activeTab = "PERSON"
            render()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(form)
    }

    private fun buildPersonScreen(col: LinearLayout, name: String) {
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(14)) }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") { activeTab = "DEBTS"; render() })
        top.addView(TextView(this).apply {
            text = name; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actRow.addView(primaryBtn("+ \u062F\u064A\u0646 \u062C\u062F\u064A\u062F") { activeTab = "ADD_DEBT"; render() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        actRow.addView(pillBtn("\u062A\u0642\u0631\u064A\u0631 \u0648\u0648\u0627\u062A\u0633\u0627\u0628", p.cyan) { showReportDialog(name) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(actRow, mb(12))

        val list = store.entries.filter { it.personName.equals(name, ignoreCase = true) }.sortedByDescending { it.dateMillis }
        if (list.isEmpty()) { col.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u0633\u062C\u0644\u0627\u062A")); return }
        for (e in list) {
            val rem = e.remainingMinor()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(TextView(this).apply {
                text = if (e.direction == "FOR_ME") "\u0645\u0633\u062A\u062D\u0642 \u0644\u064A" else "\u0645\u0633\u062A\u062D\u0642 \u0639\u0644\u064A\u0651"
                textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (e.direction == "FOR_ME") p.green else p.red)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(this).apply { text = SafeFmt.date(e.dateMillis); textSize = 11.5f; setTextColor(p.textSecondary) })
            card.addView(head)
            card.addView(TextView(this).apply {
                text = SafeFmt.money(e.amountMinor, e.currency); textSize = 20f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary); fontFeatureSettings = "tnum"; setPadding(0, dp(4), 0, dp(2))
            })
            card.addView(TextView(this).apply {
                text = if (e.isSettled()) "\u0645\u0633\u062F\u062F \u0628\u0627\u0644\u0643\u0627\u0645\u0644" else "\u0627\u0644\u0645\u062A\u0628\u0642\u064A: ${SafeFmt.money(rem, e.currency)}  |  \u0627\u0644\u0645\u062F\u0641\u0648\u0639: ${SafeFmt.money(e.paidMinor(), e.currency)}"
                textSize = 12f; setTextColor(if (e.isSettled()) p.cyan else p.textSecondary)
            })
            if (e.note.isNotEmpty()) card.addView(TextView(this).apply { text = e.note; textSize = 12.5f; setTextColor(p.textSecondary); setPadding(0, dp(4), 0, 0) })
            val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            if (!e.isSettled()) {
                btns.addView(pillBtn("\u062F\u0641\u0639\u0629 \u062C\u0632\u0626\u064A\u0629", p.cyan) { showPaymentDialog(e) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            }
            btns.addView(pillBtn("\u062D\u0630\u0641", p.red) {
                AlertDialog.Builder(this)
                    .setTitle("\u062D\u0630\u0641 \u0627\u0644\u0633\u062C\u0644\u061F")
                    .setPositiveButton("\u062D\u0630\u0641") { _, _ -> store.entries.remove(e); store.save(); toast("\u062A\u0645 \u0627\u0644\u062D\u0630\u0641"); render() }
                    .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
            })
            card.addView(btns)
            col.addView(card, mb(10))
        }
    }

    private fun buildSettingsTab(col: LinearLayout) {
        col.addView(settingsCard("\u0627\u0644\u0645\u0638\u0647\u0631", if (store.isDarkTheme) "Obsidian Aurora (\u062F\u0627\u0643\u0646)" else "\u062B\u0644\u062C\u064A (\u0641\u0627\u062A\u062D)") {
            store.isDarkTheme = !store.isDarkTheme; render()
        }, mb(10))
        col.addView(settingsCard("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 (SYPNow)",
            "${SafeFmt.money(store.salaryMinor, store.salaryCurrency)} | 1 USD = ${rateFmt.format(store.rateSypPerUsd)} SYP") {
            openFinanceSettingsDialog()
        }, mb(10))
        col.addView(settingsCard("\u0642\u0641\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642 (PIN)",
            if (store.hasPin()) "\u0645\u0641\u0639\u0651\u0644 - \u0627\u0636\u063A\u0637 \u0644\u0644\u062A\u063A\u064A\u064A\u0631 \u0623\u0648 \u0627\u0644\u0625\u0644\u063A\u0627\u0621" else "\u063A\u064A\u0631 \u0645\u0641\u0639\u0651\u0644 - \u0627\u0636\u063A\u0637 \u0644\u062A\u0639\u064A\u064A\u0646 \u0631\u0645\u0632") {
            showPinSetupDialog()
        }, mb(10))
        col.addView(settingsCard("\u0646\u0633\u062E \u0627\u062D\u062A\u064A\u0627\u0637\u064A (JSON)", "\u0646\u0633\u062E \u062C\u0645\u064A\u0639 \u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A \u0625\u0644\u0649 \u0627\u0644\u062D\u0627\u0641\u0638\u0629") {
            copyToClipboard(store.exportJson()); toast("\u062A\u0645 \u0646\u0633\u062E \u0627\u0644\u0646\u0633\u062E\u0629 \u0627\u0644\u0627\u062D\u062A\u064A\u0627\u0637\u064A\u0629")
        }, mb(10))
        col.addView(settingsCard("\u0627\u0633\u062A\u0639\u0627\u062F\u0629 \u0628\u064A\u0627\u0646\u0627\u062A (JSON)", "\u0627\u0644\u0635\u0642 \u0646\u0635 \u0627\u0644\u0646\u0633\u062E\u0629 \u0627\u0644\u0627\u062D\u062A\u064A\u0627\u0637\u064A\u0629") {
            showRestoreDialog()
        }, mb(10))
    }

    private fun refreshRateAsync(silent: Boolean, respectCache: Boolean = false, onDone: ((SypRateQuote?) -> Unit)? = null) {
        val now = System.currentTimeMillis()
        if (respectCache && store.rateLastFetchMs > 0L && (now - store.rateLastFetchMs) < 5 * 60 * 1000L) {
            onDone?.invoke(null)
            return
        }
        Thread {
            val quote = RateFetcher.fetchUsdToSyp()
            runOnUiThread {
                if (quote != null) {
                    store.rateSypPerUsd = quote.mid
                    store.rateBuy = quote.buy
                    store.rateSell = quote.sell
                    store.rateLastUpdated = quote.updatedAt
                    store.rateLastFetchMs = System.currentTimeMillis()
                    if (!silent) toast("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0633\u0639\u0631: ${rateFmt.format(quote.mid)} SYP")
                    render()
                } else if (!silent) {
                    toast("\u062A\u0639\u0630\u0631 \u062C\u0644\u0628 \u0627\u0644\u0633\u0639\\u0631 \u0645\u0646 SYPNow")
                }
                onDone?.invoke(quote)
            }
        }.start()
    }

    private fun openFinanceSettingsDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)); layoutDirection = View.LAYOUT_DIRECTION_RTL }
        val plainSal = if (store.salaryMinor == 0L) "" else if (store.salaryCurrency == "SYP") store.salaryMinor.toString()
                       else BigDecimal(store.salaryMinor).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        val salIn = styledInput("\u0627\u0644\u0631\u0627\u062A\u0628 \u0627\u0644\u0634\u0647\u0631\u064A", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText(plainSal) }
        var selCurr = store.salaryCurrency
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(8)) }
        val bUsd = TextView(this); val bSyp = TextView(this)
        fun syncC() {
            bUsd.apply {
                text = "USD ($)"; gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(10), dp(8))
                setTextColor(if (selCurr == "USD") Color.WHITE else p.textSecondary)
                background = if (selCurr == "USD") SafeTheme.auroraButton(p, dp(12).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
            bSyp.apply {
                text = "SYP (\u0644.\u0633)"; gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(10), dp(8))
                setTextColor(if (selCurr == "SYP") Color.WHITE else p.textSecondary)
                background = if (selCurr == "SYP") SafeTheme.auroraButton(p, dp(12).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
        }
        bUsd.setOnClickListener { selCurr = "USD"; syncC() }
        bSyp.setOnClickListener { selCurr = "SYP"; syncC() }
        syncC()
        curRow.addView(bUsd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        curRow.addView(bSyp, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })

        val rateIn = styledInput("1 USD = SYP", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText(rateFmt.format(store.rateSypPerUsd).replace(",", "")) }
        val infoTxt = TextView(this).apply {
            text = if (store.rateLastUpdated.isNotEmpty()) "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${store.rateLastUpdated}" else "\u0627\u0644\u0633\u0639\u0631 \u0627\u0644\u062D\u0627\u0644\u064A \u064A\u062F\u0648\u064A"
            textSize = 11f; setTextColor(p.textSecondary); setPadding(0, dp(2), 0, dp(6))
        }
        val autoBtn = pillBtn(if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644" else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641", if (store.autoUpdateRate) p.green else p.textSecondary) {}
        autoBtn.setOnClickListener {
            store.autoUpdateRate = !store.autoUpdateRate
            autoBtn.text = if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644" else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641"
            autoBtn.setTextColor(if (store.autoUpdateRate) p.green else p.textSecondary)
        }
        val nowBtn = primaryBtn("\u062A\u062D\u062F\u064A\u062B \u0645\u0646 SYPNow \u0627\u0644\u0622\u0646") {}
        nowBtn.setOnClickListener {
            nowBtn.text = "..."
            refreshRateAsync(silent = false, respectCache = false) { q ->
                nowBtn.text = "\u062A\u062D\u062F\u064A\u062B \u0645\u0646 SYPNow \u0627\u0644\u0622\u0646"
                if (q != null) { rateIn.setText(rateFmt.format(q.mid).replace(",", "")); infoTxt.text = "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${q.updatedAt}" }
            }
        }
        box.addView(salIn, mb(4)); box.addView(curRow); box.addView(rateIn, mb(4)); box.addView(infoTxt); box.addView(autoBtn, mb(8)); box.addView(nowBtn)
        AlertDialog.Builder(this)
            .setTitle("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641")
            .setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val sal = SafeFmt.parseMinor(salIn.text.toString(), selCurr) ?: 0L
                val r = rateIn.text.toString().trim().toDoubleOrNull() ?: 142.13
                if (r <= 0.0) { toast("\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 \u063A\u064A\u0631 \u0635\u062D\u064A\u062D"); return@setPositiveButton }
                store.salaryCurrency = selCurr; store.salaryMinor = sal; store.rateSypPerUsd = r
                render(); toast("\u062A\u0645 \u0627\u0644\u062D\u0641\u0638")
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
    }

    private fun renderPinLock() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(28), dp(28), dp(28)) }
        box.addView(TextView(this).apply { text = "Safe"; textSize = 34f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.cyan); gravity = Gravity.CENTER })
        box.addView(TextView(this).apply { text = "\u0623\u062F\u062E\u0644 \u0631\u0645\u0632 \u0627\u0644\u0642\u0641\u0644 (PIN)"; textSize = 14f; setTextColor(p.textSecondary); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(22)) })
        val input = styledInput("\u2022\u2022\u2022\u2022", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).apply { gravity = Gravity.CENTER; textSize = 22f }
        box.addView(input, LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(primaryBtn("\u0641\u062A\u062D") {
            if (store.verifyPin(input.text.toString())) { unlocked = true; render() }
            else { toast("\u0627\u0644\u0631\u0645\u0632 \u063A\u064A\u0631 \u0635\u062D\u064A\u062D"); input.text.clear() }
        }, LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        box.addView(creditFooter().apply { setPadding(0, dp(32), 0, 0) })
        contentHost.addView(box, matchParent())
    }

    private fun showPaymentDialog(entry: DebtEntry) {
        val rem = entry.remainingMinor()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)); layoutDirection = View.LAYOUT_DIRECTION_RTL }
        val amtIn = styledInput("\u0627\u0644\u0645\u062A\u0628\u0642\u064A ${SafeFmt.money(rem, entry.currency)}", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val noteIn = styledInput("\u0645\u0644\u0627\u062D\u0638\u0629", InputType.TYPE_CLASS_TEXT)
        box.addView(amtIn, mb(8)); box.addView(noteIn)
        AlertDialog.Builder(this).setTitle("\u062F\u0641\u0639\u0629 \u062C\u0632\u0626\u064A\u0629").setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val minor = SafeFmt.parseMinor(amtIn.text.toString(), entry.currency)
                if (minor == null || minor > rem) { toast("\u0627\u0644\u0645\u0628\u0644\u063A \u063A\u064A\u0631 \u0635\u0627\u0644\u062D"); return@setPositiveButton }
                entry.payments.add(Payment(amountMinor = minor, note = noteIn.text.toString().trim()))
                store.save(); toast("\u062A\u0645 \u062A\u0633\u062C\u064A\u0644 \u0627\u0644\u062F\u0641\u0639\u0629"); render()
            }.setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
    }

    private fun showReportDialog(name: String) {
        val report = store.buildPersonReport(name)
        AlertDialog.Builder(this).setTitle("\u062A\u0642\u0631\u064A\u0631 \u0648\u0645\u0634\u0627\u0631\u0643\u0629").setMessage(report)
            .setPositiveButton("\u0648\u0627\u062A\u0633\u0627\u0628") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, report); setPackage("com.whatsapp") }) }
                catch (_: Exception) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, report) }, "\u0645\u0634\u0627\u0631\u0643\u0629")) }
            }
            .setNeutralButton("\u0646\u0633\u062E") { _, _ -> copyToClipboard(report); toast("\u062A\u0645 \u0627\u0644\u0646\u0633\u062E") }
            .setNegativeButton("\u0625\u063A\u0644\u0627\u0642", null).show()
    }

    private fun showPinSetupDialog() {
        val input = styledInput("4 \u0623\u0631\u0642\u0627\u0645", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        val b = AlertDialog.Builder(this).setTitle("\u0642\u0641\u0644 PIN").setView(input)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val pin = input.text.toString().trim()
                if (pin.length < 4) toast("\u0623\u062F\u062E\u0644 4 \u0623\u0631\u0642\u0627\u0645 \u0639\u0644\u0649 \u0627\u0644\u0623\u0642\u0644")
                else { store.setPin(pin); render(); toast("\u062A\u0645 \u062A\u0641\u0639\u064A\u0644 \u0627\u0644\u0642\u0641\u0644") }
            }.setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
        if (store.hasPin()) b.setNeutralButton("\u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u0642\u0641\u0644") { _, _ -> store.clearPin(); render(); toast("\u062A\u0645 \u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u0642\u0641\u0644") }
        b.show()
    }

    private fun showRestoreDialog() {
        val input = styledInput("JSON", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        AlertDialog.Builder(this).setTitle("\u0627\u0633\u062A\u0639\u0627\u062F\u0629 JSON").setView(input)
            .setPositiveButton("\u0627\u0633\u062A\u0639\u0627\u062F\u0629") { _, _ ->
                if (store.importJson(input.text.toString())) { activeTab = "HOME"; render(); toast("\u062A\u0645\u062A \u0627\u0644\u0627\u0633\u062A\u0639\u0627\u062F\u0629") }
                else toast("\u0646\u0635 JSON \u063A\u064A\u0631 \u0635\u0627\u0644\u062D")
            }.setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
    }

    private fun sectionLabel(t: String) = TextView(this).apply {
        text = t; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary); setPadding(dp(2), 0, dp(2), dp(8))
    }

    private fun fieldLabel(t: String) = TextView(this).apply {
        text = t; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textSecondary); setPadding(dp(2), 0, dp(2), dp(5))
    }

    private fun miniStat(label: String, value: String, color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@MainActivity).apply { text = label; textSize = 11f; setTextColor(p.textSecondary) })
        addView(TextView(this@MainActivity).apply { text = value; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(color); fontFeatureSettings = "tnum"; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
    }

    private fun settingsCard(title: String, sub: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
        setPadding(dp(16), dp(14), dp(16), dp(14)); setOnClickListener { onClick() }
        addView(TextView(this@MainActivity).apply { text = title; textSize = 14.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary) })
        addView(TextView(this@MainActivity).apply { text = sub; textSize = 12f; setTextColor(p.textSecondary); setPadding(0, dp(3), 0, 0) })
    }

    private fun emptyStateCard(msg: String) = TextView(this).apply {
        text = msg; textSize = 13f; setTextColor(p.textSecondary); gravity = Gravity.CENTER
        background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
        setPadding(dp(16), dp(26), dp(16), dp(26))
    }

    private fun styledInput(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText; inputType = type; textSize = 14f
        setTextColor(p.textPrimary); setHintTextColor(p.textSecondary)
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(13).toFloat())
        setPadding(dp(13), dp(11), dp(13), dp(11))
    }

    private fun pillBtn(label: String, color: Int = p.textPrimary, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(color)
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
        setPadding(dp(12), dp(8), dp(12), dp(8)); setOnClickListener { onClick() }
    }

    private fun primaryBtn(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        background = SafeTheme.auroraButton(p, dp(16).toFloat())
        setPadding(dp(18), dp(12), dp(18), dp(12)); setOnClickListener { onClick() }
    }

    private fun creditFooter() = TextView(this).apply {
        text = "\u062A\u0645 \u062A\u0637\u0648\u064A\u0631\u0647 \u0628\u0648\u0627\u0633\u0637\u0629 \u0627\u0628\u0648 \u0633\u0646\u062F"
        textSize = 12f; setTextColor(p.textSecondary); gravity = Gravity.CENTER
    }

    private fun mb(d: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(d) }
    private fun matchParent() = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    private fun copyToClipboard(t: String) = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Safe", t))
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
