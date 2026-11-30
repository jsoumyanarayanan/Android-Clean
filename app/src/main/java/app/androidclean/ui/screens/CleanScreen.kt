package app.androidclean.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.androidclean.data.AppInfo
import app.androidclean.data.Verdict
import app.androidclean.ui.MainViewModel

@Composable
fun CleanScreen(vm: MainViewModel) {
    val apps by vm.apps.collectAsState()
    val clean by vm.clean.collectAsState()
    val local = vm.device?.isThisPhone == true

    val bloat = remember(apps) { apps.filter { it.canRemove && it.verdict == Verdict.SAFE } }
    val ads = remember(apps) { apps.filter { it.canRemove && it.isUser && it.isAdBased } }
    val risky = remember(apps) { apps.filter { it.canRemove && it.isDangerous && it.packageName !in bloat.map { b -> b.packageName } } }

    // Bloatware is pre-selected; ads and risky apps need a conscious choice.
    var picked by remember(apps) { mutableStateOf(bloat.map { it.packageName }.toSet()) }
    var disableInstead by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard {
                SectionTitle("Smart clean", "Pick what goes. Every app can be restored later from Home > Removed.")
                if (clean.running) {
                    LinearProgressIndicator(progress = { if (clean.total == 0) 0f else clean.done / clean.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                    Text("Removing ${clean.current} (${clean.done + 1}/${clean.total})", style = MaterialTheme.typography.bodySmall)
                } else if (clean.finished) {
                    Text(
                        "Cleaned ${clean.total - clean.failed.size} of ${clean.total} apps." +
                            if (clean.failed.isNotEmpty()) " Couldn't remove: ${clean.failed.joinToString()}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { vm.dismissClean() }) { Text("OK") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Disable instead of remove", style = MaterialTheme.typography.bodyLarge)
                            Text("Gentler. Good for TVs and car units.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(disableInstead, { disableInstead = it })
                    }
                    Button(onClick = { confirm = true }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.CleaningServices, null); Spacer(Modifier.width(8.dp))
                        Text("${if (disableInstead) "Disable" else "Remove"} ${picked.size} apps")
                    }
                }
            }
        }
        group("Bloatware", "Marked safe to remove by the UAD-ng community list", bloat, picked, local, vm) { picked = it }
        group("Ad-based apps you installed", "These show ads or use ad-targeting. Pick the ones you don't need.", ads, picked, local, vm) { picked = it }
        group("Risky apps", "Strong access to your data. Remove anything you don't recognise.", risky, picked, local, vm) { picked = it }
        if (bloat.isEmpty() && ads.isEmpty() && risky.isEmpty()) item {
            Text("Nothing to clean. This device is already tidy.", modifier = Modifier.padding(16.dp))
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("${if (disableInstead) "Disable" else "Remove"} ${picked.size} apps?") },
        text = { Text("They'll be ${if (disableInstead) "disabled" else "removed for the main user"}. You can bring any of them back from Home > Removed or Restore all.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                vm.runClean(apps.filter { it.packageName in picked }, disableInstead)
            }) { Text("Clean now") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.group(
    title: String, sub: String, list: List<AppInfo>, picked: Set<String>, local: Boolean, vm: MainViewModel,
    onChange: (Set<String>) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "h_$title") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("$title (${list.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val all = list.all { it.packageName in picked }
            TextButton(onClick = {
                val ids = list.map { it.packageName }.toSet()
                onChange(if (all) picked - ids else picked + ids)
            }) { Text(if (all) "None" else "All") }
        }
    }
    items(list, key = { "${title}_${it.packageName}" }) { a ->
        val checked = a.packageName in picked
        Row(
            Modifier.fillMaxWidth().clickable { onChange(if (checked) picked - a.packageName else picked + a.packageName) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked, { onChange(if (checked) picked - a.packageName else picked + a.packageName) })
            AppIcon(a, vm.session.device, local, 36.dp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(a.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.purpose.lineSequence().first(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
