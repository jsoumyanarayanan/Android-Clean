package app.androidclean.adb

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Thin, coroutine-friendly wrapper around libadb-android. */
class AdbClient(context: Context) {

    private val appContext = context.applicationContext
    private val mgr get() = AdbManager.get(appContext)
    private val lock = Mutex()

    var host: String? = null
        private set
    var port: Int = -1
        private set

    val isConnected: Boolean get() = runCatching { mgr.isConnected }.getOrDefault(false)

    /** Wireless debugging "Pair device with pairing code" (Android 11+). */
    suspend fun pair(host: String, port: Int, code: String): Boolean = withContext(Dispatchers.IO) {
        mgr.pair(host.trim(), port, code.trim())
    }

    /** Connect to a TLS (Android 11+) or legacy TCP (port 5555) adbd. */
    suspend fun connect(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (mgr.isConnected) runCatching { mgr.disconnect() }
            val ok = mgr.connect(host.trim(), port)
            if (ok) {
                this@AdbClient.host = host.trim()
                this@AdbClient.port = port
            }
            ok
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { mgr.disconnect() }
            host = null
            port = -1
        }
    }

    /** Runs a shell command and returns stdout+stderr as text. */
    suspend fun shell(command: String): String = withContext(Dispatchers.IO) {
        val stream = mgr.openStream("shell:$command")
        try {
            stream.openInputStream().readAllSafely().toString(Charsets.UTF_8)
        } finally {
            runCatching { stream.close() }
        }
    }

    /**
     * Runs a shell command and hands its output to [block] line by line.
     * Use this for big dumps: nothing is buffered beyond the current line.
     */
    suspend fun <R> shellLines(command: String, block: (Sequence<String>) -> R): R = withContext(Dispatchers.IO) {
        val stream = mgr.openStream("shell:$command")
        try {
            val reader = stream.openInputStream().bufferedReader(Charsets.UTF_8)
            val lines = generateSequence { try { reader.readLine() } catch (e: IOException) { null } }
            block(lines)
        } finally {
            runCatching { stream.close() }
        }
    }

    /** Runs a command and returns (output, exitCode). */
    suspend fun shellWithCode(command: String): Pair<String, Int> {
        val marker = "__AC_RC__"
        val out = shell("$command 2>&1; echo $marker\$?")
        val idx = out.lastIndexOf(marker)
        if (idx < 0) return out to -1
        val code = out.substring(idx + marker.length).trim().toIntOrNull() ?: -1
        return out.substring(0, idx).trimEnd() to code
    }

    /** Streams a remote command's raw stdout (binary-safe) into [sink]. */
    suspend fun execToStream(command: String, sink: OutputStream) = withContext(Dispatchers.IO) {
        val stream = mgr.openStream("exec:$command")
        try {
            val input = stream.openInputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = try { input.read(buf) } catch (e: IOException) { -1 }
                if (n < 0) break
                sink.write(buf, 0, n)
            }
        } finally {
            runCatching { stream.close() }
        }
    }

    /** `adb push` using the sync: protocol. */
    suspend fun push(source: InputStream, remotePath: String, mode: Int = 0x81A4 /* 0100644 */) =
        withContext(Dispatchers.IO) {
            val stream = mgr.openStream("sync:")
            try {
                val out = stream.openOutputStream()
                val input = stream.openInputStream()
                val spec = "$remotePath,$mode".toByteArray()
                out.write(syncHeader("SEND", spec.size)); out.write(spec)
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = source.read(buf)
                    if (n <= 0) break
                    out.write(syncHeader("DATA", n)); out.write(buf, 0, n)
                }
                out.write(syncHeader("DONE", (System.currentTimeMillis() / 1000).toInt()))
                out.flush()
                val resp = input.readExactly(8)
                val id = String(resp, 0, 4)
                val len = ByteBuffer.wrap(resp, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (id != "OKAY") {
                    val msg = if (len > 0) String(input.readExactly(len)) else id
                    throw IOException("Push failed: $msg")
                }
                runCatching { out.write(syncHeader("QUIT", 0)); out.flush() }
            } finally {
                runCatching { stream.close() }
            }
        }

    private fun syncHeader(id: String, value: Int): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(id.toByteArray(Charsets.US_ASCII)); putInt(value)
        }.array()

    private fun InputStream.readAllSafely(): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        while (true) {
            // libadb throws "Stream closed" once the peer closes; treat it as EOF.
            val n = try { read(buf) } catch (e: IOException) { -1 }
            if (n < 0) break
            bos.write(buf, 0, n)
        }
        return bos.toByteArray()
    }

    private fun InputStream.readExactly(n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = read(out, off, n - off)
            if (r < 0) throw EOFException()
            off += r
        }
        return out
    }
}
