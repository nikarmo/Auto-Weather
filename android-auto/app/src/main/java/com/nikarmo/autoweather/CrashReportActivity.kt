package com.nikarmo.autoweather

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Pure Android View fallback screen running in an isolated `:crash` process.
 * Has zero Compose / Material / AndroidX dependencies so it always opens even when
 * the main UI framework or startup initialization fails.
 */
class CrashReportActivity : Activity() {

    companion object {
        const val EXTRA_CRASH_TEXT = "extra_crash_text"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val extraCrashText = intent?.getStringExtra(EXTRA_CRASH_TEXT)
        val crashText = if (!extraCrashText.isNullOrBlank()) {
            extraCrashText
        } else {
            runCatching {
                File(filesDir, AutoWeatherApplication.CRASH_FILE_NAME).readText(Charsets.UTF_8)
            }.getOrNull() ?: "Brak zapisanego szczegółu błędu."
        }

        val dp = resources.displayMetrics.density
        fun dpPx(v: Int): Int = (v * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F17"))
            setPadding(dpPx(16), dpPx(44), dpPx(16), dpPx(24))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val title = TextView(this).apply {
            text = "Auto Weather — Raport błędu"
            setTextColor(Color.parseColor("#F87171"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Kliknij „Kopiuj błąd” i wklej treść w czacie, żebym mógł od razu naprawić przyczynę."
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dpPx(6), 0, dpPx(12))
        }
        root.addView(subtitle)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpPx(12))
        }

        val copyBtn = Button(this).apply {
            text = "Kopiuj błąd"
            setBackgroundColor(Color.parseColor("#2563EB"))
            setTextColor(Color.WHITE)
            setAllCaps(false)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpPx(8)
            }
            setOnClickListener {
                runCatching {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Auto Weather Crash", crashText))
                    Toast.makeText(this@CrashReportActivity, "Skopiowano błąd do schowka", Toast.LENGTH_SHORT).show()
                }
            }
        }
        btnRow.addView(copyBtn)

        val resetBtn = Button(this).apply {
            text = "Resetuj dane"
            setBackgroundColor(Color.parseColor("#334155"))
            setTextColor(Color.WHITE)
            setAllCaps(false)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dpPx(8)
            }
            setOnClickListener {
                runCatching {
                    getSharedPreferences("oneui_auto_weather_prefs", Context.MODE_PRIVATE).edit().clear().commit()
                    getSharedPreferences("oneui_auto_weather_alerts", Context.MODE_PRIVATE).edit().clear().commit()
                    Toast.makeText(this@CrashReportActivity, "Wyczyszczono ustawienia", Toast.LENGTH_SHORT).show()
                    relaunchMain()
                }
            }
        }
        btnRow.addView(resetBtn)

        val retryBtn = Button(this).apply {
            text = "Uruchom"
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.WHITE)
            setAllCaps(false)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f)
            setOnClickListener { relaunchMain() }
        }
        btnRow.addView(retryBtn)

        root.addView(btnRow)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(dpPx(12), dpPx(12), dpPx(12), dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }

        val logView = TextView(this).apply {
            text = crashText
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scroll.addView(logView)
        root.addView(scroll)

        setContentView(root)
    }

    private fun relaunchMain() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
        }
        finish()
    }
}
