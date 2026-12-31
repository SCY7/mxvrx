package com.mxvrx.player

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Isolated crash-report screen running in `:crash` process.
 * Ensures any unexpected runtime exception displays an actionable stack trace with
 * one-tap Copy & Restart instead of Android's opaque "App keeps stopping" dialog.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = intent.getStringExtra(EXTRA_REPORT) ?: "No crash details available."

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0D16"))
            setPadding(40, 80, 40, 48)
        }

        val title = TextView(this).apply {
            text = "MXG Caught a Crash"
            textSize = 22f
            setTextColor(Color.parseColor("#FCA5A5"))
            setTypeface(typeface, Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "Please copy this report and share it so this exact bug can be fixed."
            textSize = 14f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 12, 0, 24)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 24)
        }
        val copyBtn = Button(this).apply {
            text = "Copy Report"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("MXG Crash Report", report))
                Toast.makeText(this@CrashReportActivity, "Crash report copied!", Toast.LENGTH_SHORT).show()
            }
        }
        val restartBtn = Button(this).apply {
            text = "Restart App"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                if (launch != null) startActivity(launch)
                finish()
            }
        }
        btnRow.addView(copyBtn)
        btnRow.addView(restartBtn)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setBackgroundColor(Color.parseColor("#181524"))
        }
        val traceView = TextView(this).apply {
            text = report
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextIsSelectable(true)
            setPadding(24, 24, 24, 24)
        }
        scroll.addView(traceView)

        root.addView(title)
        root.addView(subtitle)
        root.addView(btnRow)
        root.addView(scroll)
        setContentView(root)
    }

    companion object {
        const val EXTRA_REPORT = "crash_report"

        fun formatReport(throwable: Throwable): String = buildString {
            appendLine("MXG Crash Report")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("----------------------------------------")
            append(throwable.stackTraceToString())
        }
    }
}
