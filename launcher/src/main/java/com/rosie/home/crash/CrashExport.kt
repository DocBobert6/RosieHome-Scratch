package com.rosie.home.crash

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * S1 crash export (D-S26): on-device crash export ONLY. A caught crash
 * is written to a file the user can send; nothing leaves the phone on
 * its own — no network, no upload, no reporting SDK.
 */
object CrashExport {
    const val FILE_NAME = "rosie-last-crash.txt"

    fun crashFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun hasCrash(context: Context): Boolean = crashFile(context).exists()

    fun readCrash(context: Context): String? =
        try {
            crashFile(context).takeIf { it.exists() }?.readText()
        } catch (e: Exception) {
            null
        }

    fun writeCrash(context: Context, throwable: Throwable) {
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val writer = java.io.StringWriter()
            throwable.printStackTrace(java.io.PrintWriter(writer))
            val text = buildString {
                appendLine("Rosie Home 0.1.0-s1 — last crash")
                appendLine("Time: $stamp")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} SDK=${Build.VERSION.SDK_INT} release=${Build.VERSION.RELEASE}")
                appendLine("---")
                append(writer.toString())
            }
            crashFile(context).writeText(text)
        } catch (ignored: Exception) {
            // The crash handler must never throw.
        }
    }
}

/** Application class: installs the crash handler before anything else runs. */
class RosieApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            CrashExport.writeCrash(this, throwable)
            // Chain to the previous handler (system crash dialog / process kill).
            previous?.uncaughtException(thread, throwable)
        }
    }
}
