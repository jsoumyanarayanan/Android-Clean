package app.androidclean.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.androidclean.data.AdLevel
import app.androidclean.data.AppFilter
import app.androidclean.data.AppInfo
import app.androidclean.data.Verdict
import app.androidclean.data.matches
import app.androidclean.ui.MainViewModel
import app.androidclean.ui.theme.LocalStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(vm: MainViewModel, initial: AppFilter) {
    val apps by vm.apps.collectAsState()
    val busy by vm.busy.collectAsState()
    val names by vm.names.collectAsState()
    var filter by rememberSaveable { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    val local = vm.device?.isThisPhone == true

    val shown = remember(apps, filter, query) {
        val q = query.trim().lowercase()
        apps.filter { it.matches(filter) }
            .filter { q.isEmpty() || it.displayName.lowercase().contains(q) || it.packageName.contains(q) }
            .let { list ->
                when (filter) {
                    AppFilter.RISKY -> list.sortedByDescending { it.riskScore }
                    else -> list
                }
            }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
            placeholder = { Text("Search ${apps.count { it.installed }} apps") },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppFilter.entries.toList()) { f ->
                FilterChip(
                    selected = filter == f, onClick = { filter = f },
                    label = { Text("${f.title} ${apps.count { it.matches(f) }}") },
                )
            }
        }
        names?.let { (done, total) ->
            Text(
                "Loading real names and icons: $done of $total",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        Text(
            filterHelp(filter),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(shown, key = { it.packageName }) { a ->
                AppRow(a, vm, local, a.packageName in busy) { selected = a.packageName }
            }
            if (shown.isEmpty()) item {
                Text("Nothing here.", modifier = Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    val sel = apps.firstOrNull { it.packageName == selected }
    if (sel != null) {
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            AppDetail(sel, vm, local, sel.packageName in busy)
        }
    }
}

private fun filterHelp(f: AppFilter) = when (f) {
    AppFilter.ALL -> "Everything installed for the main user."
    AppFilter.USER -> "Apps someone installed. All of these can be uninstalled."
    AppFilter.SYSTEM -> "Came with the device. Only some are safe to remove: check the label."
    AppFilter.ADS -> "Contain advertising SDKs or ad-targeting APIs. Based on what the app declares."
    AppFilter.RISKY -> "Powerful access: reading SMS, screen control, device admin, sideloaded. Sorted by risk."
    AppFilter.REMOVABLE -> "Everything that isn't marked as core. Read each label before removing."
    AppFilter.BLOAT -> "Marked \"Recommended\" by the UAD-ng community list. Removing them is safe."
    AppFilter.DISABLED -> "Turned off. They stay installed but never run."
    AppFilter.REMOVED -> "Removed for this user. Tap one to restore it."
}

@Composable
private fun AppRow(a: AppInfo, vm: MainViewModel, local: Boolean, busy: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        leadingContent = { AppIcon(a, vm.session.device, local) },
        headlineContent = { Text(a.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(a.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                Badges(a)
            }
        },
        trailingContent = { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Badges(a: AppInfo) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!a.installed) Pill("Removed", Tone.NEUTRAL)
        else Pill(a.verdict.title, a.verdict.tone())
        if (a.isSystem) Pill("System", Tone.NEUTRAL)
        if (a.isDisabled && a.installed) Pill("Disabled", Tone.NEUTRAL, Icons.Rounded.Block)
        if (a.adLevel == AdLevel.ADS) Pill("Ads", Tone.WARN, Icons.Rounded.MoneyOff)
        else if (a.adLevel == AdLevel.TRACKING) Pill("Tracking", Tone.NEUTRAL, Icons.Rounded.Visibility)
        if (a.isDangerous) Pill("Risk ${a.riskScore}", Tone.DANGER, Icons.Rounded.GppMaybe)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDetail(a: AppInfo, vm: MainViewModel, local: Boolean, busy: Boolean) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val s = LocalStatus.current

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(a, vm.session.device, local, 56.dp)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(a.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(a.packageName, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text(
                    listOfNotNull(a.versionName?.let { "v$it" }, a.vendor, if (a.isSystem) "system app" else "user app", a.uad?.list?.takeIf { it.isNotBlank() }?.let { "UAD: $it" })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }

        Badges(a)

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(a.verdict.tone(), 12.dp)
                Text(a.verdict.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
            }
            Text(a.verdict.help, style = MaterialTheme.typography.bodyMedium)
            if (!a.uad?.neededBy.isNullOrEmpty()) Text(
                "Needed by: ${a.uad!!.neededBy.joinToString()}", style = MaterialTheme.typography.bodySmall, color = s.warn,
            )
        }

        SectionCard {
            SectionTitle("What it does")
            Text(a.purpose, style = MaterialTheme.typography.bodyMedium)
        }

        if (a.adSignals.isNotEmpty()) SectionCard {
            SectionTitle(if (a.adLevel == AdLevel.ADS) "Ads" else "Tracking")
            a.adSignals.forEach { Text("• ${it.text}", style = MaterialTheme.typography.bodyMedium) }
        }

        if (a.riskSignals.isNotEmpty()) SectionCard {
            SectionTitle("Access & risk", "Score ${a.riskScore}. 5+ for an installed app is worth a look.")
            a.riskSignals.forEach { Text("• ${it.text}", style = MaterialTheme.typography.bodyMedium) }
        }

        val dangerousGranted = a.grantedPermissions.filter { it.startsWith("android.permission.") }
            .map { it.removePrefix("android.permission.") }
            .filter { it in setOf("CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
                "READ_CONTACTS", "WRITE_CONTACTS", "READ_SMS", "SEND_SMS", "RECEIVE_SMS", "READ_CALL_LOG", "READ_PHONE_STATE",
                "CALL_PHONE", "BODY_SENSORS", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_EXTERNAL_STORAGE", "POST_NOTIFICATIONS",
                "NEARBY_WIFI_DEVICES", "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "READ_CALENDAR") }
        if (dangerousGranted.isNotEmpty()) SectionCard {
            SectionTitle("Permissions it has right now")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dangerousGranted.sorted().forEach { Pill(it.lowercase().replace('_', ' '), Tone.NEUTRAL) }
            }
        }

        // ---------- actions
        HorizontalDivider()
        if (a.isProtected) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = s.danger)
                Text("Protected: removing this would break the device.", modifier = Modifier.padding(start = 8.dp))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!a.installed) {
                Button(onClick = { vm.restore(a.packageName) }, enabled = !busy) {
                    Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore")
                }
            } else {
                if (a.canRemove) {
                    val risky = a.verdict == Verdict.EXPERT || a.verdict == Verdict.UNKNOWN
                    Button(
                        onClick = {
                            if (risky) {
                                confirm = "${a.displayName} is ${a.verdict.title.lowercase()}. ${a.verdict.help} You can restore it later from \"Removed\"." to { vm.uninstall(a) }
                            } else {
                                vm.uninstall(a)
                            }
                        },
                        enabled = !busy,
                        colors = if (risky) ButtonDefaults.buttonColors(containerColor = s.warn) else ButtonDefaults.buttonColors(),
                    ) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(6.dp)); Text("Remove") }
                    if (a.isDisabled) OutlinedButton(onClick = { vm.enable(a.packageName) }, enabled = !busy) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Enable")
                    } else OutlinedButton(onClick = { vm.disable(a) }, enabled = !busy) {
                        Icon(Icons.Rounded.Block, null); Spacer(Modifier.width(6.dp)); Text("Disable")
                    }
                } else if (a.isDisabled && !a.isProtected) {
                    OutlinedButton(onClick = { vm.enable(a.packageName) }, enabled = !busy) { Text("Enable") }
                }
                OutlinedButton(onClick = { vm.forceStop(a.packageName) }, enabled = !busy) {
                    Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(6.dp)); Text("Force stop")
                }
                if (a.label == null && !local) OutlinedButton(onClick = { vm.fetchLabel(a) }, enabled = !busy) {
                    Icon(Icons.Rounded.Info, null); Spacer(Modifier.width(6.dp)); Text("Get real name & icon")
                }
                if (!a.isSystem) OutlinedButton(onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${a.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Icon(Icons.Rounded.Shop, null); Spacer(Modifier.width(6.dp)); Text("Play Store") }
                if (!a.isSystem && !a.isProtected) TextButton(
                    onClick = { confirm = "Uninstall ${a.displayName} completely? This frees storage but can't be restored from here; you'd reinstall it from the store." to { vm.uninstallCompletely(a) } },
                    enabled = !busy,
                ) { Icon(Icons.Rounded.DeleteForever, null, tint = s.danger); Spacer(Modifier.width(6.dp)); Text("Uninstall completely", color = s.danger) }
                if (!a.isProtected) TextButton(
                    onClick = { confirm = "Clear all data of ${a.displayName}? Logins, settings and files inside the app are deleted. This can't be undone." to { vm.clearData(a.packageName) } },
                    enabled = !busy,
                ) { Text("Clear data", color = s.danger) }
            }
        }
        Text(
            "\"Remove\" uninstalls for the main user and keeps a restore point. Nothing is permanently deleted unless you choose \"Uninstall completely\".",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
    }

    confirm?.let { (text, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Are you sure?") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { action(); confirm = null }) { Text("Yes, do it") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}
