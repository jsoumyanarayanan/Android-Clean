package app.androidclean.data

/** Static knowledge used when the device itself can't tell us something. */
object KnownNames {

    /** Code prefixes of advertising SDKs (subset of Exodus Privacy's "Advertisement" trackers). */
    val adSdks: List<Pair<String, String>> = listOf(
        "com.google.android.gms.ads" to "Google AdMob",
        "com.google.ads" to "Google Ads",
        "com.facebook.ads" to "Meta Audience Network",
        "com.applovin" to "AppLovin",
        "com.unity3d.ads" to "Unity Ads",
        "com.unity3d.services" to "Unity Ads",
        "com.ironsource" to "ironSource",
        "com.vungle" to "Vungle / Liftoff",
        "com.chartboost" to "Chartboost",
        "com.inmobi" to "InMobi",
        "com.mbridge.msdk" to "Mintegral",
        "com.mintegral" to "Mintegral",
        "com.bytedance.sdk.openadsdk" to "Pangle (TikTok)",
        "com.startapp" to "Start.io",
        "com.adcolony" to "AdColony",
        "com.my.target" to "myTarget",
        "com.yandex.mobile.ads" to "Yandex Ads",
        "com.tapjoy" to "Tapjoy",
        "com.fyber" to "Fyber / DT Exchange",
        "com.inneractive" to "Fyber / DT Exchange",
        "com.smaato" to "Smaato",
        "com.amazon.device.ads" to "Amazon Ads",
        "com.huawei.hms.ads" to "Huawei Ads",
        "com.mopub" to "MoPub",
        "com.appodeal" to "Appodeal",
        "com.verizon.ads" to "Yahoo Ads",
        "com.yahoo.ads" to "Yahoo Ads",
        "io.presage" to "Ogury",
        "com.xiaomi.ad" to "Xiaomi Ads",
        "com.miui.zeus" to "Xiaomi Ads",
        "net.pubnative" to "Verve / PubNative",
        "com.adjoe" to "adjoe",
        "com.kidoz" to "Kidoz",
        "com.bigossp" to "Bigo Ads",
        "sg.bigo.ads" to "Bigo Ads",
    )

    /** Analytics/attribution SDKs: tracking, not necessarily ads. */
    val trackers: List<Pair<String, String>> = listOf(
        "com.appsflyer" to "AppsFlyer",
        "com.adjust.sdk" to "Adjust",
        "io.branch" to "Branch",
        "com.kochava" to "Kochava",
        "com.google.android.gms.measurement" to "Google Analytics for Firebase",
        "com.google.firebase.analytics" to "Google Analytics for Firebase",
        "com.flurry" to "Flurry",
        "com.clevertap" to "CleverTap",
        "com.moengage" to "MoEngage",
        "com.mixpanel" to "Mixpanel",
        "com.amplitude" to "Amplitude",
        "com.facebook.appevents" to "Facebook Analytics",
        "com.singular" to "Singular",
    )

    /** Preinstalled packages that exist to push ads, promos or silent app installs. */
    val adPackages: List<Pair<String, String>> = listOf(
        "com.miui.msa.global" to "Xiaomi system ads (MSA)",
        "com.miui.systemAdSolution" to "Xiaomi system ads",
        "com.digitalturbine" to "Digital Turbine app installer",
        "com.dti." to "Digital Turbine app installer",
        "com.aura.oobe" to "Aura setup-time app installer",
        "com.ironsource.appcloud" to "ironSource Aura app installer",
        "com.facebook.appmanager" to "Meta preinstalled app manager",
        "com.facebook.system" to "Meta preinstalled installer",
        "com.facebook.services" to "Meta preinstalled services",
        "com.heytap.mcs" to "Oppo/Realme push and promos",
        "com.opos.ads" to "Oppo/Realme system ads",
        "com.vivo.globalsearch" to "Vivo hot apps / promos",
        "com.samsung.android.app.spage" to "Samsung Free (news feed)",
        "com.tcl.ad" to "TCL TV ads",
        "com.tcl.tvweishi" to "TCL TV promos",
    )

    private val vendors = listOf(
        "com.google" to "Google", "com.android" to "Android (AOSP)", "android" to "Android",
        "com.samsung" to "Samsung", "com.sec" to "Samsung", "com.osp" to "Samsung",
        "com.miui" to "Xiaomi", "com.xiaomi" to "Xiaomi", "com.mi." to "Xiaomi",
        "com.oneplus" to "OnePlus", "net.oneplus" to "OnePlus",
        "com.oppo" to "Oppo", "com.coloros" to "Oppo/Realme", "com.heytap" to "Oppo/Realme",
        "com.realme" to "Realme", "com.vivo" to "Vivo", "com.bbk" to "Vivo",
        "com.huawei" to "Huawei", "com.hihonor" to "Honor", "com.motorola" to "Motorola",
        "com.lge" to "LG", "com.sony" to "Sony", "com.nothing" to "Nothing",
        "com.asus" to "Asus", "com.lenovo" to "Lenovo", "com.tcl" to "TCL", "com.nokia" to "Nokia",
        "com.hmdglobal" to "Nokia (HMD)", "com.facebook" to "Meta", "com.instagram" to "Meta",
        "com.whatsapp" to "Meta", "com.amazon" to "Amazon", "com.microsoft" to "Microsoft",
        "com.netflix" to "Netflix", "com.spotify" to "Spotify", "com.qualcomm" to "Qualcomm",
        "com.qti" to "Qualcomm", "vendor.qti" to "Qualcomm", "org.codeaurora" to "Qualcomm",
        "com.mediatek" to "MediaTek", "com.mstar" to "MStar (TV chipset)",
        "com.realtek" to "Realtek (TV chipset)", "com.syu" to "FYT car unit",
        "com.fyt" to "FYT car unit", "com.ts." to "Car head unit", "com.android.car" to "Android Automotive",
        "com.jio" to "Jio", "com.airtel" to "Airtel", "com.truecaller" to "Truecaller",
        "com.phonepe" to "PhonePe", "net.one97.paytm" to "Paytm",
    )

    fun vendorOf(pkg: String): String? =
        vendors.firstOrNull { pkg == it.first || pkg.startsWith(it.first + ".") || (it.first.endsWith(".") && pkg.startsWith(it.first)) }?.second

    private val purposes = listOf(
        Regex("launcher|home") to "Home screen / launcher",
        Regex("inputmethod|keyboard|\\.ime|honeyboard|gboard|swiftkey") to "Keyboard",
        Regex("camera") to "Camera",
        Regex("gallery|photos") to "Photos and gallery",
        Regex("music|audio|fmradio|radio") to "Music / audio",
        Regex("video|player|youtube") to "Video",
        Regex("browser|chrome|webview") to "Web browser / web engine",
        Regex("email|\\.mail|gm$") to "Email",
        Regex("mms|messag|sms") to "Messages",
        Regex("dialer|incallui|telecom|\\.phone") to "Phone calls",
        Regex("contacts") to "Contacts",
        Regex("calendar") to "Calendar",
        Regex("clock|alarm") to "Clock and alarms",
        Regex("weather") to "Weather",
        Regex("vending|appstore|market|galaxyapps|store") to "App store",
        Regex("wallpaper") to "Wallpapers",
        Regex("theme") to "Themes",
        Regex("backup|cloud|drive") to "Backup / cloud",
        Regex("update|\\.ota|fota|sdm") to "System updates",
        Regex("game") to "Games / game tools",
        Regex("wallet|\\.pay|paisa|upi") to "Payments / wallet",
        Regex("health|fitness|\\.fit") to "Health and fitness",
        Regex("bixby|assistant|voice|speech|tts") to "Voice assistant / speech",
        Regex("analytics|tracking|feedback|diagnos|logging|logger|stats|telemetry|crash|bugreport") to "Telemetry, analytics or diagnostics",
        Regex("carrier|telephony|\\.stk|simtoolkit|ims") to "Mobile network / SIM",
        Regex("bluetooth") to "Bluetooth",
        Regex("nfc") to "NFC",
        Regex("wifi|wlan") to "Wi-Fi",
        Regex("print") to "Printing",
        Regex("tvlauncher|leanback|tvsettings|\\.tv\\.|\\.tv$") to "Android TV component",
        Regex("\\.car\\.|\\.car$|carlauncher|automotive|canbus") to "Car / infotainment component",
        Regex("cast") to "Screen casting",
        Regex("provider") to "Data provider (stores data for other apps)",
        Regex("overlay") to "Theme overlay (cosmetic)",
        Regex("setup|wizard|oobe") to "First-time setup",
        Regex("facebook|instagram|whatsapp|twitter|snapchat|linkedin|tiktok|musically") to "Social media",
        Regex("netflix|primevideo|hotstar|jiocinema|zee5|sonyliv") to "Streaming",
        Regex("office|docs|sheets|slides|outlook|teams|onedrive") to "Office / productivity",
        Regex("maps|navigation|waze") to "Maps and navigation",
    )

    fun guessPurpose(pkg: String): String? {
        val p = pkg.lowercase()
        return purposes.firstOrNull { it.first.containsMatchIn(p) }?.second
    }

    private val names = mapOf(
        "com.google.android.youtube" to "YouTube", "com.google.android.gm" to "Gmail",
        "com.google.android.apps.maps" to "Google Maps", "com.android.chrome" to "Chrome",
        "com.google.android.apps.photos" to "Google Photos", "com.android.vending" to "Play Store",
        "com.google.android.gms" to "Google Play services", "com.whatsapp" to "WhatsApp",
        "com.instagram.android" to "Instagram", "com.facebook.katana" to "Facebook",
        "com.facebook.orca" to "Messenger", "com.facebook.lite" to "Facebook Lite",
        "com.snapchat.android" to "Snapchat", "com.twitter.android" to "X (Twitter)",
        "com.zhiliaoapp.musically" to "TikTok", "com.spotify.music" to "Spotify",
        "com.netflix.mediaclient" to "Netflix", "com.amazon.avod.thirdpartyclient" to "Prime Video",
        "in.startv.hotstar" to "JioHotstar", "com.truecaller" to "Truecaller",
        "com.phonepe.app" to "PhonePe", "net.one97.paytm" to "Paytm",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay", "com.linkedin.android" to "LinkedIn",
        "org.telegram.messenger" to "Telegram", "com.google.android.apps.messaging" to "Google Messages",
        "com.google.android.dialer" to "Google Phone", "com.google.android.contacts" to "Google Contacts",
        "com.google.android.calendar" to "Google Calendar", "com.google.android.keep" to "Google Keep",
        "com.google.android.apps.docs" to "Google Drive", "com.google.android.inputmethod.latin" to "Gboard",
        "com.google.android.googlequicksearchbox" to "Google app", "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.google.android.apps.tachyon" to "Google Meet", "com.google.android.videos" to "Google TV",
        "com.google.android.apps.wellbeing" to "Digital Wellbeing", "com.google.android.apps.magazines" to "Google News",
        "com.microsoft.office.outlook" to "Outlook", "com.microsoft.teams" to "Teams",
        "com.amazon.mShop.android.shopping" to "Amazon Shopping", "in.amazon.mShop.android.shopping" to "Amazon India",
        "com.flipkart.android" to "Flipkart", "com.myntra.android" to "Myntra",
        "com.application.zomato" to "Zomato", "in.swiggy.android" to "Swiggy",
        "com.olacabs.customer" to "Ola", "com.ubercab" to "Uber", "com.jio.myjio" to "MyJio",
        "com.myairtelapp" to "Airtel Thanks", "com.samsung.android.bixby.agent" to "Bixby",
        "com.sec.android.app.sbrowser" to "Samsung Internet", "com.samsung.android.app.spage" to "Samsung Free",
        "com.miui.msa.global" to "MIUI System Ads", "com.miui.analytics" to "MIUI Analytics",
        "com.google.android.tvlauncher" to "Android TV Home", "com.google.android.apps.tv.launcherx" to "Google TV Home",
        "com.android.settings" to "Settings", "com.android.systemui" to "System UI", "android" to "Android System",
    )

    fun nameFor(pkg: String): String? = names[pkg]

    /** "com.example.super_notes" -> "Super Notes" when nothing better is known. */
    fun prettify(pkg: String): String {
        names[pkg]?.let { return it }
        val skip = setOf("com", "org", "net", "android", "app", "apps", "mobile", "client", "in", "co", "io", "google", "sec", "samsung")
        val parts = pkg.split('.').filter { it.isNotBlank() }
        val pick = parts.lastOrNull { it.lowercase() !in skip && it.length > 1 } ?: parts.lastOrNull() ?: pkg
        return pick.replace('_', ' ').replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    /** Never offered for removal, whatever the database says. */
    val hardProtected = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.shell",
        "com.android.phone", "com.android.providers.settings", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller", "com.android.server.telecom",
        "com.android.inputdevices", "com.android.location.fused", "com.android.externalstorage",
        "com.android.providers.media", "com.android.providers.media.module", "com.google.android.providers.media.module",
        "com.android.networkstack", "com.google.android.networkstack", "com.android.bluetooth",
        "com.android.nfc", "com.android.keychain", "com.android.wallpaperbackup", "app.androidclean",
    )

    val trustedInstallers = setOf(
        "com.android.vending", "com.google.android.feedback", "com.amazon.venezia",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket", "org.fdroid.fdroid",
        "com.xiaomi.market", "com.xiaomi.mipicks", "com.heytap.market", "com.oppo.market",
        "com.bbk.appstore", "com.vivo.appstore", "com.oneplus.market", "com.aurora.store",
    )
}
