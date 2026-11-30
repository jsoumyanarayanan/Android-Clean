package app.androidclean.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.androidclean.AndroidCleanApp
import app.androidclean.adb.AdbService
import app.androidclean.data.AppInfo
import app.androidclean.data.DeviceInfo
import app.androidclean.data.DeviceKind
import app.androidclean.data.DeviceRepository
import app.androidclean.data.LogEntry
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which kind of guide the user picked on the welcome screen. */
enum class GuideKind { SELF, PHONE, TV, CAR }

sealed interface Conn {
    data object Idle : Conn
    data class Working(val message: String) : Conn
    /** Paired fine, but we still need the connect port. */
    data class Paired(val host: String) : Conn
    data class Connected(val device: DeviceInfo) : Conn
    data class Failed(val message: String) : Conn
}

data class ScanState(
    val running: Boolean = false,
    val step: String = "",
    val progress: Float = 0f,
    val error: String? = null,
    val done: Boolean = false,
)

data class CleanState(
    val running: Boolean = false,
    val total: Int = 0,
    val done: Int = 0,
    val current: String = "",
    val failed: List<String> = emptyList(),
    val finished: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val session = (app as AndroidCleanApp).session
    private val repo: DeviceRepository get() = session.device
    private val prefs = app.getSharedPreferences("conn", Context.MODE_PRIVATE)

    val services: StateFlow<List<AdbService>> = session.mdns.services

    private val _conn = MutableStateFlow<Conn>(Conn.Idle)
    val conn: StateFlow<Conn> = _conn.asStateFlow()

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _scan = MutableStateFlow(ScanState())
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _clean = MutableStateFlow(CleanState())
    val clean: StateFlow<CleanState> = _clean.asStateFlow()

    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    /** (done, total) while real names and icons are being read in the background. */
    private val _names = MutableStateFlow<Pair<Int, Int>?>(null)
    val names: StateFlow<Pair<Int, Int>?> = _names.asStateFlow()
    private var namesJob: Job? = null

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    var guide: GuideKind = GuideKind.PHONE
    private var scanJob: Job? = null

    val device: DeviceInfo? get() = (conn.value as? Conn.Connected)?.device

    val lastLegacyHost: String get() = prefs.getString("legacyHost", "") ?: ""

    init {
        // Pairing from the notification (this-phone mode) -> connect automatically.
        viewModelScope.launch {
            session.selfPaired.drop(1).collect { connectSelfAfterPairing() }
        }
    }

    private fun say(msg: String) { _messages.tryEmit(msg) }

    fun startDiscovery() = session.mdns.start()
    fun stopDiscovery() = session.mdns.stop()

    // ----------------------------------------------------------- connecting

    fun pairAndConnect(host: String, port: Int, code: String) {
        if (code.length != 6) { say("The pairing code has 6 digits"); return }
        viewModelScope.launch {
            _conn.value = Conn.Working("Pairing with $host…")
            val ok = runCatching { session.adb.pair(host, port, code) }
                .onFailure { _conn.value = Conn.Failed(friendly(it, pairing = true)) }
                .getOrNull() ?: return@launch
            if (!ok) { _conn.value = Conn.Failed("Pairing was refused. Check the code and try again."); return@launch }
            say("Paired!")
            val svc = services.value.firstOrNull { it.kind == AdbService.Kind.CONNECT && it.host == host }
            if (svc != null) connect(svc.host, svc.port) else _conn.value = Conn.Paired(host)
        }
    }

    fun connect(host: String, port: Int, legacy: Boolean = false) {
        viewModelScope.launch {
            _conn.value = Conn.Working(if (legacy) "Connecting… check the device screen and tap Allow" else "Connecting to $host:$port…")
            val ok = runCatching { session.adb.connect(host, port) }
                .onFailure { _conn.value = Conn.Failed(friendly(it, pairing = false)) }
                .getOrNull() ?: return@launch
            if (!ok) { _conn.value = Conn.Failed("Couldn't connect. Is wireless debugging still on?"); return@launch }
            if (legacy) prefs.edit().putString("legacyHost", host).apply()
            onConnected()
        }
    }

    /** Try devices we've paired with before (their connect service is visible). */
    fun connectService(svc: AdbService) = connect(svc.host, svc.port, svc.kind == AdbService.Kind.LEGACY)

    private suspend fun connectSelfAfterPairing() {
        _conn.value = Conn.Working("Paired. Looking for this phone's connect port…")
        repeat(16) {
            val svc = session.selfConnectService()
            if (svc != null) { connect(svc.host, svc.port); return }
            kotlinx.coroutines.delay(500)
        }
        _conn.value = Conn.Paired(session.ownAddresses().firstOrNull { it.count { c -> c == '.' } == 3 && !it.startsWith("127.") } ?: "127.0.0.1")
    }

    fun connectSelf() {
        val svc = session.selfConnectService()
        if (svc != null) connect(svc.host, svc.port) else say("Turn on Wireless debugging first")
    }

    private suspend fun onConnected() {
        val kindHint = when (guide) {
            GuideKind.TV -> DeviceKind.TV; GuideKind.CAR -> DeviceKind.CAR; else -> null
        }
        val info = runCatching { repo.readDevice(kindHint) }.getOrElse {
            _conn.value = Conn.Failed("Connected, but couldn't read the device: ${it.message}"); return
        }
        repo.onNewConnection()
        _conn.value = Conn.Connected(info)
        _log.value = repo.log(info)
        rescan()
    }

    fun disconnect() {
        scanJob?.cancel()
        namesJob?.cancel()
        viewModelScope.launch {
            session.adb.disconnect()
            _apps.value = emptyList()
            _scan.value = ScanState()
            _conn.value = Conn.Idle
        }
    }

    fun resetError() { if (conn.value is Conn.Failed) _conn.value = Conn.Idle }

    private fun friendly(t: Throwable, pairing: Boolean): String {
        val m = (t.message ?: t.javaClass.simpleName)
        return when {
            t is AdbPairingRequiredException -> "This device needs pairing first. Use \"Pair with code\"."
            m.contains("ECONNREFUSED", true) || m.contains("refused", true) ->
                if (pairing) "Connection refused. The pairing port changes every time you open the dialog. Re-check it."
                else "Connection refused. Wireless debugging may be off, or the port changed."
            m.contains("timed out", true) || m.contains("timeout", true) || m.contains("EHOSTUNREACH", true) ->
                "Can't reach the device. Are both on the same Wi-Fi? Guest networks often block this; a phone hotspot works."
            pairing -> "Pairing failed: $m. Make sure the code dialog is still open."
            else -> "Connection failed: $m"
        }
    }

    // ----------------------------------------------------------- scanning

    fun rescan() {
        val d = device ?: return
        scanJob?.cancel()
        namesJob?.cancel()
        scanJob = viewModelScope.launch {
            _scan.value = ScanState(running = true, step = "Starting")
            runCatching {
                repo.scan(d) { step, p -> _scan.update { it.copy(step = step, progress = p) } }
            }.onSuccess {
                _apps.value = it
                _scan.value = ScanState(done = true, progress = 1f, step = "${it.count { a -> a.installed }} apps found")
                loadNames(it)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                _scan.value = ScanState(error = it.message ?: "Scan failed")
            }
        }
    }

    private fun loadNames(list: List<AppInfo>) {
        namesJob?.cancel()
        namesJob = viewModelScope.launch {
            runCatching {
                repo.resolveIdentities(
                    list,
                    onProgress = { done, total -> _names.value = if (done >= total) null else done to total },
                    onResult = { pkg, label, iconSaved ->
                        patch(pkg) { a ->
                            a.copy(
                                label = label ?: a.label,
                                iconStamp = if (iconSaved) System.currentTimeMillis() else a.iconStamp,
                            )
                        }
                    },
                )
            }
            _names.value = null
        }
    }

    // ----------------------------------------------------------- app actions

    private fun patch(pkg: String, f: (AppInfo) -> AppInfo) {
        _apps.update { list -> list.map { if (it.packageName == pkg) f(it) else it } }
    }

    private fun act(pkg: String, block: suspend (DeviceInfo) -> DeviceRepository.Result, onOk: (AppInfo) -> AppInfo) {
        val d = device ?: return
        if (pkg in _busy.value) return
        viewModelScope.launch {
            _busy.update { it + pkg }
            runCatching { block(d) }
                .onSuccess { r ->
                    if (r.ok) patch(pkg, onOk)
                    say(if (r.ok) "Done: ${r.message}" else "Failed: ${r.message}")
                }
                .onFailure { say("Failed: ${it.message}") }
            _log.value = repo.log(d)
            _busy.update { it - pkg }
        }
    }

    fun uninstall(a: AppInfo) = act(a.packageName, { repo.uninstall(a, it) }) { it.copy(installed = false) }
    fun disable(a: AppInfo) = act(a.packageName, { repo.disable(a, it) }) { it.copy(enabledState = 3) }
    fun enable(pkg: String) = act(pkg, { repo.enable(pkg, it) }) { it.copy(enabledState = 1) }
    fun restore(pkg: String) = act(pkg, { repo.restore(pkg, it) }) { it.copy(installed = true) }
    fun uninstallCompletely(a: AppInfo) =
        act(a.packageName, { repo.uninstallCompletely(a) }) { it.copy(installed = false) }
    fun forceStop(pkg: String) = act(pkg, { repo.forceStop(pkg) }) { it }
    fun clearData(pkg: String) = act(pkg, { repo.clearData(pkg) }) { it }

    fun fetchLabel(a: AppInfo) {
        if (a.packageName in _busy.value) return
        viewModelScope.launch {
            _busy.update { it + a.packageName }
            runCatching { repo.fetchLabelAndIcon(a) }
                .onSuccess { label ->
                    patch(a.packageName) { it.copy(label = label ?: it.label, iconStamp = System.currentTimeMillis()) }
                    if (label == null) say("Couldn't read the app's name")
                }
                .onFailure { say(it.message ?: "Couldn't read the app") }
            _busy.update { it - a.packageName }
        }
    }

    // ----------------------------------------------------------- smart clean

    fun runClean(targets: List<AppInfo>, disableInstead: Boolean) {
        val d = device ?: return
        if (_clean.value.running || targets.isEmpty()) return
        viewModelScope.launch {
            _clean.value = CleanState(running = true, total = targets.size)
            val failed = mutableListOf<String>()
            targets.forEachIndexed { i, a ->
                _clean.update { it.copy(current = a.displayName, done = i) }
                val r = runCatching { if (disableInstead) repo.disable(a, d) else repo.uninstall(a, d) }
                    .getOrElse { DeviceRepository.Result(false, it.message ?: "error") }
                if (r.ok) patch(a.packageName) { if (disableInstead) it.copy(enabledState = 3) else it.copy(installed = false) }
                else failed += a.displayName
            }
            _log.value = repo.log(d)
            _clean.value = CleanState(total = targets.size, done = targets.size, failed = failed, finished = true)
        }
    }

    fun dismissClean() { _clean.value = CleanState() }

    fun restoreAll() {
        val d = device ?: return
        viewModelScope.launch {
            val entries = repo.log(d)
            var ok = 0
            entries.forEach { e ->
                val r = runCatching {
                    if (e.action == "disable") repo.enable(e.packageName, d) else repo.restore(e.packageName, d)
                }.getOrNull()
                if (r?.ok == true) {
                    ok++
                    patch(e.packageName) { it.copy(installed = true, enabledState = if (e.action == "disable") 1 else it.enabledState) }
                }
            }
            _log.value = repo.log(d)
            say("Restored $ok of ${entries.size}")
        }
    }

    // ----------------------------------------------------------- tweaks

    fun tweak(block: suspend DeviceRepository.() -> DeviceRepository.Result) {
        if (device == null) return
        viewModelScope.launch {
            runCatching { repo.block() }.onSuccess { say(it.message) }.onFailure { say("Failed: ${it.message}") }
        }
    }

    fun updateDatabase() {
        viewModelScope.launch {
            say("Downloading the latest debloat list…")
            runCatching { session.uad.update() }
                .onSuccess { say("Database updated: $it packages"); rescan() }
                .onFailure { say("Update failed: ${it.message}") }
        }
    }
}
