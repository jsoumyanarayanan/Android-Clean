package app.androidclean.data

/** What `dumpsys package packages` tells us about one package (user 0). */
data class RawPackage(
    val name: String,
    var codePath: String? = null,
    var versionName: String? = null,
    var flags: Set<String> = emptySet(),
    var installer: String? = null,
    var installed: Boolean = true,
    var enabled: Int = 0,
    val requested: MutableSet<String> = mutableSetOf(),
    val granted: MutableSet<String> = mutableSetOf(),
)

object DumpsysParser {

    private val pkgHeader = Regex("""^\s{2}Package \[([^\]]+)]""")
    private val userLine = Regex("""^\s+User (\d+):(.*)""")
    private val permLine = Regex("""^([A-Za-z0-9_.]+)(?::\s*(.*))?$""")
    private val installedRe = Regex("""installed=(\w+)""")
    private val enabledRe = Regex("""\benabled=(\d+)""")
    private val installerRe = Regex("""installerPackageName=([^\s,}]+)""")
    private val component = Regex("""([A-Za-z0-9_.]+)/([A-Za-z0-9_.$]+)""")

    fun indentOf(line: String): Int = line.indexOfFirst { it != ' ' }.let { if (it < 0) line.length else it }

    /** Parses the "Packages:" section of `dumpsys package packages`. */
    fun parsePackages(text: String, userId: Int = 0): Map<String, RawPackage> =
        parsePackages(text.lineSequence(), userId)

    /** Streaming variant: lines are consumed one at a time, so huge dumps never sit in memory. */
    fun parsePackages(lines: Sequence<String>, userId: Int = 0): Map<String, RawPackage> {
        val out = LinkedHashMap<String, RawPackage>()
        var cur: RawPackage? = null
        var started = false
        var section: String? = null
        var sectionIndent = 0
        var currentUser = -1

        for (raw in lines) {
            val line = raw.trimEnd()
            if (line.isEmpty()) continue
            val indent = indentOf(line)
            val t = line.trim()

            if (indent == 0) {
                if (t.startsWith("Packages:")) { started = true; continue }
                if (started) break // e.g. "Hidden system packages:" – stop here
                continue
            }
            if (!started) continue

            val header = pkgHeader.find(line)
            if (header != null) {
                val np = RawPackage(header.groupValues[1])
                out[np.name] = np
                cur = np
                section = null; currentUser = -1
                continue
            }
            val p = cur ?: continue

            // Leaving a permission section?
            if (section != null && indent <= sectionIndent) section = null

            if (section != null) {
                val m = permLine.find(t) ?: continue
                val perm = m.groupValues[1]
                val rest = m.groupValues[2]
                when (section) {
                    "requested" -> p.requested += perm
                    "install" -> if (rest.contains("granted=true")) p.granted += perm
                    "runtime" -> if (currentUser == userId && rest.contains("granted=true")) p.granted += perm
                }
                continue
            }

            val um = userLine.find(line)
            if (um != null) {
                currentUser = um.groupValues[1].toIntOrNull() ?: -1
                if (currentUser == userId) {
                    val attrs = um.groupValues[2]
                    installedRe.find(attrs)?.let { p.installed = it.groupValues[1] == "true" }
                    enabledRe.find(attrs)?.let { p.enabled = it.groupValues[1].toInt() }
                }
                continue
            }

            when {
                t.endsWith("permissions:") -> {
                    section = when {
                        t.startsWith("requested") -> "requested"
                        t.startsWith("install") -> "install"
                        t.startsWith("runtime") -> "runtime"
                        else -> "other"
                    }
                    sectionIndent = indent
                }
                t.startsWith("codePath=") -> p.codePath = t.substringAfter("=")
                t.startsWith("versionName=") -> p.versionName = t.substringAfter("=")
                t.startsWith("flags=[") -> p.flags = t.substringAfter("[").substringBefore("]")
                    .split(' ').filter { it.isNotBlank() }.toSet()
                t.contains("installerPackageName=") && p.installer == null ->
                    p.installer = installerRe.find(t)?.groupValues?.get(1)
                        ?.takeUnless { it == "null" }
            }
        }
        return out
    }

    /**
     * Collects component class names per package from any dumpsys output that prints
     * "pkg/class" pairs (resolver tables, provider list). Relative names (".Foo") are expanded.
     */
    fun parseComponents(text: String, into: MutableMap<String, MutableSet<String>> = mutableMapOf()): MutableMap<String, MutableSet<String>> =
        parseComponents(text.lineSequence(), into)

    fun parseComponents(lines: Sequence<String>, into: MutableMap<String, MutableSet<String>> = mutableMapOf()): MutableMap<String, MutableSet<String>> {
        for (line in lines) for (m in component.findAll(line)) {
            val pkg = m.groupValues[1]
            if (!pkg.contains('.')) continue
            var cls = m.groupValues[2]
            if (cls.startsWith(".")) cls = pkg + cls
            into.getOrPut(pkg) { mutableSetOf() } += cls
        }
        return into
    }

    /** "pkg/cls:pkg2/cls2" (settings secure lists) -> set of packages. */
    fun packagesFromComponentList(text: String): Set<String> =
        text.split(':', '\n').mapNotNull { it.trim().substringBefore('/').takeIf { s -> s.contains('.') && !s.contains(' ') } }.toSet()

    fun packageList(text: String): Set<String> =
        text.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }.filter { it.isNotEmpty() }.toSet()
}
