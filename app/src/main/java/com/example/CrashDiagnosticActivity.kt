package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class CrashDiagnosticActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val traceFromIntent = intent?.getStringExtra(EXTRA_TRACE).orEmpty()
        val storedTrace = runCatching {
            getSharedPreferences(VyoraApplication.CRASH_PREFS, Context.MODE_PRIVATE)
                .getString(VyoraApplication.KEY_LAST_CRASH_TRACE, "")
                .orEmpty()
        }.getOrDefault("")
        val fullTrace = traceFromIntent.ifBlank { storedTrace }.ifBlank {
            "No crash details recorded (VYORA v${BuildConfig.VERSION_NAME} Build ${BuildConfig.VERSION_CODE})."
        }

        val padPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            16f,
            resources.displayMetrics
        ).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(padPx, padPx * 2, padPx, padPx)
        }

        val titleView = TextView(this).apply {
            text = "تعذر تشغيل VYORA (v${BuildConfig.VERSION_NAME} - Build ${BuildConfig.VERSION_CODE})"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, padPx / 2)
        }
        root.addView(titleView)

        val subtitleView = TextView(this).apply {
            text = "يرجى نسخ تفاصيل الخطأ بالأسفل وإرسالها لحل المشكلة فوراً:"
            setTextColor(Color.parseColor("#9FB2D4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, 0, padPx)
        }
        root.addView(subtitleView)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, padPx)
        }

        val copyBtn = Button(this).apply {
            text = "نسخ التقرير"
            setOnClickListener {
                runCatching {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("VYORA Crash Log", fullTrace))
                    Toast.makeText(this@CrashDiagnosticActivity, "تم نسخ تقرير الخطأ", Toast.LENGTH_SHORT).show()
                }
            }
        }
        btnRow.addView(copyBtn)

        val restartBtn = Button(this).apply {
            text = "إعادة المحاولة"
            setOnClickListener {
                runCatching {
                    val launchIntent = Intent(this@CrashDiagnosticActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(launchIntent)
                }
                finish()
            }
        }
        btnRow.addView(restartBtn)
        root.addView(btnRow)

        val traceView = TextView(this).apply {
            text = fullTrace
            setTextColor(Color.parseColor("#FCA5A5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }

        val scroll = ScrollView(this).apply {
            addView(traceView)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    companion object {
        const val EXTRA_TRACE = "extra_crash_trace"
    }
}
