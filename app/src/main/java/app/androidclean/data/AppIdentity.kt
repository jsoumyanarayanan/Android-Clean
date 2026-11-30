package app.androidclean.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.TypedValue
import app.androidclean.adb.AdbClient
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Reads an app's real name and icon from another device without copying the whole APK.
 *
 * Only AndroidManifest.xml + resources.arsc are pulled (with the device's own `unzip -p`),
 * packed into a tiny local APK and opened with PackageManager. Then the icon resource is
 * resolved to its file inside the APK, and just those files (plus whatever an adaptive /
 * layered icon XML points to) are pulled too.
 */
class AppIdentity(private val context: Context, private val adb: AdbClient) {

    data class Identity(val label: String?, val icon: Bitmap?)

    private val pm: PackageManager = context.packageManager
    private var unzipOk: Boolean? = null

    suspend fun hasUnzip(): Boolean = unzipOk ?: run {
        val out = adb.shell("unzip -h >/dev/null 2>&1 && echo yes || echo no").trim()
        (out.endsWith("yes")).also { unzipOk = it }
    }

    fun reset() { unzipOk = null }

    suspend fun read(pkg: String, apk: String): Identity? {
        require(!apk.contains('\'')) { "Unexpected path" }
        if (!hasUnzip()) return null
        val work = File(context.cacheDir, "ident/$pkg").apply { deleteRecursively(); mkdirs() }
        try {
            val files = linkedMapOf<String, File>() // entry name -> local copy
            suspend fun pull(entry: String): Boolean {
                if (entry in files) return true
                if (entry.contains('\'') || entry.contains("..")) return false
                val f = File(work, "e${files.size}")
                f.outputStream().use { adb.execToStream("unzip -p '$apk' '$entry'", it) }
                if (f.length() == 0L) { f.delete(); return false }
                files[entry] = f
                return true
            }
            if (!pull("AndroidManifest.xml") || !pull("resources.arsc")) return null

            var round = 0
            var (ai, res) = open(work, files, round) ?: return null
            val label = runCatching { ai.loadLabel(pm).toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != pkg }

            // Walk the icon resource and everything it references, pulling files as needed.
            val iconId = if (ai.icon != 0) ai.icon else return Identity(label, null)
            val queue = ArrayDeque(listOf(iconId))
            val seen = mutableSetOf<Int>()
            var pendingXml = mutableListOf<Int>()
            while (round < 4) {
                var added = false
                while (queue.isNotEmpty()) {
                    val id = queue.removeFirst()
                    if (!seen.add(id)) continue
                    val path = resolvePath(res, id) ?: continue
                    if (pull(path)) added = true
                    if (path.endsWith(".xml")) pendingXml += id
                }
                if (!added && pendingXml.isEmpty()) break
                round++
                val reopened = open(work, files, round) ?: break
                ai = reopened.first; res = reopened.second
                // Now that the XML files exist locally, find what they point to.
                val xmls = pendingXml; pendingXml = mutableListOf()
                xmls.forEach { queue.addAll(references(res, it)) }
                if (queue.isEmpty()) break
            }
            val icon = runCatching { render(ai.loadIcon(pm)) }.getOrNull()
            return Identity(label, icon)
        } finally {
            work.deleteRecursively()
        }
    }

    /** Builds mini APK number [round] from the pulled entries and opens it. */
    private fun open(dir: File, files: Map<String, File>, round: Int): Pair<ApplicationInfo, Resources>? {
        val apk = File(dir, "mini$round.apk") // new name each round: Resources are cached per path
        ZipOutputStream(apk.outputStream().buffered()).use { zos ->
            files.forEach { (name, f) ->
                val crc = CRC32()
                f.inputStream().buffered().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = input.read(buf); if (n < 0) break; crc.update(buf, 0, n) }
                }
                val e = ZipEntry(name).apply {
                    method = ZipEntry.STORED; size = f.length(); compressedSize = f.length(); this.crc = crc.value
                }
                zos.putNextEntry(e)
                f.inputStream().buffered().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        val info = pm.getPackageArchiveInfo(apk.path, 0) ?: return null
        val ai = info.applicationInfo ?: return null
        ai.sourceDir = apk.path
        ai.publicSourceDir = apk.path
        val res = runCatching { pm.getResourcesForApplication(ai) }.getOrNull() ?: return null
        return ai to res
    }

    private fun resolvePath(res: Resources, id: Int): String? = runCatching {
        val tv = TypedValue()
        res.getValue(id, tv, true)
        tv.string?.toString()?.takeIf { it.startsWith("res/") }
    }.getOrNull()

    /** Resource ids referenced by attributes of an XML drawable (adaptive-icon, layer-list, inset…). */
    private fun references(res: Resources, xmlId: Int): List<Int> = runCatching {
        val ids = mutableListOf<Int>()
        res.getXml(xmlId).use { p ->
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                for (i in 0 until p.attributeCount) {
                    val rid = p.getAttributeResourceValue(i, 0)
                    if (rid != 0) ids += rid
                }
            }
        }
        ids
    }.getOrDefault(emptyList())

    private fun render(d: Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 144, 144)
        d.draw(Canvas(bmp))
        return bmp
    }
}
