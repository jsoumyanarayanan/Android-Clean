package app.androidclean.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.androidclean.data.AppFilter
import app.androidclean.data.DeviceKind
import app.androidclean.data.matches
import app.androidclean.ui.Conn
import app.androidclean.ui.MainViewModel
import app.androidclean.ui.theme.LocalStatus

@Composable
fun HomeScreen(vm: MainViewModel, openApps: (AppFilter) -> Unit, openClean: () -> Unit) {
    val conn by vm.conn.collectAsState()
    val apps by vm.apps.collectAsState()
    val scan by vm.scan.collectAsState()
    val log by vm.log.collectAsState()
    val names by vm.names.collectAsState()
    val device = (conn as? Conn.Connected)?.device ?: return

    val count = { f: AppFilter -> apps.count { it.matches(f) } }
    val bloat = count(AppFilter.BLOAT)
    val risky = count(AppFilter.RISKY)
    val ads = count(AppFilter.ADS)
    val score = (100 - minOf(40, bloat) - 6 * risky - 2 * ads).coerceIn(0, 100)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(170.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (device.kind) { DeviceKind.TV -> Icons.Rounded.Tv; DeviceKind.CAR -> Icons.Rounded.DirectionsCar; else -> Icons.Rounded.PhoneAndroid },
                        null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp),
                    )
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(device.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Android ${device.androidVersion} · ${device.kind.title}" + if (device.isThisPhone) " · this phone" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.rescan() }, enabled = !scan.running) { Icon(Icons.Rounded.Refresh, "Scan again") }
                    IconButton(onClick = { vm.disconnect() }) { Icon(Icons.Rounded.LinkOff, "Disconnect") }
                }
                if (scan.running) {
                    LinearProgressIndicator(progress = { scan.progress }, modifier = Modifier.fillMaxWidth())
                    Text(scan.step, style = MaterialTheme.typography.bodySmall)
                }
                names?.let { (done, total) ->
                    LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                    Text("Loading real app names and icons: $done of $total", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                scan.error?.let {
                    Text("Scan failed: $it", color = LocalStatus.current.danger, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { vm.rescan() }) { Text("Try again") }
                }
            }
        }

        if (scan.done) {
            item(span = { GridItemSpan(maxLineSpan) }) { ScoreCard(score, bloat, risky, ads, openClean) }

            val tiles = listOf(
                Tile("Installed apps", count(AppFilter.USER), Icons.Rounded.Apps, Tone.INFO, AppFilter.USER),
                Tile("System apps", count(AppFilter.SYSTEM), Icons.Rounded.Memory, Tone.NEUTRAL, AppFilter.SYSTEM),
                Tile("Ad-based", ads, Icons.Rounded.MoneyOff, Tone.WARN, AppFilter.ADS),
                Tile("Dangerous", risky, Icons.Rounded.GppMaybe, Tone.DANGER, AppFilter.RISKY),
                Tile("Safe to remove", bloat, Icons.Rounded.CleaningServices, Tone.SAFE, AppFilter.BLOAT),
                Tile("Can remove", count(AppFilter.REMOVABLE), Icons.Rounded.AutoDelete, Tone.INFO, AppFilter.REMOVABLE),
                Tile("Disabled", count(AppFilter.DISABLED), Icons.Rounded.Block, Tone.NEUTRAL, AppFilter.DISABLED),
                Tile("Removed (restorable)", count(AppFilter.REMOVED), Icons.Rounded.Restore, Tone.NEUTRAL, AppFilter.REMOVED),
            )
            items(tiles) { t -> StatTile(t) { openApps(t.filter) } }

            item(span = { GridItemSpan(maxLineSpan) }) { TweaksCard(vm, device.isThisPhone) }

            if (log.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard {
                    SectionTitle("Cleaned on this device", "${log.size} apps removed or disabled with Android Clean")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openApps(AppFilter.REMOVED) }) { Text("Review") }
                        OutlinedButton(onClick = { vm.restoreAll() }) { Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore all") }
                    }
                }
            }
        }
    }
}

private data class Tile(val title: String, val value: Int, val icon: ImageVector, val tone: Tone, val filter: AppFilter)

@Composable
private fun StatTile(t: Tile, onClick: () -> Unit) {
    val s = LocalStatus.current
    val (fg, bg) = when (t.tone) {
        Tone.SAFE -> s.safe to s.safeBg; Tone.WARN -> s.warn to s.warnBg
        Tone.DANGER -> s.danger to s.dangerBg; Tone.INFO -> s.info to s.infoBg
        Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(onClick = onClick, shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Icon(t.icon, null, tint = fg)
            Spacer(Modifier.height(10.dp))
            Text("${t.value}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = fg)
            Text(t.title, style = MaterialTheme.typography.bodyMedium, color = fg)
        }
    }
}

@Composable
private fun ScoreCard(score: Int, bloat: Int, risky: Int, ads: Int, openClean: () -> Unit) {
    val s = LocalStatus.current
    val color = when { score >= 80 -> s.safe; score >= 55 -> s.warn; else -> s.danger }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { score / 100f }, modifier = Modifier.size(84.dp), color = color, strokeWidth = 8.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text("$score", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.padding(start = 18.dp).weight(1f)) {
                Text("Clean score", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        bloat + risky + ads == 0 -> "Looks clean. Nothing urgent to remove."
                        else -> "$bloat bloatware, $ads ad-based and $risky risky apps found."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(onClick = openClean, modifier = Modifier.fillMaxWidth(), enabled = bloat + risky + ads > 0) {
            Icon(Icons.Rounded.CleaningServices, null); Spacer(Modifier.width(8.dp)); Text("Smart clean")
        }
    }
}

@Composable
private fun TweaksCard(vm: MainViewModel, isThisPhone: Boolean) {
    SectionCard {
        SectionTitle("Speed up", "Quick, reversible system tweaks")
        Text("Animation speed", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { vm.tweak { setAnimationScale(1f) } }, label = { Text("Normal 1x") })
            AssistChip(onClick = { vm.tweak { setAnimationScale(0.5f) } }, label = { Text("Fast 0.5x") }, leadingIcon = { Icon(Icons.Rounded.Speed, null) })
            AssistChip(onClick = { vm.tweak { setAnimationScale(0f) } }, label = { Text("Off") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { vm.tweak { trimCaches() } }) { Text("Clear all app caches") }
            if (!isThisPhone) FilledTonalButton(onClick = { vm.tweak { killBackground() } }) { Text("Stop background apps") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Debloat database: UAD-ng", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { vm.updateDatabase() }) { Icon(Icons.Rounded.Update, null); Spacer(Modifier.width(6.dp)); Text("Update") }
        }
    }
}
