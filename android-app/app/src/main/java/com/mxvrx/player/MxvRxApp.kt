package com.mxvrx.player

import android.app.Application
import android.content.Intent
import android.util.Log
import com.mxvrx.player.core.MxvRxNative
import java.io.File
import kotlin.system.exitProcess

class MxvRxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        runCatching {
            val historyFile = File(filesDir, "mxvrx_history.json")
            MxvRxNative.init(historyFile.absolutePath)
        }.onFailure {
            Log.e("MxvRxApp", "Failed to initialize Rust native core", it)
        }
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = runCatching {
                CrashReportActivity.formatReport(throwable)
            }.getOrDefault("${throwable::class.java.name}: ${throwable.message}")
            runCatching {
                File(filesDir, "last_crash.txt").writeText(report)
                val intent = Intent(this, CrashReportActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra(CrashReportActivity.EXTRA_REPORT, report)
                }
                startActivity(intent)
            }.onFailure {
                previous?.uncaughtException(thread, throwable)
            }
            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(1)
        }
    }
}
