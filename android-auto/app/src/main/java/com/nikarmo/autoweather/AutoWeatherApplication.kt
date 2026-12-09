package com.nikarmo.autoweather

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Installs a lightweight process-wide uncaught exception handler that captures any fatal
 * startup/runtime crash and displays it in an isolated pure-View CrashReportActivity
 * so errors can be diagnosed directly on-device without adb/logcat.
 */
class AutoWeatherApplication : Application() {

    companion object {
        const val CRASH_FILE_NAME = "last_crash_report.txt"
        private val handlerInstalled = AtomicBoolean(false)
        private val handlingCrash = AtomicBoolean(false)
        @Volatile
        private var storedContext: Context? = null

        fun installCrashHandler(context: Context) {
            storedContext = context.applicationContext ?: context
            if (!handlerInstalled.compareAndSet(false, true)) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                if (handlingCrash.compareAndSet(false, true)) {
                    try {
                        val ctx = storedContext ?: context
                        val report = formatCrashReport(thread, throwable)
                        saveCrashReport(ctx, report)
                        launchCrashViewer(ctx, report)
                        Thread.sleep(350L)
                    } catch (_: Throwable) {
                        previous?.uncaughtException(thread, throwable)
                        return@setDefaultUncaughtExceptionHandler
                    }
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                } else {
                    previous?.uncaughtException(thread, throwable)
                }
            }
        }

        fun reportAndShowCrash(context: Context, throwable: Throwable) {
            val appCtx = context.applicationContext ?: context
            val report = formatCrashReport(Thread.currentThread(), throwable)
            saveCrashReport(appCtx, report)
            launchCrashViewer(appCtx, report)
        }

        private fun formatCrashReport(thread: Thread, throwable: Throwable): String {
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            pw.println("Auto Weather Crash Report")
            pw.println("Time: $ts")
            pw.println("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            pw.println("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            pw.println("Thread: ${thread.name}")
            pw.println("----------------------------------------")
            throwable.printStackTrace(pw)
            pw.flush()
            return sw.toString().take(12_000)
        }

        private fun saveCrashReport(context: Context, report: String) {
            runCatching {
                File(context.filesDir, CRASH_FILE_NAME).writeText(report, Charsets.UTF_8)
            }
        }

        private fun launchCrashViewer(context: Context, report: String) {
            val intent = Intent(context, CrashReportActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(CrashReportActivity.EXTRA_CRASH_TEXT, report)
            }
            context.startActivity(intent)
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        installCrashHandler(base)
    }

    override fun onCreate() {
        super.onCreate()
        installCrashHandler(this)
    }
}
