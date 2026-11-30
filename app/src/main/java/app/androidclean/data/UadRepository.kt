package app.androidclean.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * The Universal Android Debloater (UAD-ng) package list, GPL-3.0.
 * A snapshot ships in assets; "Update database" downloads the newest one.
 */
class UadRepository(private val context: Context, private val http: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val lock = Mutex()
    private var cache: Map<String, UadEntry>? = null
    private val local get() = File(context.filesDir, "uad_lists.json")

    suspend fun get(): Map<String, UadEntry> = lock.withLock {
        cache ?: withContext(Dispatchers.IO) {
            val text = if (local.exists()) local.readText()
            else context.assets.open("uad_lists.json").bufferedReader().use { it.readText() }
            runCatching { decode(text) }.getOrElse {
                local.delete()
                decode(context.assets.open("uad_lists.json").bufferedReader().use { r -> r.readText() })
            }
        }.also { cache = it }
    }

    private fun decode(text: String): Map<String, UadEntry> =
        json.decodeFromString<Map<String, UadEntry>>(text)

    /** Returns the number of entries in the downloaded list. */
    suspend fun update(): Int = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(URL).build()
        val body = http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            resp.body!!.string()
        }
        val parsed = decode(body) // validate before replacing
        check(parsed.size > 1000) { "List looks incomplete" }
        local.writeText(body)
        lock.withLock { cache = parsed }
        parsed.size
    }

    companion object {
        const val URL =
            "https://raw.githubusercontent.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation/main/resources/assets/uad_lists.json"
    }
}
