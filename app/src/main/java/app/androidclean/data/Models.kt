package app.androidclean.data

import kotlinx.serialization.Serializable

/** One entry of the Universal Android Debloater (UAD-ng) list. */
@Serializable
data class UadEntry(
    val list: String = "",
    val description: String = "",
    val dependencies: List<String> = emptyList(),
    val neededBy: List<String> = emptyList(),
    val labels: List<String> = emptyList(),
    val removal: String = "",
)

enum class DeviceKind(val title: String) {
    PHONE("Phone or tablet"), TV("Android TV"), CAR("Car head unit")
}

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val kind: DeviceKind,
    val fingerprint: String,
    val isThisPhone: Boolean,
) {
    val displayName: String
        get() = if (model.startsWith(manufacturer, ignoreCase = true)) model
        else "${manufacturer.replaceFirstChar { it.uppercase() }} $model"

    /** Stable key for the restore log. */
    val key: String get() = (manufacturer + "|" + model + "|" + fingerprint).hashCode().toString(16)
}

/** Something we noticed about an app, with a weight used for scoring. */
data class Signal(val text: String, val weight: Int)

enum class Verdict(val title: String, val help: String) {
    SAFE("Safe to remove", "Bloatware. Removing it won't break anything important."),
    OPTIONAL("Removable", "Safe if you don't use this feature. Some related features may stop."),
    EXPERT("Expert only", "Can break features you rely on. Remove only if you know what it does."),
    KEEP("Keep", "Core part of the system. Removing it can cause boot loops or crashes."),
    UNKNOWN("Unknown system app", "Not in the debloat database. Leave it unless you know what it is."),
    USER_APP("Installed by you", "A regular app. You can uninstall it any time."),
}

enum class AdLevel { NONE, TRACKING, ADS }

data class AppInfo(
    val packageName: String,
    val label: String?,
    val versionName: String?,
    val isSystem: Boolean,
    val isUpdatedSystem: Boolean,
    val codePath: String?,
    val installer: String?,
    val installed: Boolean,
    /** 0 default, 1 enabled, 2 disabled, 3 disabled by user, 4 disabled until used */
    val enabledState: Int,
    val requestedPermissions: Set<String>,
    val grantedPermissions: Set<String>,
    val uad: UadEntry?,
    val vendor: String?,
    val purpose: String,
    val adSignals: List<Signal>,
    val adSdks: List<String>,
    val adLevel: AdLevel,
    val riskSignals: List<Signal>,
    val riskScore: Int,
    val verdict: Verdict,
    val isProtected: Boolean,
    /** Path of the base APK on the device, from `pm list packages -f`. */
    val apkPath: String? = null,
    /** Bumped when a fresh icon is saved, so the UI reloads it. */
    val iconStamp: Long = 0,
) {
    val isDisabled: Boolean get() = enabledState in 2..4
    val isUser: Boolean get() = !isSystem
    val isAdBased: Boolean get() = adLevel == AdLevel.ADS
    val isDangerous: Boolean
        get() = installed && if (isSystem) riskScore >= 7 && verdict == Verdict.SAFE else riskScore >= 5
    val canRemove: Boolean
        get() = installed && !isProtected && verdict != Verdict.KEEP
    val displayName: String get() = label ?: KnownNames.prettify(packageName)
}

@Serializable
data class LogEntry(
    val packageName: String,
    val name: String,
    val action: String, // "uninstall" | "disable"
    val time: Long,
)

enum class AppFilter(val title: String) {
    ALL("All"), USER("Installed"), SYSTEM("System"), ADS("Ad-based"),
    RISKY("Dangerous"), REMOVABLE("Can remove"), BLOAT("Safe to remove"),
    DISABLED("Disabled"), REMOVED("Removed"),
}

fun AppInfo.matches(f: AppFilter): Boolean = when (f) {
    AppFilter.ALL -> installed
    AppFilter.USER -> installed && isUser
    AppFilter.SYSTEM -> installed && isSystem
    AppFilter.ADS -> installed && isAdBased
    AppFilter.RISKY -> isDangerous
    AppFilter.REMOVABLE -> canRemove
    AppFilter.BLOAT -> canRemove && verdict == Verdict.SAFE
    AppFilter.DISABLED -> installed && isDisabled
    AppFilter.REMOVED -> !installed
}
