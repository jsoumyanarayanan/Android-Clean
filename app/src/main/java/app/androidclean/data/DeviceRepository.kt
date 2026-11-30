package app.androidclean.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import app.androidclean.adb.AdbClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.NetworkInterface

/** Everything we do to the connected device goes through here. */
class DeviceRepository(
    private val context: Context,
    private val adb: AdbClient,
    private val uad: UadRepository,
) {
    private val labelPrefs = context.getSharedPreferences("labels", Context.MODE_PRIVATE)
    private val logPrefs = context.getSharedPreferences("restore_log", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val iconDir = File(context.filesDir, "icons").apply { mkdirs() }
    private val safePkg = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*$")

    // ------------------------------------------------------------------ device

    suspend fun readDevice(preferred: DeviceKind?): DeviceInfo {
        val out = adb.shell(
            "echo M=\$(getprop ro.product.manufacturer); echo D=\$(getprop ro.product.model); " +
                "echo R=\$(getprop ro.build.version.release); echo S=\$(getprop ro.build.version.sdk); " +
                "echo F=\$(getprop ro.build.fingerprint); echo C=\$(getprop ro.build.characteristics); " +
                "pm list features 2>/dev/null"
        )
        fun v(k: String) = out.lineSequence().firstOrNull { it.startsWith("$k=") }?.substringAfter('=')?.trim().orEmpty()
        val features = out.lines().filter { it.startsWith("feature:") }.map { it.removePrefix("feature:").trim() }.toSet()
        val chars = v("C")
        val detected = when {
            "android.software.leanback" in features || "android.software.leanback_only" in features || chars.contains("tv") -> DeviceKind.TV
            "android.hardware.type.automotive" in features || chars.contains("automotive") || chars.contains("car") -> DeviceKind.CAR
            else -> DeviceKind.PHONE
        }
        val kind = if (detected == DeviceKind.PHONE && preferred != null) preferred else detected
        val fp = v("F")
        val host = adb.host.orEmpty()
        val local = host == "127.0.0.1" || host == "localhost" || host in ownAddresses() ||
            (fp == Build.FINGERPRINT && v("D") == Build.MODEL)
        return DeviceInfo(
            manufacturer = v("M").ifBlank { "Android" },
            model = v("D").ifBlank { "device" },
            androidVersion = v("R"),
            sdk = v("S").toIntOrNull() ?: 0,
            kind = kind,
            fingerprint = fp,
            isThisPhone = local,
        )
    }

    private fun ownAddresses(): Set<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .mapNotNull { it.hostAddress }
            .toSet()
    }.getOrDefault(emptySet())

    // ------------------------------------------------------------------ scan

    suspend fun scan(device: DeviceInfo, progress: (String, Float) -> Unit): List<AppInfo> {
        progress("Loading debloat database", 0.05f)
        val db = uad.get()

        progress("Reading every installed package", 0.15f)
        val raw = adb.shellLines("dumpsys package packages") { DumpsysParser.parsePackages(it) }
        // Fallback for devices where the dump is empty or restricted.
        val all = if (raw.isNotEmpty()) raw.toMutableMap() else mutableMapOf<String, RawPackage>().apply {
            val sys = DumpsysParser.packageList(adb.shell("pm list packages -s"))
            DumpsysParser.packageList(adb.shell("pm list packages -u")).forEach { n ->
                put(n, RawPackage(n, flags = if (n in sys) setOf("SYSTEM") else emptySet()))
            }
        }
        // Make sure "installed for this user" is right even if the dump format differs.
        val current = DumpsysParser.packageList(adb.shell("pm list packages"))
        val disabled = DumpsysParser.packageList(adb.shell("pm list packages -d"))
        if (current.isNotEmpty()) all.values.forEach { p ->
            p.installed = p.name in current
            if (p.name in disabled && p.enabled < 2) p.enabled = 3
        }

        progress("Looking for ad SDKs and trackers", 0.45f)
        val components = mutableMapOf<String, MutableSet<String>>()
        // These dumps can be tens of MB on Android 14/15. Let the device cut them down to
        // unique "pkg/class" names first, then stream what's left.
        val pick = " 2>/dev/null | grep -oE '[A-Za-z0-9_.]+/[A-Za-z0-9_.\$]+' | sort -u"
        for (cmd in listOf("dumpsys package providers", "dumpsys package r")) {
            runCatching { adb.shellLines(cmd + pick) { DumpsysParser.parseComponents(it, components) } }
        }

        progress("Checking special access (accessibility, admin, notifications)", 0.7f)
        val access = Classifier.SpecialAccess(
            accessibility = DumpsysParser.packagesFromComponentList(adb.shell("settings get secure enabled_accessibility_services")),
            notificationListeners = DumpsysParser.packagesFromComponentList(adb.shell("settings get secure enabled_notification_listeners")),
            deviceAdmins = DumpsysParser.parseComponents(adb.shell("dumpsys device_policy | grep -i component")).keys,
            overlays = adb.shell("appops query-op SYSTEM_ALERT_WINDOW allow 2>/dev/null").lines()
                .map { it.trim() }.filter { safePkg.matches(it) && it.contains('.') }.toSet(),
        )

        // "package:/data/app/~~x==/com.foo-y==/base.apk=com.foo" -> APK path per package
        val apkPaths = HashMap<String, String>()
        runCatching {
            adb.shellLines("pm list packages -f -u") { lines ->
                lines.forEach { l ->
                    val t = l.trim().removePrefix("package:")
                    val i = t.lastIndexOf('=')
                    if (i > 0) apkPaths[t.substring(i + 1)] = t.substring(0, i)
                }
            }
        }

        progress("Classifying ${all.size} apps", 0.85f)
        val pm = context.packageManager
        val apps = withContext(Dispatchers.Default) {
            all.values.map { p ->
                // Same app installed on this phone? Then its name is right here.
                val label = labelPrefs.getString(p.name, null) ?: localLabel(pm, p.name)
                Classifier.classify(p, db[p.name], components[p.name].orEmpty(), access, label)
                    .copy(apkPath = apkPaths[p.name])
            }.sortedWith(compareBy({ !it.installed }, { it.isSystem }, { it.displayName.lowercase() }))
        }
        progress("Done", 1f)
        return apps
    }

    private fun localLabel(pm: PackageManager, pkg: String): String? = runCatching {
        @Suppress("DEPRECATION")
        val ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        pm.getApplicationLabel(ai).toString().takeIf { it.isNotBlank() && it != pkg }
    }.getOrNull()

    fun iconFile(pkg: String): File = File(iconDir, "$pkg.png")

    /** Icon for this phone's own apps, read directly from the package manager. */
    fun localIcon(pkg: String): android.graphics.drawable.Drawable? =
        runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()

    private val identity = AppIdentity(context, adb)

    fun onNewConnection() = identity.reset()

    fun isLocal(pkg: String): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES); true
    }.getOrDefault(false)

    /** Apps whose name or icon we still have to read from the device. */
    fun needsIdentity(a: AppInfo): Boolean =
        !isLocal(a.packageName) && (labelPrefs.getString(a.packageName, null) == null || !iconFile(a.packageName).exists())

    /**
     * Reads real names and icons for every app that isn't also on this phone.
     * Runs a few at a time; each result is cached and reported through [onResult].
     */
    suspend fun resolveIdentities(
        apps: List<AppInfo>,
        onProgress: (done: Int, total: Int) -> Unit,
        onResult: (pkg: String, label: String?, iconSaved: Boolean) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val todo = apps.filter { it.apkPath != null && needsIdentity(it) }
            .sortedWith(compareBy({ !it.installed }, { it.isSystem }))
        if (todo.isEmpty()) return@withContext
        val gate = kotlinx.coroutines.sync.Semaphore(3)
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        onProgress(0, todo.size)
        kotlinx.coroutines.coroutineScope {
            todo.forEach { a ->
                launch {
                    gate.acquire()
                    try {
                        val id = runCatching { identity.read(a.packageName, a.apkPath!!) }.getOrNull()
                        var saved = false
                        id?.icon?.let { bmp ->
                            runCatching {
                                iconFile(a.packageName).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                saved = true
                            }
                        }
                        id?.label?.let { labelPrefs.edit().putString(a.packageName, it).apply() }
                        if (id != null) onResult(a.packageName, id.label, saved)
                    } finally {
                        gate.release()
                        onProgress(done.incrementAndGet(), todo.size)
                    }
                }
            }
        }
    }

    /**
     * Single-app version: tries the lightweight read first, then falls back to
     * copying the whole APK (devices without `unzip`).
     */
    suspend fun fetchLabelAndIcon(app: AppInfo): String? = withContext(Dispatchers.IO) {
        app.apkPath?.let { path ->
            val id = runCatching { identity.read(app.packageName, path) }.getOrNull()
            if (id != null && (id.label != null || id.icon != null)) {
                id.icon?.let { bmp -> iconFile(app.packageName).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                id.label?.let { labelPrefs.edit().putString(app.packageName, it).apply() }
                return@withContext id.label ?: app.label
            }
        }
        val cp = app.codePath ?: return@withContext null
        require(!cp.contains('\'')) { "Unexpected path" }
        val apk = if (cp.endsWith(".apk")) cp
        else adb.shell("ls -1 '$cp'/*.apk 2>/dev/null | head -n 1").trim()
        if (apk.isBlank() || apk.contains('\'')) return@withContext null
        val size = adb.shell("stat -c %s '$apk'").trim().toLongOrNull() ?: 0L
        if (size > 250L * 1024 * 1024) throw IllegalStateException("APK is ${size / 1048576} MB, too big to inspect")
        val tmp = File(context.cacheDir, "inspect.apk")
        try {
            tmp.outputStream().use { adb.execToStream("cat '$apk'", it) }
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(tmp.path, 0) ?: return@withContext null
            val ai = info.applicationInfo ?: return@withContext null
            ai.sourceDir = tmp.path
            ai.publicSourceDir = tmp.path
            val label = ai.loadLabel(pm).toString().takeIf { it.isNotBlank() }
            runCatching {
                val d = ai.loadIcon(pm)
                val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                d.setBounds(0, 0, 144, 144); d.draw(c)
                iconFile(app.packageName).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            if (label != null) labelPrefs.edit().putString(app.packageName, label).apply()
            label
        } finally {
            tmp.delete()
        }
    }

    // ------------------------------------------------------------------ actions

    data class Result(val ok: Boolean, val message: String)

    private suspend fun exec(pkg: String, cmd: String, okWhen: (String) -> Boolean): Result {
        require(safePkg.matches(pkg)) { "Invalid package name" }
        val (out, code) = adb.shellWithCode(cmd)
        val ok = okWhen(out) || (code == 0 && !out.contains("Failure") && !out.contains("Exception"))
        return Result(ok, out.lines().lastOrNull { it.isNotBlank() }?.trim() ?: if (ok) "Done" else "Failed")
    }

    /** Removes the app for user 0 only. The APK stays on the device, so it can be restored. */
    suspend fun uninstall(app: AppInfo, device: DeviceInfo): Result {
        check(!app.isProtected) { "This app is protected" }
        val r = exec(app.packageName, "pm uninstall -k --user 0 ${app.packageName}") { it.contains("Success") }
        if (r.ok) addLog(device, LogEntry(app.packageName, app.displayName, "uninstall", System.currentTimeMillis()))
        return r
    }

    suspend fun disable(app: AppInfo, device: DeviceInfo): Result {
        check(!app.isProtected) { "This app is protected" }
        val r = exec(app.packageName, "pm disable-user --user 0 ${app.packageName}") { it.contains("disabled") }
        if (r.ok) addLog(device, LogEntry(app.packageName, app.displayName, "disable", System.currentTimeMillis()))
        return r
    }

    suspend fun enable(pkg: String, device: DeviceInfo): Result {
        val r = exec(pkg, "pm enable $pkg") { it.contains("enabled") }
        if (r.ok) removeLog(device, pkg)
        return r
    }

    suspend fun restore(pkg: String, device: DeviceInfo): Result {
        var r = exec(pkg, "cmd package install-existing --user 0 $pkg") { it.contains("installed for user") }
        if (!r.ok) r = exec(pkg, "pm install-existing $pkg") { it.contains("installed for user") }
        if (r.ok) removeLog(device, pkg)
        return r
    }

    /** Full uninstall for user apps. Frees space but can't be undone from here. */
    suspend fun uninstallCompletely(app: AppInfo): Result {
        check(!app.isSystem && !app.isProtected) { "Only for apps you installed" }
        return exec(app.packageName, "pm uninstall ${app.packageName}") { it.contains("Success") }
    }

    suspend fun forceStop(pkg: String): Result = exec(pkg, "am force-stop $pkg") { true }

    suspend fun clearData(pkg: String): Result = exec(pkg, "pm clear $pkg") { it.contains("Success") }

    // ------------------------------------------------------------------ tweaks

    suspend fun setAnimationScale(scale: Float): Result {
        val s = scale.toString()
        val (out, code) = adb.shellWithCode(
            "settings put global window_animation_scale $s; settings put global transition_animation_scale $s; " +
                "settings put global animator_duration_scale $s"
        )
        return Result(code == 0, out.ifBlank { "Animations set to ${s}x" })
    }

    suspend fun animationScale(): Float =
        adb.shell("settings get global animator_duration_scale").trim().toFloatOrNull() ?: 1f

    suspend fun trimCaches(): Result {
        val before = freeBytes()
        val (out, code) = adb.shellWithCode("pm trim-caches 999G")
        val after = freeBytes()
        val freed = if (before != null && after != null && after > before) after - before else null
        return Result(code == 0, freed?.let { "Freed ${it / 1048576} MB of cache" } ?: out.ifBlank { "Caches trimmed" })
    }

    private suspend fun freeBytes(): Long? =
        adb.shell("df -k /data 2>/dev/null | tail -n 1").trim().split(Regex("\\s+"))
            .getOrNull(3)?.toLongOrNull()?.times(1024)

    suspend fun killBackground(): Result {
        val (out, code) = adb.shellWithCode("am kill-all")
        return Result(code == 0, out.ifBlank { "Background apps stopped" })
    }

    // ------------------------------------------------------------------ restore log

    fun log(device: DeviceInfo): List<LogEntry> =
        logPrefs.getString(device.key, null)?.let {
            runCatching { json.decodeFromString<List<LogEntry>>(it) }.getOrNull()
        } ?: emptyList()

    private fun addLog(device: DeviceInfo, e: LogEntry) {
        val list = log(device).filterNot { it.packageName == e.packageName } + e
        logPrefs.edit().putString(device.key, json.encodeToString(list)).apply()
    }

    private fun removeLog(device: DeviceInfo, pkg: String) {
        val list = log(device).filterNot { it.packageName == pkg }
        logPrefs.edit().putString(device.key, json.encodeToString(list)).apply()
    }

    /** Exportable list of removed packages, so a clean can be repeated on another identical device. */
    fun exportLog(device: DeviceInfo): String = json.encodeToString(log(device))
}
