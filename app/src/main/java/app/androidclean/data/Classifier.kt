package app.androidclean.data

/** Turns raw device facts into the answers the user cares about. */
object Classifier {

    class SpecialAccess(
        val accessibility: Set<String> = emptySet(),
        val notificationListeners: Set<String> = emptySet(),
        val deviceAdmins: Set<String> = emptySet(),
        val overlays: Set<String> = emptySet(),
    )

    private fun granted(p: RawPackage, vararg perms: String) =
        perms.any { "android.permission.$it" in p.granted }

    fun classify(
        p: RawPackage,
        uad: UadEntry?,
        components: Set<String>,
        access: SpecialAccess,
        label: String?,
    ): AppInfo {
        val isSystem = "SYSTEM" in p.flags || (p.codePath?.let { cp ->
            listOf("/system/", "/product/", "/vendor/", "/system_ext/", "/apex/", "/odm/").any { cp.startsWith(it) }
        } ?: false)
        val updatedSystem = "UPDATED_SYSTEM_APP" in p.flags

        // ---- Ads ----
        val adSignals = mutableListOf<Signal>()
        val sdks = linkedSetOf<String>()
        for ((prefix, name) in KnownNames.adSdks) {
            if (components.any { it.startsWith(prefix) }) sdks += name
        }
        if (sdks.isNotEmpty()) adSignals += Signal("Contains ad SDK: ${sdks.joinToString()}", 3)
        val trackers = KnownNames.trackers.filter { (prefix, _) -> components.any { it.startsWith(prefix) } }
            .map { it.second }.distinct()
        if (trackers.isNotEmpty()) adSignals += Signal("Analytics / attribution: ${trackers.joinToString()}", 1)
        KnownNames.adPackages.firstOrNull { p.name.startsWith(it.first) }?.let {
            adSignals += Signal("Known ad/promo package: ${it.second}", 3)
        }
        val req = p.requested
        if ("android.permission.ACCESS_ADSERVICES_TOPICS" in req || "android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE" in req)
            adSignals += Signal("Uses Android ad targeting APIs (Topics / Protected Audience)", 2)
        if ("android.permission.ACCESS_ADSERVICES_ATTRIBUTION" in req)
            adSignals += Signal("Uses ad attribution API", 1)
        if ("com.google.android.gms.permission.AD_ID" in req || "android.permission.ACCESS_ADSERVICES_AD_ID" in req)
            adSignals += Signal("Can read your advertising ID", 1)
        val adScore = adSignals.sumOf { it.weight }
        val adLevel = when {
            sdks.isNotEmpty() || adScore >= 3 -> AdLevel.ADS
            adScore > 0 -> AdLevel.TRACKING
            else -> AdLevel.NONE
        }

        // ---- Risk ----
        val risk = mutableListOf<Signal>()
        if (p.name in access.accessibility) risk += Signal("Accessibility service ON: can read the screen and tap for you", 4)
        if (p.name in access.deviceAdmins) risk += Signal("Device admin: can lock or wipe the device and resist uninstall", 3)
        if (p.name in access.notificationListeners) risk += Signal("Reads all your notifications", 2)
        if (granted(p, "READ_SMS", "RECEIVE_SMS", "SEND_SMS")) risk += Signal("Can read or send SMS (OTPs)", 3)
        if (granted(p, "READ_CALL_LOG", "WRITE_CALL_LOG", "PROCESS_OUTGOING_CALLS")) risk += Signal("Can read call history", 2)
        if (granted(p, "ACCESS_BACKGROUND_LOCATION")) risk += Signal("Location even in background", 2)
        else if (granted(p, "ACCESS_FINE_LOCATION")) risk += Signal("Precise location", 1)
        if (granted(p, "RECORD_AUDIO")) risk += Signal("Microphone", 1)
        if (granted(p, "CAMERA")) risk += Signal("Camera", 1)
        if (granted(p, "READ_CONTACTS")) risk += Signal("Contacts", 1)
        if (granted(p, "BODY_SENSORS")) risk += Signal("Body sensors", 1)
        if (p.name in access.overlays || (!isSystem && "android.permission.SYSTEM_ALERT_WINDOW" in req))
            risk += Signal("Can draw over other apps", 1)
        if ("android.permission.REQUEST_INSTALL_PACKAGES" in req && !isSystem) risk += Signal("Can install other apps", 2)
        if ("android.permission.MANAGE_EXTERNAL_STORAGE" in req && !isSystem) risk += Signal("Asks for all-files access", 1)
        if ("android.permission.PACKAGE_USAGE_STATS" in req && !isSystem) risk += Signal("Can see which apps you use", 1)
        val inst = p.installer
        val sideloaded = !isSystem && (inst == null || inst !in KnownNames.trustedInstallers)
        if (sideloaded) risk += Signal(
            if (inst == null) "Sideloaded: not installed from an app store"
            else "Installed by $inst, not a known app store", 2,
        )
        if (adLevel == AdLevel.ADS && !isSystem) risk += Signal("Shows ads", 1)
        val riskScore = risk.sumOf { it.weight }

        // ---- Removal verdict ----
        val protectedPkg = p.name in KnownNames.hardProtected
        val verdict = when {
            protectedPkg -> Verdict.KEEP
            !isSystem -> Verdict.USER_APP
            uad == null -> Verdict.UNKNOWN
            else -> when (uad.removal) {
                "Recommended" -> Verdict.SAFE
                "Advanced" -> Verdict.OPTIONAL
                "Expert" -> Verdict.EXPERT
                "Unsafe" -> Verdict.KEEP
                else -> Verdict.UNKNOWN
            }
        }

        val purpose = uad?.description?.takeIf { it.isNotBlank() }?.trim()
            ?: buildString {
                val guess = KnownNames.guessPurpose(p.name)
                val vendor = KnownNames.vendorOf(p.name)
                append(guess ?: if (isSystem) "System component" else "App")
                if (vendor != null) append(" by $vendor")
                append('.')
            }

        return AppInfo(
            packageName = p.name,
            label = label ?: KnownNames.nameFor(p.name),
            versionName = p.versionName,
            isSystem = isSystem,
            isUpdatedSystem = updatedSystem,
            codePath = p.codePath,
            installer = p.installer,
            installed = p.installed,
            enabledState = p.enabled,
            requestedPermissions = p.requested.toSet(),
            grantedPermissions = p.granted.toSet(),
            uad = uad,
            vendor = KnownNames.vendorOf(p.name),
            purpose = purpose,
            adSignals = adSignals,
            adSdks = sdks.toList(),
            adLevel = adLevel,
            riskSignals = risk,
            riskScore = riskScore,
            verdict = verdict,
            isProtected = protectedPkg,
        )
    }
}
