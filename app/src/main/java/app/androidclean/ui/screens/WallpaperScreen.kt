package app.androidclean.ui.screens

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.androidclean.AndroidCleanApp
import app.androidclean.data.WallSource
import app.androidclean.data.Wallpaper
import app.androidclean.data.WallpaperRepository
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class WallpaperViewModel(app: Application) : AndroidViewModel(app) {
    private val session = (app as AndroidCleanApp).session
    private val repo = session.wallpapers

    val items = MutableStateFlow<List<Wallpaper>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val source = MutableStateFlow(WallSource.TOP)
    val query = MutableStateFlow("")
    val working = MutableStateFlow(false)
    private val _msg = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _msg.asSharedFlow()
    private var page = 1
    private var end = false
    var landscape = false

    fun reload() {
        page = 1; end = false; items.value = emptyList(); more()
    }

    fun more() {
        if (loading.value || end) return
        viewModelScope.launch {
            loading.value = true; error.value = null
            runCatching { repo.load(source.value, page, query.value, landscape) }
                .onSuccess { list ->
                    if (list.isEmpty()) end = true
                    items.value = (items.value + list).distinctBy { it.id }
                    page++
                }
                .onFailure { error.value = it.message ?: "Couldn't load wallpapers" }
            loading.value = false
        }
    }

    fun setLocal(w: Wallpaper, t: WallpaperRepository.Target) = work {
        repo.setOnThisPhone(w, t); "Wallpaper set"
    }

    fun send(w: Wallpaper) = work {
        check(session.adb.isConnected) { "Connect a device first" }
        repo.sendToDevice(w, session.adb)
    }

    val deviceConnected: Boolean get() = session.adb.isConnected

    private fun work(block: suspend () -> String) {
        if (working.value) return
        viewModelScope.launch {
            working.value = true
            runCatching { block() }.onSuccess { _msg.tryEmit(it) }.onFailure { _msg.tryEmit("Failed: ${it.message}") }
            working.value = false
        }
    }
}

@Composable
fun WallpaperScreen(onMessage: (String) -> Unit) {
    val vm: WallpaperViewModel = viewModel()
    val walls by vm.items.collectAsState()
    val loading by vm.loading.collectAsState()
    val error by vm.error.collectAsState()
    val source by vm.source.collectAsState()
    val query by vm.query.collectAsState()
    var open by remember { mutableStateOf<Wallpaper?>(null) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val grid = rememberLazyStaggeredGridState()

    LaunchedEffect(Unit) {
        vm.landscape = landscape
        if (vm.items.value.isEmpty()) vm.reload()
    }
    LaunchedEffect(Unit) { vm.messages.collect { onMessage(it) } }
    // Infinite scroll
    val nearEnd by remember { derivedStateOf {
        val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        last >= grid.layoutInfo.totalItemsCount - 6
    } }
    LaunchedEffect(Unit) {
        snapshotFlow { nearEnd }.distinctUntilChanged().filter { it }.collect { vm.more() }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { vm.query.value = it },
            placeholder = { Text("Search: mountains, minimal, space…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true, shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (vm.source.value == WallSource.BING) vm.source.value = WallSource.TOP
                vm.reload()
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WallSource.entries.toList()) { s ->
                FilterChip(selected = s == source, onClick = { vm.source.value = s; vm.reload() }, label = { Text(s.title) })
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(if (landscape) 260.dp else 150.dp),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalItemSpacing = 10.dp,
        ) {
            items(walls, key = { it.id }) { w ->
                val bg = w.color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                    ?: MaterialTheme.colorScheme.surfaceContainerHigh
                AsyncImage(
                    model = w.thumb, contentDescription = w.title, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(if (landscape) 16f / 9f else 9f / 16f)
                        .clip(MaterialTheme.shapes.large).background(bg).clickable { open = w },
                )
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> CircularProgressIndicator()
                        error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(error!!, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { vm.more() }) { Text("Retry") }
                        }
                        walls.isNotEmpty() -> Text("Wallpapers from wallhaven.cc and Bing", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    open?.let { w -> Preview(w, vm, onClose = { open = null }) }
}

@Composable
private fun Preview(w: Wallpaper, vm: WallpaperViewModel, onClose: () -> Unit) {
    val working by vm.working.collectAsState()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(model = w.full, contentDescription = w.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            IconButton(
                onClick = onClose,
                modifier = Modifier.statusBarsPadding().padding(12.dp).align(Alignment.TopEnd),
                colors = IconButtonDefaults.filledTonalIconButtonColors(),
            ) { Icon(Icons.Rounded.Close, "Close") }
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (w.title.isNotBlank()) Text(w.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(w.credit, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (working) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { vm.setLocal(w, WallpaperRepository.Target.HOME) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Home, null); Spacer(Modifier.width(4.dp)); Text("Home")
                            }
                            FilledTonalButton(onClick = { vm.setLocal(w, WallpaperRepository.Target.LOCK) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Lock, null); Spacer(Modifier.width(4.dp)); Text("Lock")
                            }
                            FilledTonalButton(onClick = { vm.setLocal(w, WallpaperRepository.Target.BOTH) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Smartphone, null); Spacer(Modifier.width(4.dp)); Text("Both")
                            }
                        }
                        if (vm.deviceConnected) Button(onClick = { vm.send(w) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.AutoMirrored.Rounded.Send, null); Spacer(Modifier.width(8.dp)); Text("Send to connected device")
                        }
                    }
                }
            }
        }
    }
}
