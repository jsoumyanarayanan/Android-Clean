package app.androidclean.data

import android.app.WallpaperManager
import android.content.Context
import app.androidclean.adb.AdbClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

data class Wallpaper(
    val id: String,
    val thumb: String,
    val full: String,
    val title: String,
    val credit: String,
    val color: String? = null,
)

enum class WallSource(val title: String) {
    TOP("Top"), LATEST("Latest"), RANDOM("Random"), BING("Bing daily")
}

/** Wallhaven (free API, no key for safe-for-work images) and Bing's image of the day. */
class WallpaperRepository(private val context: Context, private val http: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable private data class WhThumbs(val large: String = "", val small: String = "")
    @Serializable private data class WhItem(
        val id: String, val path: String, val resolution: String = "",
        val thumbs: WhThumbs = WhThumbs(), val colors: List<String> = emptyList(),
    )
    @Serializable private data class WhResp(val data: List<WhItem> = emptyList())
    @Serializable private data class BingImg(val urlbase: String, val title: String = "", val copyright: String = "", val hsh: String = "")
    @Serializable private data class BingResp(val images: List<BingImg> = emptyList())

    suspend fun load(source: WallSource, page: Int, query: String, landscape: Boolean): List<Wallpaper> =
        withContext(Dispatchers.IO) {
            if (source == WallSource.BING) return@withContext bing(page, landscape)
            val url = "https://wallhaven.cc/api/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("purity", "100") // safe for work only
                .addQueryParameter("categories", "111")
                .addQueryParameter("ratios", if (landscape) "landscape" else "portrait")
                .addQueryParameter("atleast", if (landscape) "1920x1080" else "1080x1920")
                .addQueryParameter("sorting", when (source) {
                    WallSource.TOP -> "toplist"; WallSource.LATEST -> "date_added"; else -> "random"
                })
                .addQueryParameter("topRange", "1M")
                .addQueryParameter("page", page.toString())
                .apply { if (query.isNotBlank()) addQueryParameter("q", query.trim()) }
                .build()
            val body = get(url.toString())
            json.decodeFromString<WhResp>(body).data.map {
                Wallpaper(it.id, it.thumbs.large.ifBlank { it.path }, it.path, it.resolution, "wallhaven.cc", it.colors.firstOrNull())
            }
        }

    private fun bing(page: Int, landscape: Boolean): List<Wallpaper> {
        if (page > 1) return emptyList() // Bing only keeps ~8 days
        val body = get("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=en-IN")
        val size = if (landscape) "1920x1080" else "1080x1920"
        return json.decodeFromString<BingResp>(body).images.map {
            val base = "https://www.bing.com" + it.urlbase
            Wallpaper(it.hsh.ifBlank { it.urlbase }, "${base}_$size.jpg", "${base}_UHD.jpg", it.title, it.copyright)
        }
    }

    private fun get(url: String): String =
        http.newCall(Request.Builder().url(url).header("User-Agent", "AndroidClean/1.0").build()).execute().use {
            check(it.isSuccessful) { if (it.code == 429) "Too many requests, wait a minute" else "HTTP ${it.code}" }
            it.body!!.string()
        }

    suspend fun download(w: Wallpaper): File = withContext(Dispatchers.IO) {
        val f = File(context.cacheDir, "wall_${w.id.hashCode()}.jpg")
        if (!f.exists() || f.length() == 0L) {
            http.newCall(Request.Builder().url(w.full).build()).execute().use { r ->
                check(r.isSuccessful) { "Download failed (${r.code})" }
                f.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
            }
        }
        f
    }

    enum class Target { HOME, LOCK, BOTH }

    suspend fun setOnThisPhone(w: Wallpaper, target: Target) = withContext(Dispatchers.IO) {
        val f = download(w)
        val wm = WallpaperManager.getInstance(context)
        val which = when (target) {
            Target.HOME -> WallpaperManager.FLAG_SYSTEM
            Target.LOCK -> WallpaperManager.FLAG_LOCK
            Target.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        f.inputStream().use { wm.setStream(it, null, true, which) }
    }

    /**
     * Copies the image to the connected device's Pictures folder and opens its
     * "Set as wallpaper" screen. Returns a message for the user.
     */
    suspend fun sendToDevice(w: Wallpaper, adb: AdbClient): String {
        val f = download(w)
        val name = "AC_${w.id.filter { it.isLetterOrDigit() }.takeLast(24)}.jpg"
        val path = "/sdcard/Pictures/AndroidClean/$name"
        adb.shell("mkdir -p /sdcard/Pictures/AndroidClean")
        f.inputStream().use { adb.push(it, path) }
        adb.shell("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$path")
        var id: String? = null
        repeat(4) {
            if (id == null) {
                delay(900)
                val q = adb.shell("content query --uri content://media/external/images/media --projection _id --where \"_data='$path'\"")
                id = Regex("_id=(\\d+)").find(q)?.groupValues?.get(1)
            }
        }
        val uri = id?.let { "content://media/external/images/media/$it" } ?: "file://$path"
        val (out, code) = adb.shellWithCode(
            "am start -a android.intent.action.ATTACH_DATA -c android.intent.category.DEFAULT -t image/jpeg -d $uri"
        )
        return if (code == 0 && !out.contains("Error")) "Sent. Pick \"Wallpaper\" on the device to apply it."
        else "Saved to Pictures/AndroidClean on the device. Set it from its Gallery."
    }
}
