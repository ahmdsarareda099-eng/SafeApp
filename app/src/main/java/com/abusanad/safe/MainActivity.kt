package com.abusanad.safe

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var store: SafeStore
    private lateinit var rootFrame: FrameLayout
    private lateinit var auroraBg: AuroraBackgroundView
    private lateinit var contentHost: FrameLayout

    private var unlocked = false
    private var currentScreen = "HOME" // HOME, PERSON, SETTINGS
    private var selectedPerson = ""
    private var activeFilter = "ALL"
    private var searchQuery = ""

    private val p: Palette get() = SafeTheme.get(store.isDarkTheme)
    private fun dp(v: Int): Int = SafeTheme.dp(this, v)
    private val rateFmt = java.text.DecimalFormat("#,###", java.text.DecimalFormatSymbols(java.util.Locale.US))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SafeStore(this)
        unlocked = !store.hasPin()

        rootFrame = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        auroraBg = AuroraBackgroundView(this)
        contentHost = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        rootFrame.addView(auroraBg, matchParent())
        rootFrame.addView(contentHost, matchParent())
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentScreen != "HOME" && unlocked) {
                    currentScreen = "HOME"
                    render()
                } else {
                    finish()
                }
            }
        })

        render()
        if (store.autoUpdateRate) refreshRateAsync(silent = true)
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
        if (!unlocked) {
            renderPinLock()
            return
        }
        when (currentScreen) {
            "PERSON" -> renderPerson(selectedPerson)
            "SETTINGS" -> renderSettings()
            else -> renderHome()
        }
    }

    private fun renderPinLock() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        box.addView(TextView(this).apply {
            text = "Safe"
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.cyan)
            gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = "\u0623\u062F\u062E\u0644 \u0631\u0645\u0632 \u0627\u0644\u0642\u0641\u0644 (PIN)"
            textSize = 15f
            setTextColor(p.textSecondary)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(22))
        })
        val input = styledInput("\u2022\u2022\u2022\u2022", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).apply {
            gravity = Gravity.CENTER
            textSize = 22f
        }
        box.addView(input, LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT))
        val btn = primaryBtn("\u0641\u062A\u062D") {
            if (store.verifyPin(input.text.toString())) {
                unlocked = true
                render()
            } else {
                toast("\u0627\u0644\u0631\u0645\u0632 \u063A\u064A\u0631 \u0635\u062D\u064A\u062D")
                input.text.clear()
            }
        }
        val lp = LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
        box.addView(btn, lp)
        box.addView(creditFooter().apply { setPadding(0, dp(36), 0, 0) })
        contentHost.addView(box, matchParent())
    }

    private fun renderHome() {
        val page = FrameLayout(this)
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(96))
        }

        // Top Bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Safe"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.textPrimary)
        })
        titleCol.addView(TextView(this).apply {
            text = "\u0633\u062C\u0644 \u0627\u0644\u062F\u064A\u0648\u0646 \u0627\u0644\u0634\u062E\u0635\u064A"
            textSize = 12f
            setTextColor(p.textSecondary)
        })
        top.addView(titleCol)

        top.addView(pillBtn(if (p.isDark) "\u062B\u0644\u062C\u064A" else "Aurora") {
            store.isDarkTheme = !store.isDarkTheme
            render()
        }.apply {
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
            layoutParams = lp
        })
        top.addView(pillBtn("\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A") {
            currentScreen = "SETTINGS"
            render()
        })
        col.addView(top)

        // Totals
        var fUsd = 0L; var oUsd = 0L; var fSyp = 0L; var oSyp = 0L
        for (e in store.entries) {
            val rem = e.remainingMinor()
            if (e.currency == "USD") {
                if (e.direction == "FOR_ME") fUsd += rem else oUsd += rem
            } else {
                if (e.direction == "FOR_ME") fSyp += rem else oSyp += rem
            }
        }
        val summaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        summaryRow.addView(currencyCard("USD", fUsd, oUsd), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        summaryRow.addView(currencyCard("SYP", fSyp, oSyp), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(summaryRow)

        // Exchange Rate Pill (tap to edit manually or refresh via API)
        val ratePill = pillBtn("1 USD = ${rateFmt.format(store.rateSypPerUsd)} SYP" +
            (if (store.rateLastUpdated.isNotEmpty()) "  \u2022  ${store.rateLastUpdated}" else ""), p.cyan) {
            openFinanceSettingsDialog()
        }
        col.addView(ratePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        // Salary & Commitment Ratio Card
        val base = store.salaryCurrency
        val sec = if (base == "USD") "SYP" else "USD"
        val totalDebtBase = store.convertMinor(oUsd, "USD", base) + store.convertMinor(oSyp, "SYP", base)
        val remSalary = store.salaryMinor - totalDebtBase
        val pct = if (store.salaryMinor > 0L) ((totalDebtBase.toDouble() / store.salaryMinor.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0

        val salCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, if (pct >= 80) p.red else p.stroke, dp(1), dp(18).toFloat())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { openFinanceSettingsDialog() }
        }
        val sHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        sHead.addView(TextView(this).apply {
            text = "\u0627\u0644\u0645\u062A\u0628\u0642\u064A \u0645\u0646 \u0627\u0644\u0631\u0627\u062A\u0628 (${SafeFmt.money(store.salaryMinor, base)})"
            textSize = 12f
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        sHead.addView(TextView(this).apply {
            text = "$pct% \u0627\u0644\u062A\u0632\u0627\u0645"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (pct >= 80) p.red else p.cyan)
        })
        salCard.addView(sHead)
        salCard.addView(TextView(this).apply {
            text = "${SafeFmt.money(remSalary, base)}  (\u2248 ${SafeFmt.money(store.convertMinor(remSalary, base, sec), sec)})"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (remSalary < 0) p.red else p.textPrimary)
            setPadding(0, dp(4), 0, dp(8))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val track = FrameLayout(this).apply {
            background = SafeTheme.roundRect(p.chipBg, Color.TRANSPARENT, 0, dp(5).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
        }
        val fPct = (pct / 100f).coerceIn(0f, 1f)
        if (fPct > 0f) {
            val fRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fRow.addView(View(this).apply {
                background = if (pct >= 80) SafeTheme.roundRect(p.red, Color.TRANSPARENT, 0, dp(5).toFloat()) else SafeTheme.auroraButton(p, dp(5).toFloat())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fPct)
            })
            if (fPct < 1f) fRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fPct) })
            track.addView(fRow, matchParent())
        }
        salCard.addView(track)
        col.addView(salCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // Search
        val searchBox = styledInput("\u0628\u062D\u062B \u0639\u0646 \u0627\u0633\u0645...", InputType.TYPE_CLASS_TEXT).apply {
            setText(searchQuery)
            setSelection(text.length)
        }
        col.addView(searchBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        // Filters
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        val filters = listOf("ALL" to "\u0627\u0644\u0643\u0644", "FOR_ME" to "\u0644\u064A", "ON_ME" to "\u0639\u0644\u064A\u0651")
        for ((key, label) in filters) {
            val active = activeFilter == key
            val chip = TextView(this).apply {
                text = label
                textSize = 13f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else p.textSecondary)
                background = if (active) SafeTheme.auroraButton(p, dp(16).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(16).toFloat())
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    activeFilter = key
                    renderHome()
                }
            }
            filterRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        col.addView(filterRow)

        // People list container (text-only rows, no avatars or +/- badges)
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listBox)

        fun populatePeople(q: String) {
            listBox.removeAllViews()
            val people = store.summaries(activeFilter, q)
            if (people.isEmpty()) {
                listBox.addView(TextView(this).apply {
                    text = "\u0644\u0627 \u062A\u0648\u062C\u062F \u0633\u062C\u0644\u0627\u062A \u062D\u0627\u0644\u064A\u0627\u064B"
                    textSize = 14f
                    setTextColor(p.textSecondary)
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(36), dp(16), dp(36))
                })
                return
            }
            for (ps in people) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    setOnClickListener {
                        selectedPerson = ps.name
                        currentScreen = "PERSON"
                        render()
                    }
                }
                val left = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
                }
                left.addView(TextView(this).apply {
                    text = ps.name
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(p.textPrimary)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                left.addView(TextView(this).apply {
                    text = "${ps.entryCount} \u0633\u062C\u0644 \u2022 ${SafeFmt.date(ps.lastDate)}"
                    textSize = 12f
                    setTextColor(p.textSecondary)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                val right = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                }
                if (ps.netUsd != 0L || (ps.netSyp == 0L)) {
                    right.addView(TextView(this).apply {
                        text = SafeFmt.money(ps.netUsd, "USD")
                        textSize = 14f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(if (ps.netUsd > 0) p.green else if (ps.netUsd < 0) p.red else p.textSecondary)
                        maxLines = 1
                    })
                }
                if (ps.netSyp != 0L) {
                    right.addView(TextView(this).apply {
                        text = SafeFmt.money(ps.netSyp, "SYP")
                        textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(if (ps.netSyp > 0) p.green else p.red)
                        maxLines = 1
                    })
                }
                row.addView(left)
                row.addView(right)
                listBox.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }

        populatePeople(searchQuery)
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString() ?: ""
                populatePeople(searchQuery)
            }
        })

        col.addView(creditFooter().apply { setPadding(0, dp(20), 0, 0) })
        scroll.addView(col, matchParent())
        page.addView(scroll, matchParent())

        // Aurora Floating Add Button
        val fab = primaryBtn("+ \u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646") {
            showAddDebtDialog("")
        }
        val fabLp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(dp(18), 0, dp(18), dp(22))
        }
        page.addView(fab, fabLp)
        contentHost.addView(page, matchParent())
    }

    private fun currencyCard(currency: String, forMe: Long, onMe: Long): LinearLayout {
        val net = forMe - onMe
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(18).toFloat())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            addView(TextView(this@MainActivity).apply {
                text = if (currency == "USD") "\u0627\u0644\u062F\u0648\u0644\u0627\u0631 (USD)" else "\u0627\u0644\u0644\u064A\u0631\u0629 (SYP)"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.cyan)
            })
            addView(TextView(this@MainActivity).apply {
                text = SafeFmt.money(net, currency)
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (net > 0) p.green else if (net < 0) p.red else p.textPrimary)
                setPadding(0, dp(6), 0, dp(6))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@MainActivity).apply {
                text = "\u0644\u064A: ${SafeFmt.money(forMe, currency)}"
                textSize = 11f
                setTextColor(p.green)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@MainActivity).apply {
                text = "\u0639\u0644\u064A\u0651: ${SafeFmt.money(onMe, currency)}"
                textSize = 11f
                setTextColor(p.red)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
    }

    private fun renderPerson(name: String) {
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(32))
        }

        // Header
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") {
            currentScreen = "HOME"
            render()
        })
        top.addView(TextView(this).apply {
            text = name
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.textPrimary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        // Action row
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(14))
        }
        actions.addView(primaryBtn("+ \u062F\u064A\u0646 \u062C\u062F\u064A\u062F") {
            showAddDebtDialog(name)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        actions.addView(pillBtn("\u062A\u0642\u0631\u064A\u0631 \u0648\u0645\u0634\u0627\u0631\u0643\u0629") {
            showReportDialog(name)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        col.addView(actions)

        val list = store.entries.filter { it.personName.equals(name, ignoreCase = true) }.sortedByDescending { it.dateMillis }
        for (e in list) {
            val rem = e.remainingMinor()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(TextView(this).apply {
                text = if (e.direction == "FOR_ME") "\u0644\u064A" else "\u0639\u0644\u064A\u0651"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (e.direction == "FOR_ME") p.green else p.red)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(TextView(this).apply {
                text = SafeFmt.date(e.dateMillis)
                textSize = 12f
                setTextColor(p.textSecondary)
            })
            card.addView(head)

            card.addView(TextView(this).apply {
                text = SafeFmt.money(e.amountMinor, e.currency)
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
                setPadding(0, dp(4), 0, dp(2))
            })
            card.addView(TextView(this).apply {
                text = if (e.isSettled()) "\u0645\u0633\u062F\u062F \u0628\u0627\u0644\u0643\u0627\u0645\u0644" else "\u0627\u0644\u0645\u062A\u0628\u0642\u064A: ${SafeFmt.money(rem, e.currency)}  |  \u0627\u0644\u0645\u062F\u0641\u0648\u0639: ${SafeFmt.money(e.paidMinor(), e.currency)}"
                textSize = 12f
                setTextColor(if (e.isSettled()) p.cyan else p.textSecondary)
            })
            if (e.note.isNotEmpty()) {
                card.addView(TextView(this).apply {
                    text = e.note
                    textSize = 13f
                    setTextColor(p.textSecondary)
                    setPadding(0, dp(4), 0, 0)
                })
            }
            if (e.payments.isNotEmpty()) {
                val pBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = SafeTheme.roundRect(p.chipBg, Color.TRANSPARENT, 0, dp(10).toFloat())
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }
                for (pay in e.payments) {
                    pBox.addView(TextView(this).apply {
                        text = "\u2022 ${SafeFmt.date(pay.dateMillis)}: ${SafeFmt.money(pay.amountMinor, e.currency)}${if (pay.note.isNotEmpty()) " (${pay.note})" else ""}"
                        textSize = 12f
                        setTextColor(p.textSecondary)
                    })
                }
                card.addView(pBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }

            val rowBtns = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(10), 0, 0)
            }
            if (!e.isSettled()) {
                rowBtns.addView(pillBtn("\u062F\u0641\u0639\u0629 \u062C\u0632\u0626\u064A\u0629") {
                    showPaymentDialog(e)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            }
            rowBtns.addView(pillBtn("\u062D\u0630\u0641", p.red) {
                AlertDialog.Builder(this)
                    .setTitle("\u062D\u0630\u0641 \u0627\u0644\u0633\u062C\u0644\u061F")
                    .setPositiveButton("\u062D\u0630\u0641") { _, _ ->
                        store.entries.remove(e)
                        store.save()
                        render()
                    }
                    .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
                    .show()
            })
            card.addView(rowBtns)
            col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }

        col.addView(creditFooter().apply { setPadding(0, dp(20), 0, 0) })
        scroll.addView(col, matchParent())
        contentHost.addView(scroll, matchParent())
    }

    private fun renderSettings() {
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(32))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        top.addView(pillBtn("\u0631\u062C\u0648\u0639") {
            currentScreen = "HOME"
            render()
        })
        top.addView(TextView(this).apply {
            text = "\u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        col.addView(top)

        // Theme card
        col.addView(settingsCard(
            "\u0627\u0644\u0645\u0638\u0647\u0631",
            if (store.isDarkTheme) "Obsidian Aurora (\u062F\u0627\u0643\u0646)" else "\u062B\u0644\u062C\u064A (\u0641\u0627\u062A\u062D)"
        ) {
            store.isDarkTheme = !store.isDarkTheme
            render()
        })

        // Salary & Exchange Rate card
        col.addView(settingsCard(
            "\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641",
            "${SafeFmt.money(store.salaryMinor, store.salaryCurrency)} | 1 USD = ${rateFmt.format(store.rateSypPerUsd)} SYP"
        ) { openFinanceSettingsDialog() })

        // PIN Lock card
        col.addView(settingsCard(
            "\u0642\u0641\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642 (PIN)",
            if (store.hasPin()) "\u0645\u0641\u0639\u0651\u0644 - \u0627\u0636\u063A\u0637 \u0644\u0625\u0644\u063A\u0627\u0626\u0647 \u0623\u0648 \u062A\u063A\u064A\u064A\u0631\u0647" else "\u063A\u064A\u0631 \u0645\u0641\u0639\u0651\u0644 - \u0627\u0636\u063A\u0637 \u0644\u062A\u0639\u064A\u064A\u0646 \u0631\u0645\u0632"
        ) { showPinSetupDialog() })

        // Backup card
        col.addView(settingsCard(
            "\u0646\u0633\u062E \u0627\u062D\u062A\u064A\u0627\u0637\u064A (JSON)",
            "\u0646\u0633\u062E \u062C\u0645\u064A\u0639 \u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A \u0625\u0644\u0649 \u0627\u0644\u062D\u0627\u0641\u0638\u0629"
        ) {
            copyToClipboard(store.exportJson())
            toast("\u062A\u0645 \u0646\u0633\u062E \u0627\u0644\u0646\u0633\u062E\u0629 \u0627\u0644\u0627\u062D\u062A\u064A\u0627\u0637\u064A\u0629")
        })

        // Restore card
        col.addView(settingsCard(
            "\u0627\u0633\u062A\u0639\u0627\u062F\u0629 \u0628\u064A\u0627\u0646\u0627\u062A (JSON)",
            "\u0627\u0644\u0635\u0642 \u0646\u0635 \u0627\u0644\u0646\u0633\u062E\u0629 \u0627\u0644\u0627\u062D\u062A\u064A\u0627\u0637\u064A\u0629"
        ) { showRestoreDialog() })

        col.addView(creditFooter().apply { setPadding(0, dp(32), 0, 0) })
        scroll.addView(col, matchParent())
        contentHost.addView(scroll, matchParent())
    }

    private fun settingsCard(title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SafeTheme.roundRect(p.card, p.stroke, dp(1), dp(16).toFloat())
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
            setOnClickListener { onClick() }
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(p.textPrimary)
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 12f
                setTextColor(p.textSecondary)
                setPadding(0, dp(4), 0, 0)
            })
        }
    }

    private fun showAddDebtDialog(prefillName: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val nameInput = styledInput("\u0627\u0644\u0627\u0633\u0645", InputType.TYPE_CLASS_TEXT).apply { setText(prefillName) }
        val amountInput = styledInput("\u0627\u0644\u0645\u0628\u0644\u063A", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val noteInput = styledInput("\u0645\u0644\u0627\u062D\u0638\u0629 (\u0627\u062E\u062A\u064A\u0627\u0631\u064A)", InputType.TYPE_CLASS_TEXT)

        var selectedCurrency = "USD"
        var selectedDir = "FOR_ME"

        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
        val btnUsd = TextView(this)
        val btnSyp = TextView(this)
        fun syncCur() {
            btnUsd.apply {
                text = "USD ($)"
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (selectedCurrency == "USD") Color.WHITE else p.textSecondary)
                background = if (selectedCurrency == "USD") SafeTheme.auroraButton(p, dp(12).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
            btnSyp.apply {
                text = "SYP (\u0644.\u0633)"
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (selectedCurrency == "SYP") Color.WHITE else p.textSecondary)
                background = if (selectedCurrency == "SYP") SafeTheme.auroraButton(p, dp(12).toFloat()) else SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
        }
        btnUsd.setOnClickListener { selectedCurrency = "USD"; syncCur() }
        btnSyp.setOnClickListener { selectedCurrency = "SYP"; syncCur() }
        syncCur()
        curRow.addView(btnUsd, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        curRow.addView(btnSyp, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })

        val dirRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
        val btnForMe = TextView(this)
        val btnOnMe = TextView(this)
        fun syncDir() {
            btnForMe.apply {
                text = "\u0644\u064A"
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (selectedDir == "FOR_ME") Color.WHITE else p.textSecondary)
                background = SafeTheme.roundRect(if (selectedDir == "FOR_ME") p.green else p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
            btnOnMe.apply {
                text = "\u0639\u0644\u064A\u0651"
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (selectedDir == "ON_ME") Color.WHITE else p.textSecondary)
                background = SafeTheme.roundRect(if (selectedDir == "ON_ME") p.red else p.chipBg, p.stroke, dp(1), dp(12).toFloat())
            }
        }
        btnForMe.setOnClickListener { selectedDir = "FOR_ME"; syncDir() }
        btnOnMe.setOnClickListener { selectedDir = "ON_ME"; syncDir() }
        syncDir()
        dirRow.addView(btnForMe, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        dirRow.addView(btnOnMe, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })

        box.addView(nameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(amountInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        box.addView(curRow)
        box.addView(dirRow)
        box.addView(noteInput)

        AlertDialog.Builder(this)
            .setTitle("\u0625\u0636\u0627\u0641\u0629 \u062F\u064A\u0646")
            .setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val name = nameInput.text.toString().trim()
                val minor = SafeFmt.parseMinor(amountInput.text.toString(), selectedCurrency)
                if (name.isEmpty() || minor == null) {
                    toast("\u062A\u0623\u0643\u062F \u0645\u0646 \u0627\u0644\u0627\u0633\u0645 \u0648\u0627\u0644\u0645\u0628\u0644\u063A")
                    return@setPositiveButton
                }
                store.entries.add(
                    DebtEntry(
                        personName = name,
                        currency = selectedCurrency,
                        direction = selectedDir,
                        amountMinor = minor,
                        note = noteInput.text.toString().trim()
                    )
                )
                store.save()
                render()
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
            .show()
    }

    private fun showPaymentDialog(entry: DebtEntry) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val rem = entry.remainingMinor()
        val amountInput = styledInput("\u0627\u0644\u0645\u0628\u0644\u063A (\u0627\u0644\u0645\u062A\u0628\u0642\u064A ${SafeFmt.money(rem, entry.currency)})", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val noteInput = styledInput("\u0645\u0644\u0627\u062D\u0638\u0629 (\u0627\u062E\u062A\u064A\u0627\u0631\u064A)", InputType.TYPE_CLASS_TEXT)
        box.addView(amountInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(noteInput)

        AlertDialog.Builder(this)
            .setTitle("\u062F\u0641\u0639\u0629 \u062C\u0632\u0626\u064A\u0629")
            .setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val minor = SafeFmt.parseMinor(amountInput.text.toString(), entry.currency)
                if (minor == null || minor > rem) {
                    toast("\u0627\u0644\u0645\u0628\u0644\u063A \u063A\u064A\u0631 \u0635\u0627\u0644\u062D")
                    return@setPositiveButton
                }
                entry.payments.add(Payment(amountMinor = minor, note = noteInput.text.toString().trim()))
                store.save()
                render()
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
            .show()
    }

    private fun showReportDialog(name: String) {
        val report = store.buildPersonReport(name)
        AlertDialog.Builder(this)
            .setTitle("\u062A\u0642\u0631\u064A\u0631 \u0648\u0645\u0634\u0627\u0631\u0643\u0629")
            .setMessage(report)
            .setPositiveButton("\u0648\u0627\u062A\u0633\u0627\u0628") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, report)
                    setPackage("com.whatsapp")
                }
                try {
                    startActivity(intent)
                } catch (_: Exception) {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, report)
                    }, "\u0645\u0634\u0627\u0631\u0643\u0629"))
                }
            }
            .setNeutralButton("\u0646\u0633\u062E") { _, _ ->
                copyToClipboard(report)
                toast("\u062A\u0645 \u0627\u0644\u0646\u0633\u062E")
            }
            .setNegativeButton("\u0625\u063A\u0644\u0627\u0642", null)
            .show()
    }

    private fun refreshRateAsync(silent: Boolean, onDone: ((Double?) -> Unit)? = null) {
        Thread {
            val fetched = RateFetcher.fetchUsdToSyp()
            runOnUiThread {
                if (fetched != null) {
                    store.rateSypPerUsd = fetched
                    store.rateLastUpdated = SafeFmt.date(System.currentTimeMillis())
                    if (!silent) toast("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0633\u0639\u0631: ${rateFmt.format(fetched)} SYP")
                    render()
                } else if (!silent) {
                    toast("\u062A\u0639\u0630\u0631 \u062C\u0644\u0628 \u0627\u0644\u0633\u0639\u0631 \u062A\u0644\u0642\u0627\u0626\u064A\u0627\u064B")
                }
                onDone?.invoke(fetched)
            }
        }.start()
    }

    private fun openFinanceSettingsDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val salIn = styledInput("\u0627\u0644\u0631\u0627\u062A\u0628 \u0627\u0644\u0634\u0647\u0631\u064A", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            val plain = if (store.salaryCurrency == "SYP") store.salaryMinor.toString()
                        else java.math.BigDecimal(store.salaryMinor).divide(java.math.BigDecimal(100), 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            setText(if (store.salaryMinor == 0L) "" else plain)
        }
        var selCurr = store.salaryCurrency
        val curRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(8)) }
        val bUsd = TextView(this)
        val bSyp = TextView(this)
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

        val rateIn = styledInput("1 USD = SYP", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).apply {
            setText(store.rateSypPerUsd.toLong().toString())
        }
        val infoTxt = TextView(this).apply {
            text = if (store.rateLastUpdated.isNotEmpty()) "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${store.rateLastUpdated}" else "\u0627\u0644\u0633\u0639\u0631 \u0627\u0644\u062D\u0627\u0644\u064A \u064A\u062F\u0648\u064A"
            textSize = 11f
            setTextColor(p.textSecondary)
            setPadding(0, dp(2), 0, dp(6))
        }
        val autoBtn = pillBtn(
            if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644"
            else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641",
            if (store.autoUpdateRate) p.green else p.textSecondary
        ) {}
        autoBtn.setOnClickListener {
            store.autoUpdateRate = !store.autoUpdateRate
            autoBtn.text = if (store.autoUpdateRate) "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0641\u0639\u0651\u0644"
                           else "\u062A\u062D\u062F\u064A\u062B \u062A\u0644\u0642\u0627\u0626\u064A: \u0645\u0648\u0642\u0648\u0641"
            autoBtn.setTextColor(if (store.autoUpdateRate) p.green else p.textSecondary)
        }
        val nowBtn = primaryBtn("\u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0633\u0639\u0631 \u0627\u0644\u0622\u0646") {}
        nowBtn.setOnClickListener {
            nowBtn.text = "..."
            refreshRateAsync(silent = false) { fetched ->
                nowBtn.text = "\u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0633\u0639\u0631 \u0627\u0644\u0622\u0646"
                if (fetched != null) {
                    rateIn.setText(fetched.toLong().toString())
                    infoTxt.text = "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B: ${store.rateLastUpdated}"
                }
            }
        }
        box.addView(salIn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        box.addView(curRow)
        box.addView(rateIn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        box.addView(infoTxt)
        box.addView(autoBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        box.addView(nowBtn)

        AlertDialog.Builder(this)
            .setTitle("\u0627\u0644\u0631\u0627\u062A\u0628 \u0648\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641")
            .setView(box)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val sal = SafeFmt.parseMinor(salIn.text.toString(), selCurr) ?: 0L
                val r = rateIn.text.toString().trim().toDoubleOrNull() ?: 13000.0
                if (r <= 0.0) { toast("\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 \u063A\u064A\u0631 \u0635\u062D\u064A\u062D"); return@setPositiveButton }
                store.salaryCurrency = selCurr
                store.salaryMinor = sal
                store.rateSypPerUsd = r
                render()
                toast("\u062A\u0645 \u0627\u0644\u062D\u0641\u0638")
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
            .show()
    }

    private fun showPinSetupDialog() {
        val input = styledInput("\u0623\u062F\u062E\u0644 4 \u0623\u0631\u0642\u0627\u0645", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        val b = AlertDialog.Builder(this)
            .setTitle("\u0642\u0641\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642")
            .setView(input)
            .setPositiveButton("\u062D\u0641\u0638") { _, _ ->
                val pin = input.text.toString().trim()
                if (pin.length < 4) {
                    toast("\u0623\u062F\u062E\u0644 4 \u0623\u0631\u0642\u0627\u0645 \u0639\u0644\u0649 \u0627\u0644\u0623\u0642\u0644")
                } else {
                    store.setPin(pin)
                    toast("\u062A\u0645 \u062A\u0641\u0639\u064A\u0644 \u0627\u0644\u0642\u0641\u0644")
                    render()
                }
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
        if (store.hasPin()) {
            b.setNeutralButton("\u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u0642\u0641\u0644") { _, _ ->
                store.clearPin()
                toast("\u062A\u0645 \u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u0642\u0641\u0644")
                render()
            }
        }
        b.show()
    }

    private fun showRestoreDialog() {
        val input = styledInput("JSON", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        AlertDialog.Builder(this)
            .setTitle("\u0627\u0633\u062A\u0639\u0627\u062F\u0629 JSON")
            .setView(input)
            .setPositiveButton("\u0627\u0633\u062A\u0639\u0627\u062F\u0629") { _, _ ->
                if (store.importJson(input.text.toString())) {
                    toast("\u062A\u0645\u062A \u0627\u0644\u0627\u0633\u062A\u0639\u0627\u062F\u0629")
                    currentScreen = "HOME"
                    render()
                } else {
                    toast("\u0646\u0635 JSON \u063A\u064A\u0631 \u0635\u0627\u0644\u062D")
                }
            }
            .setNegativeButton("\u0625\u0644\u063A\u0627\u0621", null)
            .show()
    }

    private fun styledInput(hintText: String, type: Int): EditText = EditText(this).apply {
        hint = hintText
        inputType = type
        textSize = 14f
        setTextColor(p.textPrimary)
        setHintTextColor(p.textSecondary)
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(14).toFloat())
        setPadding(dp(14), dp(11), dp(14), dp(11))
    }

    private fun pillBtn(label: String, color: Int = p.textPrimary, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        gravity = Gravity.CENTER
        background = SafeTheme.roundRect(p.chipBg, p.stroke, dp(1), dp(16).toFloat())
        setPadding(dp(14), dp(9), dp(14), dp(9))
        setOnClickListener { onClick() }
    }

    private fun primaryBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = SafeTheme.auroraButton(p, dp(18).toFloat())
        setPadding(dp(20), dp(12), dp(20), dp(12))
        setOnClickListener { onClick() }
    }

    private fun creditFooter(): TextView = TextView(this).apply {
        text = "\u062A\u0645 \u062A\u0637\u0648\u064A\u0631\u0647 \u0628\u0648\u0627\u0633\u0637\u0629 \u0627\u0628\u0648 \u0633\u0646\u062F"
        textSize = 12f
        setTextColor(p.textSecondary)
        gravity = Gravity.CENTER
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Safe", text))
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun matchParent() = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
}
