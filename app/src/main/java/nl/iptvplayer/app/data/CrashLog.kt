package nl.iptvplayer.app.data

import android.content.Context
import android.os.Build
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Keeps the last crash on the TV and sends it to the Gallo server at the next start, so a crash can be fixed
 * instead of guessed at. Only the technical error goes out: the login (server, user name and password) is
 * blanked out first, and nothing in it identifies the account.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"
    private const val MAX_CHARS = 16_000

    fun install(context: Context, version: String, secrets: () -> List<String>) {
        val file = File(context.filesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val hidden = runCatching(secrets).getOrDefault(emptyList())
                file.writeText(report(thread.name, error, version, hidden))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun report(thread: String, error: Throwable, version: String, secrets: List<String>): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = buildString {
            appendLine("version: $version")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            appendLine("thread: $thread")
            append(trace)
        }
        return scrub(text, secrets).take(MAX_CHARS)
    }

    /** Replaces every secret in [text] with ***, longest first (a password can contain the user name). */
    fun scrub(text: String, secrets: List<String>): String =
        secrets.filter { it.length >= 3 }.distinct().sortedByDescending { it.length }
            .fold(text) { t, s -> t.replace(s, "***", ignoreCase = true) }

    /** "http://line.example.com:8080/" → "line.example.com". */
    fun hostOf(server: String): String = server.substringAfter("://").substringBefore("/").substringBefore(":")

    /** Sends a stored crash; it is removed once the server has it. Blocking: call off the main thread. */
    fun sendPending(context: Context, http: OkHttpClient, baseUrl: String = MetadataClient.SERVER) {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return
        runCatching {
            val body = file.readText().toRequestBody("text/plain; charset=utf-8".toMediaType())
            http.newCall(Request.Builder().url("$baseUrl/api/crash").post(body).build()).execute().use {
                if (it.isSuccessful) file.delete()
            }
        }
    }
}
