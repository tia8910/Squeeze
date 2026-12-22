package com.squeeze.app.data

import android.content.Context
import android.os.Build
import com.squeeze.app.BuildConfig
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * What went wrong the last time the app stopped or a scan could not finish.
 *
 * Kept as one small text file on the phone and sent nowhere. It holds the app version, the phone
 * and the place in the code, and nothing about the person. Settings offers it to share by hand.
 */
object CrashNote {

    private const val MAX = 12_000

    private fun file(context: Context) = File(context.filesDir, "last_problem.txt")

    /** Notes [error], met while doing [what]. Never throws: it runs while something is already wrong. */
    fun write(context: Context, what: String, error: Throwable) {
        runCatching {
            val text = "Squeeze ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${Build.VERSION.SDK_INT}, " +
                "${Build.MANUFACTURER} ${Build.MODEL}\n$what\n${error.stackTraceToString()}"
            android.util.Log.e("SqueezeNote", text.take(3_500))
            file(context).writeText(text.take(MAX))
        }
    }

    /**
     * For `launch`: an error in [what] is noted and [otherwise] says so on screen, where it would
     * have closed the app. Cancelling is not an error and does not come here.
     */
    fun guard(context: Context, what: String, otherwise: () -> Unit) = CoroutineExceptionHandler { _, error ->
        write(context, what, error)
        otherwise()
    }

    fun read(context: Context): String? = runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull()

    /**
     * A stop below the app's own code (a camera or model library) leaves nothing to catch. The
     * phone remembers it, so it is asked at the next start.
     */
    private fun askThePhone(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val last = context.getSystemService(android.app.ActivityManager::class.java)
                .getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return
            val why = when (last.reason) {
                android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "stopped in a library"
                android.app.ApplicationExitInfo.REASON_ANR -> "stopped answering"
                android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "was closed for memory"
                else -> return
            }
            val note = file(context)
            if (note.exists() && note.lastModified() >= last.timestamp) return
            val trace = if (last.reason == android.app.ApplicationExitInfo.REASON_ANR) {
                runCatching { last.traceInputStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            } else {
                ""
            }
            note.writeText(
                ("Squeeze ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${Build.VERSION.SDK_INT}, " +
                    "${Build.MANUFACTURER} ${Build.MODEL}\nThe app $why: ${last.description.orEmpty()}, " +
                    "signal ${last.status}, memory ${last.pss / 1024} MB\n$trace").take(MAX),
            )
        }
    }

    /** Notes whatever closes the app, then lets the phone handle it as it always does. */
    fun watch(context: Context) {
        val app = context.applicationContext
        Thread({ askThePhone(app) }, "squeeze-last-exit").start()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(app, "The app closed (${thread.name})", error)
            before?.uncaughtException(thread, error)
        }
    }
}
