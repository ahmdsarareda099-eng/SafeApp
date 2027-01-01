package com.abusanad.safe

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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
import androidx.activity.result.contract.ActivityResultContracts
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
    private lateinit var bgView: AuroraBackgroundView
    private lateinit var contentHost: FrameLayout

    private var unlocked = false
    private var activeTab = "HOME" // HOME, ACCOUNTS, RECORDS, SETTINGS, ADD_DEBT, PERSON
    private var selectedPerson = ""
    private var presetDirection = "FOR_ME"
    private var accountFilter = "ALL" // ALL, FOR_ME, ON_ME
    private var accountSearch = ""
    private var recordCurrency = "ALL" // ALL, USD, SYP

    private val p: Palette get() = SafeTheme.EmeraldDark
    private fun dp(v: Int): Int = SafeTheme.dp(this, v)
    private val rateFmt = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(store.exportJson().toByteArray(Charsets.UTF_8))
            }
            toast("\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u0646\u0633\u062E\u0629 \u0627\u0644\u0627\u062D\u062A\u064A\u0627\u0637\u064A\u0629")
        } catch (_: Exception) {
            toast("\u062A\u0639\u0630\u0631 \u062D\u0641\u0638 \u0627\u0644\u0645\u0644\u0641")
        }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (store.importJson(content)) {
                activeTab = "HOME"
                render()
                toast("\u062A\u0645\u062A \u0627\u0644\u0627\u0633\u062A\u0639\u0627\u062F\u0629 (${store.entries.size} \u0633\u062C\u0644)")
            } else {
                toast("\u0645\u0644\u0641 JSON \u063A\u064A\u0631 \u0635\u0627\u0644\u062D")
            }
        } catch (_: Exception) {
            toast("\u062A\u0639\u0630\u0631 \u0642\u0631\u0627\u0621\u0629 \u0627\u0644\u0645\u0644\u0641")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SafeStore(this)
        unlocked = !store.hasPin()

        rootFrame = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        bgView = AuroraBackgroundView(this)
        contentHost = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        rootFrame.addView(bgView, matchParent())
        rootFrame.addView(contentHost, matchParent())
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (activeTab) {
                    "ADD_DEBT", "PERSON" -> { activeTab = "HOME"; render() }
                    "ACCOUNTS", "RECORDS", "SETTINGS" -> { activeTab = "HOME"; render() }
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
        ctrl.isAppearanceLightStatusBars = false
        ctrl.isAppearanceLightNavigationBars = false
    }

    private fun render() {
        applySystemBars()
        contentHost.removeAllViews()
        if (!unlocked) { renderPinLock(); return }

        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val showNav = activeTab in listOf("HOME", "ACCOUNTS", "SETTINGS")
        if (showNav) shell.addView(buildTopBar())

        val bodyWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(24))
        }

        when (activeTab) {
            "ACCOUNTS" -> buildAccountsTab(col)
            "SETTINGS" -> buildSettingsTab(col)
            "ADD_DEBT" -> buildAddDebtScreen(col)
            "PERSON" -> buildPersonScreen(col, selectedPerson)
            else -> buildHomeTab(col)
        }

        if (showNav) col.addView(creditFooter().apply { setPadding(0, dp(20), 0, dp(4)) })
        scroll.addView(col, matchParent())
        scroll.alpha = 0f
        scroll.animate().alpha(1f).setDuration(140).start()
        bodyWrap.addView(scroll, matchParent())

        shell.addView(bodyWrap)
        if (showNav) shell.addView(buildBottomNav())
        contentHost.addView(shell, matchParent())
    }

    private fun buildTopBar(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))

            // Right side (start in RTL): Icon + Title grouped tightly
            val brandGroup = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            brandGroup.addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_launcher)
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(10) }
            })
            val pageTitle = when (activeTab) {
                "ACCOUNTS" -> "\u0627\u0644\u062D\u0633\u0627\u0628\u0627\u062A"
                "SETTINGS" -> "\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
                else -> "Safe"
            }
            brandGroup.addView(TextView(this@MainActivity).apply {
                text = pageTitle
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            })
            addView(brandGroup)

            // Left side (end in RTL): Compact LTR rate pill with green live dot
            val ratePill = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(20).toFloat())
                setPadding(dp(11), dp(7), dp(11), dp(7))
                setOnClickListener { openFinanceSettingsDialog() }
            }
            ratePill.addView(View(this@MainActivity).apply {
                background = SafeTheme.roundRect(p.primary, Color.TRANSPARENT, 0, dp(6).toFloat())
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(7) }
            })
            ratePill.addView(TextView(this@MainActivity).apply {
                text = "$1 = ${rateFmt.format(store.rateSypPerUsd)} SYP"
                textDirection = View.TEXT_DIRECTION_LTR
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                fontFeatureSettings = "tnum"
                setTextColor(p.secondary)
            })
            addView(ratePill)
        }
    }

    private fun buildBottomNav(): LinearLayout {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = SafeTheme.roundRect(p.navBg, p.stroke, dp(1), 0f)
            setPadding(dp(18), dp(8), dp(18), dp(12))
        }
        val tabs = listOf(
            "HOME" to R.drawable.ic_nav_home,
            "ACCOUNTS" to R.drawable.ic_nav_people,
            "SETTINGS" to R.drawable.ic_nav_settings
        )
        for ((key, iconRes) in tabs) {
            val act = activeTab == key
            val wrap = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(8); marginEnd = dp(8) }
                background = if (act) SafeTheme.roundRect(Color.parseColor("#183329"), p.primary, dp(1), dp(14).toFloat()) else null
                setOnClickListener { if (activeTab != key) { activeTab = key; render() } }
            }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(if (act) p.primary else p.textSecondary)
                layoutParams = FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER)
            }
            wrap.addView(iv)
            nav.addView(wrap)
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
        val base = store.salaryCurrency
        val sec = if (base == "USD") "SYP" else "USD"
        val totalDebtBase = store.convertMinor(oUsd, "USD", base) + store.convertMinor(oSyp, "SYP", base)
        val remSalary = store.salaryMinor - totalDebtBase
        val pct = if (store.salaryMinor > 0L) ((totalDebtBase.toDouble() / store.salaryMinor.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0

        // 1. Large Hero Financial Card (Remaining Salary in both currencies + ratio)
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(20).toFloat())
            setPadding(dp(18), dp(18), dp(18), dp(16))
            setOnClickListener { openFinanceSettingsDialog() }
        }
        val hTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hTop.addView(TextView(this).apply {
            text = "\u0627\u0644\u0645\u062A\u0628\u0642\u064A \u0645\u0646 \u0627\u0644\u0631\u0627\u062A\u0628"
            textSize = 12.5f
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        hTop.addView(TextView(this).apply {
            text = "$pct% \u0627\u0644\u062A\u0632\u0627\u0645"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (pct >= 80) p.red else p.primary)
            background = SafeTheme.roundRect(p.chipBg, if (pct >= 80) p.red else p.stroke, dp(1), dp(10).toFloat())
            setPadding(dp(9), dp(3), dp(9), dp(3))
        })
        hero.addView(hTop)
        hero.addView(TextView(this).apply {
            text = SafeFmt.money(remSalary, base); textDirection = View.TEXT_DIRECTION_LTR
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
            setTextColor(if (remSalary < 0) p.red else p.textPrimary)
            setPadding(0, dp(8), 0, dp(2))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        hero.addView(TextView(this).apply {
            text = "\u2248 ${SafeFmt.money(store.convertMinor(remSalary, base, sec), sec)}   \u2022   \u0627\u0644\u0631\u0627\u062A\u0628: ${SafeFmt.money(store.salaryMinor, base)}"
            textSize = 12f
            fontFeatureSettings = "tnum"
            setTextColor(p.textSecondary)
            setPadding(0, 0, 0, dp(14))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val track = FrameLayout(this).apply {
            background = SafeTheme.roundRect(p.chipBg, Color.TRANSPARENT, 0, dp(4).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(7))
        }
        val fill = (pct / 100f).coerceIn(0f, 1f)
        if (fill > 0f) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(View(this).apply {
                background = SafeTheme.roundRect(if (pct >= 80) p.red else p.primary, Color.TRANSPARENT, 0, dp(4).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fill)
            })
            if (fill < 1f) row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fill) })
            track.addView(row, matchParent())
        }
        hero.addView(track)
        col.addView(hero, mb(12))

        // 2. Two Side-by-Side Cards: unified to salaryCurrency + secondary eq
        val baseCur = store.salaryCurrency
        val secCur = if (baseCur == "USD") "SYP" else "USD"
        val fBase = (if (baseCur == "USD") fUsd else fSyp) + store.convertMinor(if (baseCur == "USD") fSyp else fUsd, secCur, baseCur)
        val fSec = (if (secCur == "USD") fUsd else fSyp) + store.convertMinor(if (secCur == "USD") fSyp else fUsd, baseCur, secCur)
        val oBase = (if (baseCur == "USD") oUsd else oSyp) + store.convertMinor(if (baseCur == "USD") oSyp else oUsd, secCur, baseCur)
        val oSec = (if (secCur == "USD") oUsd else oSyp) + store.convertMinor(if (secCur == "USD") oSyp else oUsd, baseCur, secCur)
        fun unifiedCard(title: String, bVal: Long, sVal: Long, accent: Int) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, Color.TRANSPARENT, 0, dp(14).toFloat())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            addView(TextView(this@MainActivity).apply {
                text = title; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textSecondary)
                setPadding(0, 0, 0, dp(8))
            })
            addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(bVal, baseCur); textSize = 19f; typeface = Typeface.DEFAULT_BOLD
                fontFeatureSettings = "tnum"; textDirection = View.TEXT_DIRECTION_LTR
                setTextColor(accent); maxLines = 1
            })
            addView(TextView(this@MainActivity).apply {
                text = "\u2248 ${SafeFmt.money(sVal, secCur)}"; textSize = 11.5f
                fontFeatureSettings = "tnum"; textDirection = View.TEXT_DIRECTION_LTR
                setTextColor(p.textSecondary); setPadding(0, dp(3), 0, 0); maxLines = 1
            })
        }
        val two = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        two.addView(unifiedCard("\u0625\u062c\u0645\u0627\u0644\u064a \u0644\u0643", fBase, fSec, p.primary),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        two.addView(unifiedCard("\u0625\u062c\u0645\u0627\u0644\u064a \u0639\u0644\u064a\u0643", oBase, oSec, p.red),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(two, mb(10))

        // 3. Horizontal Net Debt Card (unified to salaryCurrency + secondary eq)
        val netBase = fBase - oBase
        val netSec = fSec - oSec
        val netCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = SafeTheme.roundRect(Color.TRANSPARENT, p.stroke, dp(1), dp(12).toFloat())
            setPadding(dp(15), dp(12), dp(15), dp(12))
        }
        netCard.addView(TextView(this).apply {
            text = "\u0635\u0627\u0641\u064a \u0645\u0648\u0642\u0641 \u0627\u0644\u062f\u064a\u0648\u0646"
            textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val nRight = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        nRight.addView(TextView(this).apply {
            text = SafeFmt.money(netBase, baseCur)
            textSize = 16f; typeface = Typeface.DEFAULT_BOLD; fontFeatureSettings = "tnum"
            textDirection = View.TEXT_DIRECTION_LTR
            setTextColor(if (netBase > 0) p.primary else if (netBase < 0) p.red else p.textPrimary)
        })
        nRight.addView(TextView(this).apply {
            text = "\u2248 ${SafeFmt.money(netSec, secCur)}"
            textSize = 11.5f; fontFeatureSettings = "tnum"
            textDirection = View.TEXT_DIRECTION_LTR; setTextColor(p.textSecondary)
        })
        netCard.addView(nRight)
        col.addView(netCard, mb(14))

        // 4. Quick Actions (2 prominent + 2 subtle)
        val q1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        q1.addView(solidBtn("\u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646 \u0644\u064A", p.primary, Color.parseColor("#0E0F0E")) {
            selectedPerson = ""; presetDirection = "FOR_ME"; activeTab = "ADD_DEBT"; render()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        q1.addView(solidBtn("\u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646 \u0639\u0644\u064A\u0651", p.red, Color.WHITE) {
            selectedPerson = ""; presetDirection = "ON_ME"; activeTab = "ADD_DEBT"; render()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(q1, mb(8))

        val q2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        q2.addView(pillBtn("\u0625\u0636\u0627\u0641\u0629 \u0634\u062E\u0635", p.textPrimary) {
            selectedPerson = ""; presetDirection = "FOR_ME"; activeTab = "ADD_DEBT"; render()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        q2.addView(pillBtn("\u062A\u0633\u062C\u064A\u0644 \u062F\u0641\u0639\u0629", p.secondary) {
            val open = store.entries.firstOrNull { !it.isSettled() }
            if (open != null) showPaymentDialog(open)
            else toast("\u0644\u0627 \u062A\u0648\u062C\u062F \u062F\u064A\u0648\u0646 \u0645\u0641\u062A\u0648\u062D\u0629")
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(q2, mb(16))

    }

    private fun kpiDualCard(title: String, usd: Long, syp: Long, accent: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, Color.TRANSPARENT, 0, dp(14).toFloat())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            addView(TextView(this@MainActivity).apply {
                text = title; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textSecondary)
            })
            addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(usd, "USD"); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
                fontFeatureSettings = "tnum"; setTextColor(accent); setPadding(0, dp(6), 0, dp(2))
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(syp, "SYP"); textSize = 12f; fontFeatureSettings = "tnum"
                setTextColor(p.textSecondary); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
        }
    }

    private fun buildAccountsTab(col: LinearLayout) {
        val search = styledInput("\u0628\u062D\u062B \u0639\u0646 \u0634\u062E\u0635...", InputType.TYPE_CLASS_TEXT).apply {
            setText(accountSearch); setSelection(text.length)
        }
        col.addView(search, mb(10))

        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, lbl) in listOf("ALL" to "\u0627\u0644\u0643\u0644", "FOR_ME" to "\u0644\u064A", "ON_ME" to "\u0639\u0644\u064A\u0651")) {
            val act = accountFilter == k
            filterRow.addView(TextView(this).apply {
                text = lbl; textSize = 12f; typeface = if (act) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (act) Color.parseColor("#0E0F0E") else p.textSecondary)
                background = if (act) SafeTheme.roundRect(p.primary, Color.TRANSPARENT, 0, dp(14).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
                setPadding(dp(15), dp(8), dp(15), dp(8))
                setOnClickListener { accountFilter = k; render() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        }
        col.addView(filterRow, mb(12))

        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listBox)

        fun populate(q: String) {
            listBox.removeAllViews()
            val items = store.summaries(accountFilter, q)
            if (items.isEmpty()) { listBox.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u062D\u0633\u0627\u0628\u0627\u062A \u0645\u0637\u0627\u0628\u0642\u0629")); return }
            for (ps in items) {
                val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(14), dp(4), dp(14))
                background = SafeTheme.roundRect(Color.TRANSPARENT, Color.TRANSPARENT, 0, dp(10).toFloat())
                setOnClickListener { selectedPerson = ps.name; activeTab = "PERSON"; render() }
            }
            val primaryCurr = store.salaryCurrency
            val primaryVal = if (primaryCurr == "USD") ps.netUsd else ps.netSyp
            val secCurr = if (primaryCurr == "USD") "SYP" else "USD"
            val totalBaseEq = primaryVal + store.convertMinor(if (primaryCurr == "USD") ps.netSyp else ps.netUsd, secCurr, primaryCurr)
            val secEq = (if (secCurr == "USD") ps.netUsd else ps.netSyp) + store.convertMinor(primaryVal, primaryCurr, secCurr)
            val valColor = if (totalBaseEq > 0) p.primary else if (totalBaseEq < 0) p.red else p.textSecondary
            val avatarColor = if (totalBaseEq > 0) Color.parseColor("#142524") else if (totalBaseEq < 0) Color.parseColor("#27181B") else p.chipBg
            val initial = ps.name.trim().firstOrNull()?.toString() ?: "?"
            card.addView(TextView(this).apply {
                text = initial; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setTextColor(valColor)
                background = SafeTheme.circle(avatarColor, p.stroke, dp(1))
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) }
            })
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
            }
            val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            nameRow.addView(TextView(this).apply {
                text = ps.name; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            if (totalBaseEq != 0L) {
                val badgeTxt = if (totalBaseEq > 0) "\u0644\u0643" else "\u0639\u0644\u064a\u0643"
                nameRow.addView(TextView(this).apply {
                    text = badgeTxt; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(valColor)
                    background = SafeTheme.roundRect(avatarColor, Color.TRANSPARENT, 0, dp(99).toFloat())
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) }
                })
            }
            left.addView(nameRow)
            left.addView(TextView(this).apply {
                text = "${ps.entryCount} \u0633\u062c\u0644 \u2022 ${SafeFmt.date(ps.lastDate)}"
                textSize = 11f; setTextColor(p.textSecondary); setPadding(0, dp(2), 0, 0)
            })
            val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
            right.addView(TextView(this).apply {
                text = SafeFmt.money(totalBaseEq, primaryCurr)
                textSize = 16f; typeface = Typeface.DEFAULT_BOLD; fontFeatureSettings = "tnum"
                textDirection = View.TEXT_DIRECTION_LTR; setTextColor(valColor)
            })
            right.addView(TextView(this).apply {
                text = "\u2248 ${SafeFmt.money(secEq, secCurr)}"
                textSize = 11f; fontFeatureSettings = "tnum"
                textDirection = View.TEXT_DIRECTION_LTR; setTextColor(p.textSecondary)
            })
            card.addView(left)
            card.addView(right)
            listBox.addView(card)
            listBox.addView(View(this).apply {
                setBackgroundColor(p.stroke)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            })
            }
        }
        populate(accountSearch)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { accountSearch = s?.toString() ?: ""; populate(accountSearch) }
        })
    }

    private fun buildRecordsTab(col: LinearLayout) {
        val fRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, lbl) in listOf("ALL" to "\u0627\u0644\u0643\u0644", "USD" to "USD", "SYP" to "SYP")) {
            val act = recordCurrency == k
            fRow.addView(TextView(this).apply {
                text = lbl; textSize = 12f; typeface = if (act) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (act) Color.parseColor("#0E0F0E") else p.textSecondary)
                background = if (act) SafeTheme.roundRect(p.primary, Color.TRANSPARENT, 0, dp(14).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener { recordCurrency = k; render() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        col.addView(fRow, mb(12))

        val list = store.entries.filter { recordCurrency == "ALL" || it.currency == recordCurrency }.sortedByDescending { it.dateMillis }
        if (list.isEmpty()) { col.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u0639\u0645\u0644\u064A\u0627\u062A \u0645\u0633\u062C\u0644\u0629")); return }
        for (e in list) col.addView(recordRowCard(e), mb(8))
    }

    private fun recordRowCard(e: DebtEntry): LinearLayout {
        val rem = e.remainingMinor()
        val accent = if (e.direction == "FOR_ME") p.primary else p.red
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(15).toFloat())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { selectedPerson = e.personName; activeTab = "PERSON"; render() }
            val left = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            }
            left.addView(TextView(this@MainActivity).apply {
                text = e.personName; textSize = 14.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            left.addView(TextView(this@MainActivity).apply {
                text = "${if (e.direction == "FOR_ME") "\u0644\u064A" else "\u0639\u0644\u064A\u0651"} \u2022 ${SafeFmt.date(e.dateMillis)}" + (if (e.note.isNotEmpty()) " \u2022 ${e.note}" else "")
                textSize = 11f; setTextColor(p.textSecondary); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            val right = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
            right.addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(e.amountMinor, e.currency); textSize = 14f; typeface = Typeface.DEFAULT_BOLD; fontFeatureSettings = "tnum"; setTextColor(accent)
            })
            right.addView(TextView(this@MainActivity).apply {
                text = if (e.isSettled()) "\u0645\u0633\u062F\u062F" else "\u0645\u062A\u0628\u0642\u064A ${SafeFmt.money(rem, e.currency)}"
                textSize = 10.5f; setTextColor(if (e.isSettled()) p.secondary else p.textSecondary)
            })
            addView(left); addView(right)
        }
    }

    private fun buildAddDebtScreen(col: LinearLayout) {
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(14)) }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") { activeTab = "HOME"; render() })
        top.addView(TextView(this).apply {
            text = "\u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646"; textSize = 19f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(18).toFloat())
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        var selCurr = "USD"
        var selDir = presetDirection

        form.addView(fieldLabel("\u0646\u0648\u0639 \u0627\u0644\u062F\u064A\u0646"))
        val dirRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bFor = TextView(this); val bOn = TextView(this)
        fun syncDir() {
            bFor.apply {
                text = "\u0645\u0633\u062A\u062D\u0642 \u0644\u064A"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(10), dp(11), dp(10), dp(11))
                setTextColor(if (selDir == "FOR_ME") Color.parseColor("#0E0F0E") else p.textSecondary)
                background = SafeTheme.roundRect(if (selDir == "FOR_ME") p.primary else p.chipBg, if (selDir == "FOR_ME") p.primary else p.stroke, dp(1), dp(12).toFloat())
            }
            bOn.apply {
                text = "\u0645\u0633\u062A\u062D\u0642 \u0639\u0644\u064A\u0651"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(10), dp(11), dp(10), dp(11))
                setTextColor(if (selDir == "ON_ME") Color.WHITE else p.textSecondary)
                background = SafeTheme.roundRect(if (selDir == "ON_ME") p.red else p.chipBg, if (selDir == "ON_ME") p.red else p.stroke, dp(1), dp(12).toFloat())
            }
        }
        bFor.setOnClickListener { selDir = "FOR_ME"; syncDir() }
        bOn.setOnClickListener { selDir = "ON_ME"; syncDir() }
        syncDir()
        dirRow.addView(bFor, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        dirRow.addView(bOn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        form.addView(dirRow, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u0639\u0645\u0644\u0629"))
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bUsd = TextView(this); val bSyp = TextView(this)
        fun syncCur() {
            bUsd.apply {
                text = "USD ($)"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(10), dp(10), dp(10), dp(10))
                setTextColor(if (selCurr == "USD") Color.parseColor("#0E0F0E") else p.textSecondary)
                background = SafeTheme.roundRect(if (selCurr == "USD") p.primary else p.chipBg, if (selCurr == "USD") p.primary else p.stroke, dp(1), dp(12).toFloat())
            }
            bSyp.apply {
                text = "SYP (\u0644.\u0633)"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(dp(10), dp(10), dp(10), dp(10))
                setTextColor(if (selCurr == "SYP") Color.parseColor("#0E0F0E") else p.textSecondary)
                background = SafeTheme.roundRect(if (selCurr == "SYP") p.primary else p.chipBg, if (selCurr == "SYP") p.primary else p.stroke, dp(1), dp(12).toFloat())
            }
        }
        bUsd.setOnClickListener { selCurr = "USD"; syncCur() }
        bSyp.setOnClickListener { selCurr = "SYP"; syncCur() }
        syncCur()
        curRow.addView(bUsd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        curRow.addView(bSyp, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        form.addView(curRow, mb(12))

        form.addView(fieldLabel("\u0627\u0633\u0645 \u0627\u0644\u0634\u062E\u0635"))
        val nameIn = styledInput("\u0623\u062F\u062E\u0644 \u0627\u0644\u0627\u0633\u0645", InputType.TYPE_CLASS_TEXT).apply { setText(selectedPerson) }
        form.addView(nameIn, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u0645\u0628\u0644\u063A"))
        val amtIn = styledInput("0.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addView(amtIn, mb(12))

        form.addView(fieldLabel("\u0627\u0644\u062A\u0627\u0631\u064A\u062E"))
        val dateIn = styledInput("yyyy-MM-dd", InputType.TYPE_CLASS_TEXT).apply { setText(SafeFmt.date(System.currentTimeMillis())) }
        form.addView(dateIn, mb(12))

        form.addView(fieldLabel("\u0645\u0644\u0627\u062D\u0638\u0627\u062A (\u0627\u062E\u062A\u064A\u0627\u0631\u064A)"))
        val noteIn = styledInput("...", InputType.TYPE_CLASS_TEXT)
        form.addView(noteIn, mb(16))

        form.addView(solidBtn("\u062D\u0641\u0638 \u0627\u0644\u062F\u064A\u0646", p.primary, Color.parseColor("#0E0F0E")) {
            val name = nameIn.text.toString().trim()
            val minor = SafeFmt.parseMinor(amtIn.text.toString(), selCurr)
            if (name.isEmpty() || minor == null) { toast("\u062A\u0623\u0643\u062F \u0645\u0646 \u0627\u0644\u0627\u0633\u0645 \u0648\u0627\u0644\u0645\u0628\u0644\u063A"); return@solidBtn }
            val ms = try { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIn.text.toString().trim())?.time ?: System.currentTimeMillis() } catch (_: Exception) { System.currentTimeMillis() }
            store.entries.add(DebtEntry(personName = name, currency = selCurr, direction = selDir, amountMinor = minor, dateMillis = ms, note = noteIn.text.toString().trim()))
            store.save(); toast("\u062A\u0645 \u0627\u0644\u062D\u0641\u0638")
            selectedPerson = name; activeTab = "PERSON"; render()
        })
        col.addView(form)
    }

    private fun buildPersonScreen(col: LinearLayout, name: String) {
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(12)) }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") { activeTab = "ACCOUNTS"; render() })
        top.addView(TextView(this).apply {
            text = name; textSize = 19f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        val act = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        act.addView(solidBtn("+ \u062F\u064A\u0646", p.primary, Color.parseColor("#0E0F0E")) { presetDirection = "FOR_ME"; activeTab = "ADD_DEBT"; render() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        act.addView(pillBtn("\u062A\u0642\u0631\u064A\u0631 \u0648\u0648\u0627\u062A\u0633\u0627\u0628", p.secondary) { showReportDialog(name) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(act, mb(12))

        val list = store.entries.filter { it.personName.equals(name, ignoreCase = true) }.sortedByDescending { it.dateMillis }
        if (list.isEmpty()) { col.addView(emptyStateCard("\u0644\u0627 \u062A\u0648\u062C\u062F \u0633\u062C\u0644\u0627\u062A")); return }
        for (e in list) {
            val rem = e.remainingMinor()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            head.addView(TextView(this).apply {
                text = if (e.direction == "FOR_ME") "\u0645\u0633\u062A\u062D\u0642 \u0644\u064A" else "\u0645\u0633\u062A\u062D\u0642 \u0639\u0644\u064A\u0651"
                textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (e.direction == "FOR_ME") p.primary else p.red)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(this).apply { text = SafeFmt.date(e.dateMillis); textSize = 11f; setTextColor(p.textSecondary) })
            card.addView(head)
            val otherCurr = if (e.currency == "USD") "SYP" else "USD"
            val otherMinor = store.convertMinor(e.amountMinor, e.currency, otherCurr)
            card.addView(TextView(this).apply {
                text = SafeFmt.money(e.amountMinor, e.currency); textDirection = View.TEXT_DIRECTION_LTR
                textSize = 19f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary); fontFeatureSettings = "tnum"; setPadding(0, dp(4), 0, 0)
            })
            card.addView(TextView(this).apply {
                text = "\u2248 ${SafeFmt.money(otherMinor, otherCurr)}"; textDirection = View.TEXT_DIRECTION_LTR
                textSize = 11.5f; fontFeatureSettings = "tnum"
                setTextColor(p.textSecondary); setPadding(0, 0, 0, dp(4))
            })
            card.addView(TextView(this).apply {
                text = if (e.isSettled()) "\u0645\u0633\u062F\u062F \u0628\u0627\u0644\u0643\u0627\u0645\u0644" else "\u0627\u0644\u0645\u062A\u0628\u0642\u064A: ${SafeFmt.money(rem, e.currency)}  |  \u0627\u0644\u0645\u062F\u0641\u0648\u0639: ${SafeFmt.money(e.paidMinor(), e.currency)}"
                textSize = 12f; setTextColor(if (e.isSettled()) p.secondary else p.textSecondary)
            })
            if (e.note.isNotEmpty()) card.addView(TextView(this).apply { text = e.note; textSize = 12f; setTextColor(p.textSecondary); setPadding(0, dp(4), 0, 0) })
            val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            if (!e.isSettled()) {
                btns.addView(pillBtn("\u062F\u0641\u0639\u0629 \u062C\u0632\u0626\u064A\u0629", p.primary) { showPaymentDialog(e) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            }
            btns.addView(pillBtn("\u062D\u0630\u0641", p.red) {
                AlertDialog.Builder(this).setTitle("\u062D\u0630\u0641 \u0627\u0644\u0633\u062C\u0644\u061F")
                    .setPositiveButton("\u062D\u0630\u0641") { _, _ -> store.entries.remove(e); store.save(); toast("\u062A\u0645 \u0627\u0644\u062D\u0630\u0641"); render() }
                    .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
            })
            card.addView(btns)
            col.addView(card, mb(10))
        }
    }

    private fun buildSettingsTab(col: LinearLayout) {
        col.addView(settingsCard("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641",
            "${SafeFmt.money(store.salaryMinor, store.salaryCurrency)} | 1 USD = ${rateFmt.format(store.rateSypPerUsd)} SYP") {
            openFinanceSettingsDialog()
        }, mb(10))
        col.addView(settingsCard("\u0642\u0641\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642 (PIN)",
            if (store.hasPin()) "\u0645\u0641\u0639\u0651\u0644" else "\u063A\u064A\u0631 \u0645\u0641\u0639\u0651\u0644") {
            showPinSetupDialog()
        }, mb(10))
        col.addView(settingsCard("\u0646\u0633\u062E \u0627\u062D\u062A\u064A\u0627\u0637\u064A (JSON)", "\u062D\u0641\u0638 \u0645\u0644\u0641 JSON \u0641\u064A \u0627\u0644\u0647\u0627\u062A\u0641") {
            exportLauncher.launch("safe-backup-${SafeFmt.date(System.currentTimeMillis())}.json")
        }, mb(10))
        col.addView(settingsCard("\u0627\u0633\u062A\u0639\u0627\u062F\u0629 \u0628\u064A\u0627\u0646\u0627\u062A (JSON)", "\u0627\u062E\u062A\u0631 \u0645\u0644\u0641 JSON \u0645\u0646 \u0627\u0644\u0647\u0627\u062A\u0641") {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }, mb(10))
        col.addView(TextView(this).apply {
            text = "\u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A \u0645\u0646 SYPNow"
            textSize = 11.5f; setTextColor(p.secondary); gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sypnow.com"))) }
        })
    }

    private fun refreshRateAsync(silent: Boolean, respectCache: Boolean = false, onDone: ((SypRateQuote?) -> Unit)? = null) {
        val now = System.currentTimeMillis()
        if (respectCache && store.rateLastFetchMs > 0L && (now - store.rateLastFetchMs) < 5 * 60 * 1000L) { onDone?.invoke(null); return }
        Thread {
            val quote = RateFetcher.fetchUsdToSyp()
            runOnUiThread {
                if (quote != null) {
                    store.rateSypPerUsd = quote.mid; store.rateBuy = quote.buy; store.rateSell = quote.sell
                    store.rateLastUpdated = quote.updatedAt; store.rateLastFetchMs = System.currentTimeMillis()
                    if (!silent) toast("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0633\u0639\u0631: ${rateFmt.format(quote.mid)} SYP")
                    render()
                } else if (!silent) {
                    toast("\u062A\u0639\u0630\u0631 \u062C\u0644\u0628 \u0627\u0644\u0633\u0639\u0631 \u0645\u0646 SYPNow")
                }
                onDone?.invoke(quote)
            }
        }.start()
    }

    private fun openFinanceSettingsDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)); layoutDirection = View.LAYOUT_DIRECTION_RTL }
        val plainSal = if (store.salaryMinor == 0L) "" else if (store.salaryCurrency == "SYP") store.salaryMinor.toString()
                       else BigDecimal(store.salaryMinor).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        val salIn = styledInput("\u0627\u0644\u0631\u0627\u062A\u0628 \u0627\u0644\u0623\u0633\u0627\u0633\u064A", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply { setText(plainSal) }
        var selCurr = store.salaryCurrency
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(8)) }
        val bUsd = TextView(this); val bSyp = TextView(this)
        fun syncC() {
            bUsd.apply {
                text = "USD ($)"; gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(10), dp(8))
                setTextColor(if (selCurr == "USD") Color.parseColor("#0E0F0E") else p.textSecondary)
                background = SafeTheme.roundRect(if (selCurr == "USD") p.primary else p.chipBg, p.stroke, dp(1), dp(10).toFloat())
            }
            bSyp.apply {
                text = "SYP (\u0644.\u0633)"; gravity = Gravity.CENTER; setPadding(dp(10), dp(8), dp(10), dp(8))
                setTextColor(if (selCurr == "SYP") Color.parseColor("#0E0F0E") else p.textSecondary)
                background = SafeTheme.roundRect(if (selCurr == "SYP") p.primary else p.chipBg, p.stroke, dp(1), dp(10).toFloat())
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
        val autoBtn = pillBtn(if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644" else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641", if (store.autoUpdateRate) p.primary else p.textSecondary) {}
        autoBtn.setOnClickListener {
            store.autoUpdateRate = !store.autoUpdateRate
            autoBtn.text = if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644" else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641"
            autoBtn.setTextColor(if (store.autoUpdateRate) p.primary else p.textSecondary)
        }
        val nowBtn = solidBtn("\u062A\u062D\u062F\u064A\u062B \u0645\u0646 SYPNow", p.primary, Color.parseColor("#0E0F0E")) {}
        nowBtn.setOnClickListener {
            nowBtn.text = "..."
            refreshRateAsync(silent = false, respectCache = false) { q ->
                nowBtn.text = "\u062A\u062D\u062F\u064A\u062B \u0645\u0646 SYPNow"
                if (q != null) { rateIn.setText(rateFmt.format(q.mid).replace(",", "")); infoTxt.text = "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${q.updatedAt}" }
            }
        }
        box.addView(salIn, mb(4)); box.addView(curRow); box.addView(rateIn, mb(4)); box.addView(infoTxt); box.addView(autoBtn, mb(8)); box.addView(nowBtn)
        AlertDialog.Builder(this).setTitle("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641").setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val sal = SafeFmt.parseMinor(salIn.text.toString(), selCurr) ?: 0L
                val r = rateIn.text.toString().trim().toDoubleOrNull() ?: 142.13
                if (r <= 0.0) { toast("\u0633\u0639\u0631 \u063A\u064A\u0631 \u0635\u062D\u064A\u062D"); return@setPositiveButton }
                store.salaryCurrency = selCurr; store.salaryMinor = sal; store.rateSypPerUsd = r
                render(); toast("\u062A\u0645 \u0627\u0644\u062D\u0641\u0638")
            }.setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
    }

    private fun renderPinLock() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(28), dp(28), dp(28)) }
        box.addView(TextView(this).apply { text = "Safe"; textSize = 32f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.primary); gravity = Gravity.CENTER })
        box.addView(TextView(this).apply { text = "\u0623\u062F\u062E\u0644 \u0631\u0645\u0632 \u0627\u0644\u0642\u0641\u0644 (PIN)"; textSize = 14f; setTextColor(p.textSecondary); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(22)) })
        val input = styledInput("\u2022\u2022\u2022\u2022", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).apply { gravity = Gravity.CENTER; textSize = 22f }
        box.addView(input, LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(solidBtn("\u0641\u062A\u062D", p.primary, Color.parseColor("#0E0F0E")) {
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

    private fun showImportDialog() {
        val input = styledInput("JSON", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        AlertDialog.Builder(this).setTitle("\u0627\u0633\u062A\u0639\u0627\u062F\u0629 JSON").setView(input)
            .setPositiveButton("\u0627\u0633\u062A\u0639\u0627\u062F\u0629") { _, _ ->
                if (store.importJson(input.text.toString())) { activeTab = "HOME"; render(); toast("\u062A\u0645\u062A \u0627\u0644\u0627\u0633\u062A\u0639\u0627\u062F\u0629") }
                else toast("\u0646\u0635 JSON \u063A\u064A\u0631 \u0635\u0627\u0644\u062D")
            }.setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null).show()
    }

    private fun fieldLabel(t: String) = TextView(this).apply {
        text = t; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textSecondary); setPadding(dp(2), 0, dp(2), dp(5))
    }

    private fun settingsCard(title: String, sub: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), dp(14), dp(4), dp(0)); setOnClickListener { onClick() }
        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tx = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tx.addView(TextView(this@MainActivity).apply { text = title; textSize = 14.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(p.textPrimary) })
        tx.addView(TextView(this@MainActivity).apply { text = sub; textSize = 12f; setTextColor(p.textSecondary); setPadding(0, dp(3), 0, 0) })
        row.addView(tx)
        row.addView(TextView(this@MainActivity).apply { text = "\u2039"; textSize = 20f; setTextColor(p.accent); setPadding(dp(10), 0, dp(2), 0) })
        addView(row)
        addView(View(this@MainActivity).apply {
            setBackgroundColor(p.stroke)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(14) }
        })
    }

    private fun emptyStateCard(msg: String) = TextView(this).apply {
        text = msg; textSize = 13f; setTextColor(p.textSecondary); gravity = Gravity.CENTER
        background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
        setPadding(dp(16), dp(24), dp(16), dp(24))
    }

    private fun styledInput(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText; inputType = type; textSize = 14f
        setTextColor(p.textPrimary); setHintTextColor(p.textSecondary)
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
        setPadding(dp(13), dp(11), dp(13), dp(11))
    }

    private fun pillBtn(label: String, color: Int = p.textPrimary, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(color)
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
        setPadding(dp(12), dp(9), dp(12), dp(9)); setOnClickListener { onClick() }
    }

    private fun solidBtn(label: String, fill: Int, txtColor: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(txtColor)
        background = SafeTheme.roundRect(fill, Color.TRANSPARENT, 0, dp(13).toFloat())
        setPadding(dp(14), dp(12), dp(14), dp(12)); setOnClickListener { onClick() }
    }

    private fun creditFooter() = TextView(this).apply {
        text = "\u062A\u0645 \u062A\u0637\u0648\u064A\u0631\u0647 \u0628\u0648\u0627\u0633\u0637\u0629 \u0627\u0628\u0648 \u0633\u0646\u062F"
        textSize = 11.5f; setTextColor(p.textSecondary); gravity = Gravity.CENTER
    }

    private fun mb(d: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(d) }
    private fun matchParent() = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    private fun copyToClipboard(t: String) = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Safe", t))
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
