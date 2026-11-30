package app.androidclean

import android.app.Application
import app.androidclean.adb.AdbClient
import app.androidclean.adb.AdbService
import app.androidclean.adb.MdnsScanner
import app.androidclean.data.DeviceRepository
import app.androidclean.data.UadRepository
import app.androidclean.data.WallpaperRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

class AndroidCleanApp : Application() {
    lateinit var session: Session
        private set

    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        session = Session(this)
    }

    /** Saves the stack trace of any crash so the next launch can show it. */
    private fun installCrashLog() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile(this).writeText(
                    "Android Clean ${BuildConfigInfo.version(this)} on ${android.os.Build.MODEL} " +
                        "(Android ${android.os.Build.VERSION.RELEASE})\nThread: ${thread.name}\n\n" +
                        error.stackTraceToString().take(12_000)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        fun crashFile(app: Application) = java.io.File(app.filesDir, "last_crash.txt")
    }
}

private object BuildConfigInfo {
    fun version(app: Application): String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull() ?: "?"
}

/** App-wide singletons. Lives as long as the process. */
class Session(app: Application) {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    val adb = AdbClient(app)
    val mdns = MdnsScanner(app)
    val uad = UadRepository(app, http)
    val device = DeviceRepository(app, adb, uad)
    val wallpapers = WallpaperRepository(app, http)

    /** Set when pairing from the notification succeeds, so the UI can continue. */
    val selfPaired = MutableStateFlow(0L)

    fun ownAddresses(): Set<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .mapNotNull { it.hostAddress }
            .toSet()
    }.getOrDefault(emptySet())

    /** The pairing service this phone itself is advertising, if any. */
    fun selfPairingService(): AdbService? {
        val mine = ownAddresses()
        val pairing = mdns.services.value.filter { it.kind == AdbService.Kind.PAIRING }
        return pairing.firstOrNull { it.host in mine } ?: pairing.singleOrNull()
    }

    fun selfConnectService(): AdbService? {
        val mine = ownAddresses()
        return mdns.services.value.firstOrNull { it.kind == AdbService.Kind.CONNECT && it.host in mine }
    }

    /** Called from the notification reply. */
    suspend fun pairSelf(code: String): Boolean {
        var svc = selfPairingService()
        if (svc == null) {
            withContext(Dispatchers.Main) { mdns.start() }
            repeat(10) { if (svc == null) { delay(500); svc = selfPairingService() } }
        }
        val target = svc ?: return false
        val ok = runCatching { adb.pair(target.host, target.port, code) }.getOrDefault(false)
        if (ok) selfPaired.value = System.currentTimeMillis()
        return ok
    }
}
