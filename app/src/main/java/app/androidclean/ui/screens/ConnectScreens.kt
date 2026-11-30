package app.androidclean.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.androidclean.adb.AdbService
import app.androidclean.adb.PairingCodeReceiver
import app.androidclean.ui.Conn
import app.androidclean.ui.GuideKind
import app.androidclean.ui.MainViewModel

// ============================================================== Welcome

@Composable
fun WelcomeScreen(onPick: (GuideKind) -> Unit, onWallpapers: () -> Unit, vm: MainViewModel) {
    val services by vm.services.collectAsState()
    DisposableEffect(Unit) { vm.startDiscovery(); onDispose { } }
    val known = services.filter { it.kind != AdbService.Kind.PAIRING }
    val ctx = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val crashFile = remember { app.androidclean.AndroidCleanApp.crashFile(ctx.applicationContext as android.app.Application) }
    var crash by remember { mutableStateOf(crashFile.takeIf { it.exists() }?.readText()) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 28.dp, bottom = 8.dp)) {
                Text("Android Clean", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "See every app on a phone, TV or car screen. Find the ads, the risky ones and the junk, then clean it up safely. Everything can be restored.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (crash != null) {
            item {
                SectionCard(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    SectionTitle("Android Clean closed unexpectedly last time", "Copy the details and send them to the developer so it can be fixed.")
                    Text(crash!!.lineSequence().take(6).joinToString("\n"), style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 6)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(crash!!)) }) { Text("Copy details") }
                        TextButton(onClick = { crashFile.delete(); crash = null }) { Text("Dismiss") }
                    }
                }
            }
        }
        if (known.isNotEmpty()) {
            item {
                SectionCard(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    SectionTitle("Ready to connect", "Devices on your Wi-Fi with debugging turned on")
                    known.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.connectService(s) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(s.deviceId, fontWeight = FontWeight.Medium)
                                Text("${s.host}:${s.port}", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { vm.connectService(s) }) { Text("Connect") }
                        }
                    }
                    Text(
                        "Only works if you paired it before. New device? Pick its type below.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { Text("What do you want to clean?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
        val choices = listOf(
            Triple(GuideKind.SELF, Icons.Rounded.Smartphone, "This phone" to "Clean the phone you're holding. No second device needed."),
            Triple(GuideKind.PHONE, Icons.Rounded.PhoneAndroid, "Another phone or tablet" to "A friend's or family member's phone on the same Wi-Fi."),
            Triple(GuideKind.TV, Icons.Rounded.Tv, "Android TV / Google TV" to "Smart TVs, TV boxes and sticks (incl. Fire TV)."),
            Triple(GuideKind.CAR, Icons.Rounded.DirectionsCar, "Car head unit" to "Android infotainment screens and aftermarket units."),
        )
        items(choices) { (kind, icon, text) ->
            ChoiceCard(icon, text.first, text.second) { onPick(kind) }
        }
        item {
            OutlinedButton(onClick = onWallpapers, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Icon(Icons.Rounded.Wallpaper, null); Spacer(Modifier.size(8.dp)); Text("Just browse wallpapers")
            }
        }
    }
}

@Composable
private fun ChoiceCard(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ============================================================== Guide

private data class Step(val title: String, val body: String, val action: Pair<String, String>? = null)

private fun stepsFor(kind: GuideKind): List<Step> = when (kind) {
    GuideKind.SELF -> listOf(
        Step(
            "Turn on Developer options",
            "Open Settings > About phone and tap \"Build number\" 7 times until it says you're a developer.\n" +
                "Samsung: About phone > Software information > Build number.\n" +
                "Xiaomi/Redmi/POCO: About phone > tap \"OS version\" (or MIUI version) 7 times.\n" +
                "Oppo/Realme/OnePlus: About device > Version > tap Build number.",
            "Open About phone" to Settings.ACTION_DEVICE_INFO_SETTINGS,
        ),
        Step("Connect to any Wi-Fi", "Wireless debugging only switches on while you're on Wi-Fi. It doesn't need internet; your own hotspot from another phone is fine."),
        Step(
            "Turn on Wireless debugging",
            "Settings > System > Developer options > Wireless debugging > ON, then tap Allow.\n" +
                "(On some phones Developer options sits right in the main Settings list or under Additional settings.)",
            "Open Developer options" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        ),
        Step(
            "Pair using the notification",
            "Tap \"Show pairing notification\" below. Then inside Wireless debugging tap \"Pair device with pairing code\". " +
                "Pull down the notification shade, tap \"Enter code\" on the Android Clean notification and type the 6 digits. Don't close the code dialog first: the code dies with it.",
        ),
        Step("Done", "Android Clean connects to itself automatically. Next time just open the app; no pairing needed while Wireless debugging is on."),
    )
    GuideKind.PHONE -> listOf(
        Step(
            "On the OTHER phone: Developer options",
            "Settings > About phone > tap \"Build number\" 7 times.\n" +
                "Samsung: About phone > Software information. Xiaomi: tap \"OS version\". Oppo/Realme/OnePlus: About device > Version.",
        ),
        Step("Same Wi-Fi for both", "Both phones must be on the same Wi-Fi. If the Wi-Fi is a guest/office network that blocks devices, turn on this phone's hotspot and connect the other phone to it."),
        Step("On the OTHER phone: Wireless debugging", "Settings > System > Developer options > Wireless debugging > ON > Allow."),
        Step(
            "Pair with code",
            "On the other phone tap \"Pair device with pairing code\". It shows a 6-digit code and an IP address & port. " +
                "Below, pick the device we found (or type the IP and port), enter the code and tap Pair.",
        ),
        Step("Connect", "We connect automatically after pairing. If not, type the IP address & Port shown at the top of the Wireless debugging screen (not the pairing one)."),
    )
    GuideKind.TV -> listOf(
        Step(
            "Unlock Developer options on the TV",
            "Google TV: Settings > System > About > scroll to \"Android TV OS build\" and press OK 7 times.\n" +
                "Android TV: Settings > Device Preferences > About > Build, press OK 7 times.\n" +
                "Fire TV: Settings > My Fire TV > About > press OK on your device name 7 times.",
        ),
        Step(
            "Turn on debugging",
            "Go back to Developer options (System or Device Preferences > Developer options).\n" +
                "• Newer TVs (Android TV 11+): turn on Wireless debugging and use Pair with code below.\n" +
                "• Older TVs, boxes, Fire TV: turn on \"USB debugging\" / \"ADB debugging\" and, if present, \"Network debugging\". Then use the Classic tab below with port 5555.",
        ),
        Step("Find the TV's IP", "Settings > Network & Internet > your Wi-Fi network > IP address. Keep this phone on the same Wi-Fi."),
        Step("Pair or connect", "Wireless debugging: enter the code shown on the TV.\nClassic: tap Connect, then on the TV choose \"Always allow from this computer\" and press OK."),
    )
    GuideKind.CAR -> listOf(
        Step(
            "Unlock Developer options",
            "On the head unit: Settings > About (sometimes System > About device) > tap \"Build number\" 7 times.\n" +
                "Some aftermarket units ask for a factory password instead; it's in the seller's manual or listing.",
        ),
        Step("Put both on one network", "Easiest: turn on this phone's hotspot and connect the car screen to it. Then the two can always see each other, even while driving."),
        Step(
            "Turn on debugging",
            "Developer options > Wireless debugging (Android 11+ units) and use Pair with code below.\n" +
                "Older units: turn on USB debugging and \"ADB over network\" / \"Wireless ADB\", then use the Classic tab with port 5555.",
        ),
        Step(
            "Good to know",
            "Factory-fitted Android Automotive cars (Volvo, Polestar, some GM/Renault) usually lock Developer options, so they can't be cleaned this way. " +
                "Android Auto runs on your phone, not the car: clean the phone instead.",
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(kind: GuideKind, vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val conn by vm.conn.collectAsState()
    val services by vm.services.collectAsState()
    var openStep by rememberSaveable { mutableIntStateOf(0) }
    val steps = remember(kind) { stepsFor(kind) }

    DisposableEffect(Unit) { vm.startDiscovery(); onDispose { } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        PairingCodeReceiver.showCodePrompt(ctx, vm.session.selfPairingService()?.port)
    }

    // Keep the notification's text fresh once the pairing port shows up.
    val selfPairing = services.firstOrNull { it.kind == AdbService.Kind.PAIRING && it.host in vm.session.ownAddresses() }
    LaunchedEffect(selfPairing?.port) {
        if (kind == GuideKind.SELF && selfPairing != null) PairingCodeReceiver.showCodePrompt(ctx, selfPairing.port)
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text(when (kind) {
                    GuideKind.SELF -> "Clean this phone"; GuideKind.PHONE -> "Connect a phone"
                    GuideKind.TV -> "Connect a TV"; GuideKind.CAR -> "Connect a car screen"
                }) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(steps.size) { i ->
                StepCard(i, steps[i], expanded = openStep == i, done = i < openStep,
                    onToggle = { openStep = if (openStep == i) -1 else i },
                    onNext = { openStep = i + 1 },
                    onAction = { action ->
                        runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    },
                )
            }
            item { ConnStatus(conn, vm) }
            item {
                if (kind == GuideKind.SELF) SelfPairPanel(vm, onShowNotif = {
                    if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else PairingCodeReceiver.showCodePrompt(ctx, vm.session.selfPairingService()?.port)
                })
                else RemotePairPanel(vm, services, conn, allowClassic = kind != GuideKind.PHONE)
            }
            item { Troubleshooting(kind) }
        }
    }
}

@Composable
private fun StepCard(
    index: Int, step: Step, expanded: Boolean, done: Boolean,
    onToggle: () -> Unit, onNext: () -> Unit, onAction: (String) -> Unit,
) {
    Card(
        onClick = onToggle,
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (done) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                        else Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Text(step.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 10.dp, start = 42.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(step.body, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        step.action?.let { (label, action) ->
                            FilledTonalButton(onClick = { onAction(action) }) { Text(label) }
                        }
                        TextButton(onClick = onNext) { Text("Done, next") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnStatus(conn: Conn, vm: MainViewModel) {
    val tone: Tone; val text: String
    when (conn) {
        is Conn.Working -> { tone = Tone.INFO; text = conn.message }
        is Conn.Failed -> { tone = Tone.DANGER; text = conn.message }
        is Conn.Paired -> { tone = Tone.SAFE; text = "Paired with ${conn.host}. Now enter the connect port." }
        is Conn.Connected -> { tone = Tone.SAFE; text = "Connected to ${conn.device.displayName}" }
        Conn.Idle -> return
    }
    Card(
        Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (conn is Conn.Working) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else StatusDot(tone, 12.dp)
            Text(text, modifier = Modifier.padding(start = 12.dp).weight(1f))
            if (conn is Conn.Failed) TextButton(onClick = { vm.resetError() }) { Text("OK") }
        }
    }
}

@Composable
private fun SelfPairPanel(vm: MainViewModel, onShowNotif: () -> Unit) {
    val services by vm.services.collectAsState()
    val mine = vm.session.ownAddresses()
    val pairing = services.firstOrNull { it.kind == AdbService.Kind.PAIRING && it.host in mine }
    val connect = services.firstOrNull { it.kind == AdbService.Kind.CONNECT && it.host in mine }
    SectionCard(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        SectionTitle("Pair this phone")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WifiFind, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                when {
                    pairing != null -> "Pairing dialog found on port ${pairing.port}. Use the notification to enter the code."
                    connect != null -> "Wireless debugging is ON. Open \"Pair device with pairing code\", or connect if already paired."
                    else -> "Waiting for Wireless debugging to turn on…"
                },
                modifier = Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onShowNotif) { Text("Show pairing notification") }
            if (connect != null) OutlinedButton(onClick = { vm.connectSelf() }) { Text("Connect") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemotePairPanel(vm: MainViewModel, services: List<AdbService>, conn: Conn, allowClassic: Boolean) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = pair with code, 1 = classic
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var connectPort by rememberSaveable { mutableStateOf("") }
    var classicHost by rememberSaveable { mutableStateOf(vm.lastLegacyHost) }
    var classicPort by rememberSaveable { mutableStateOf("5555") }
    val mine = vm.session.ownAddresses()
    val pairing = services.filter { it.kind == AdbService.Kind.PAIRING && it.host !in mine }
    val connectable = services.filter { it.kind != AdbService.Kind.PAIRING && it.host !in mine }

    // Auto-fill the first pairing service we see.
    LaunchedEffect(pairing.firstOrNull()) {
        pairing.firstOrNull()?.let { if (host.isBlank() || port.isBlank()) { host = it.host; port = it.port.toString() } }
    }

    SectionCard(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        if (allowClassic) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(mode == 0, { mode = 0 }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Pair with code") }
                SegmentedButton(mode == 1, { mode = 1 }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Classic (5555)") }
            }
        }
        if (mode == 0) {
            if (pairing.isNotEmpty()) {
                Text("Found on your network:", style = MaterialTheme.typography.labelLarge)
                pairing.forEach { s ->
                    Pill("${s.deviceId}  ${s.host}:${s.port}", if (s.host == host && s.port.toString() == port) Tone.SAFE else Tone.NEUTRAL)
                }
            } else {
                Text(
                    "Looking for a device showing the pairing code… You can also type what it shows.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(host, { host = it.trim() }, label = { Text("IP address") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.weight(1.6f))
                OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("6-digit pairing code") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth())
            Button(
                onClick = { vm.pairAndConnect(host, port.toIntOrNull() ?: 0, code) },
                enabled = host.isNotBlank() && port.isNotBlank() && code.length == 6 && conn !is Conn.Working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Pair and connect") }

            if (conn is Conn.Paired || connectable.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                SectionTitle("Connect", "Already paired? Use the IP address & Port at the top of the Wireless debugging screen.")
                connectable.forEach { s ->
                    OutlinedButton(onClick = { vm.connectService(s) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Connect to ${s.deviceId} (${s.host}:${s.port})")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(connectPort, { connectPort = it.filter(Char::isDigit) }, label = { Text("Connect port") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    Button(
                        onClick = { vm.connect((conn as? Conn.Paired)?.host ?: host, connectPort.toIntOrNull() ?: 0) },
                        enabled = connectPort.isNotBlank() && (host.isNotBlank() || conn is Conn.Paired),
                    ) { Text("Connect") }
                }
            }
        } else {
            Text(
                "For older TVs, boxes and head units with \"ADB/Network debugging\". After you tap Connect, accept the prompt on the device's screen.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(classicHost, { classicHost = it.trim() }, label = { Text("Device IP") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.weight(1.6f))
                OutlinedTextField(classicPort, { classicPort = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Button(
                onClick = { vm.connect(classicHost, classicPort.toIntOrNull() ?: 5555, legacy = true) },
                enabled = classicHost.isNotBlank() && conn !is Conn.Working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Connect") }
        }
    }
}

@Composable
private fun Troubleshooting(kind: GuideKind) {
    var open by remember { mutableStateOf(false) }
    Card(
        onClick = { open = !open },
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Something not working?", style = MaterialTheme.typography.titleSmall)
            if (open) {
                val tips = buildList {
                    add("Pairing code rejected: codes expire the moment the dialog closes. Reopen it and use the new code and port.")
                    add("Device not found: make sure both are on the same Wi-Fi. Guest, office and hotel networks often block devices from seeing each other; use a phone hotspot instead.")
                    add("\"Connection refused\": Wireless debugging turned itself off (it does when Wi-Fi changes) or the port changed. Turn it back on.")
                    if (kind != GuideKind.SELF && kind != GuideKind.PHONE)
                        add("Classic 5555 refused: the device has network debugging off. Some need a one-time \"adb tcpip 5555\" from a computer over USB.")
                    if (kind == GuideKind.SELF)
                        add("No notification? Allow notifications for Android Clean, or use split screen with Settings.")
                    add("When you're done, turn Wireless debugging off. That's the safest default.")
                }
                tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            } else Text("Tap for fixes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
