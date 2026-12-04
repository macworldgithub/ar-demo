package com.arfood.demo

import android.content.Context
import java.io.File

/**
 * Lightweight uncaught-exception logger so on-device Kotlin/Java crashes can be
 * inspected directly on the next app launch without needing USB/ADB.
 */
object CrashReporter {
    private const val CRASH_FILE = "last_crash.txt"
    @Volatile
    private var installed = false

    fun install(appContext: Context) {
        if (installed) return
        installed = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = buildString {
                    appendLine("Thread: ${thread.name}")
                    appendLine(throwable.stackTraceToString())
                }
                File(appContext.filesDir, CRASH_FILE).writeText(report)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? {
        val file = File(context.filesDir, CRASH_FILE)
        return if (file.exists()) {
            runCatching { file.readText().takeIf { it.isNotBlank() } }.getOrNull()
        } else {
            null
        }
    }

    fun clearLastCrash(context: Context) {
        runCatching { File(context.filesDir, CRASH_FILE).delete() }
    }
}

