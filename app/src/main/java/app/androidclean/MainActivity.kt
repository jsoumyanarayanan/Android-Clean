package app.androidclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.androidclean.data.AppFilter
import app.androidclean.ui.Conn
import app.androidclean.ui.GuideKind
import app.androidclean.ui.MainViewModel
import app.androidclean.ui.screens.AppsScreen
import app.androidclean.ui.screens.CleanScreen
import app.androidclean.ui.screens.GuideScreen
import app.androidclean.ui.screens.HomeScreen
import app.androidclean.ui.screens.WallpaperScreen
import app.androidclean.ui.screens.WelcomeScreen
import app.androidclean.ui.theme.AndroidCleanTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AndroidCleanTheme { Root() } }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Root() {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val conn by vm.conn.collectAsState()
    val connected = conn is Conn.Connected
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()

    val show: (String) -> Unit = { m -> scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m) } }
    LaunchedEffect(Unit) { vm.messages.collect { show(it) } }

    // Jump to the dashboard as soon as a device connects; back to start when it drops.
    LaunchedEffect(connected) {
        if (connected && (route.startsWith("welcome") || route.startsWith("guide"))) {
            nav.navigate("home") { popUpTo(nav.graph.id) { inclusive = true } }
        } else if (!connected && (route == "home" || route.startsWith("apps") || route == "clean")) {
            nav.navigate("welcome") { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    val tabs = if (connected) listOf(
        Tab("home", "Home", Icons.Rounded.Dashboard),
        Tab("apps/ALL", "Apps", Icons.Rounded.Apps),
        Tab("clean", "Clean", Icons.Rounded.CleaningServices),
        Tab("walls", "Wallpapers", Icons.Rounded.Wallpaper),
    ) else listOf(
        Tab("welcome", "Connect", Icons.Rounded.Link),
        Tab("walls", "Wallpapers", Icons.Rounded.Wallpaper),
    )
    val showChrome = !route.startsWith("guide")

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            if (showChrome && route != "welcome") TopAppBar(title = {
                Text(when {
                    route == "home" -> "Android Clean"
                    route.startsWith("apps") -> "Apps"
                    route == "clean" -> "Clean"
                    route == "walls" -> "Wallpapers"
                    else -> "Android Clean"
                })
            })
        },
        bottomBar = {
            if (showChrome) NavigationBar {
                tabs.forEach { t ->
                    val selected = route == t.route || (t.route.startsWith("apps") && route.startsWith("apps"))
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nav.go(t.route) },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            NavHost(nav, startDestination = "welcome") {
                composable("welcome") {
                    WelcomeScreen(
                        onPick = { k -> vm.guide = k; nav.navigate("guide/${k.name}") },
                        onWallpapers = { nav.go("walls") },
                        vm = vm,
                    )
                }
                composable("guide/{kind}") { e ->
                    val kind = runCatching { GuideKind.valueOf(e.arguments?.getString("kind").orEmpty()) }.getOrDefault(GuideKind.PHONE)
                    GuideScreen(kind, vm, onBack = { nav.popBackStack() })
                }
                composable("home") {
                    HomeScreen(vm, openApps = { f -> nav.navigate("apps/${f.name}") }, openClean = { nav.go("clean") })
                }
                composable("apps/{filter}") { e ->
                    val f = runCatching { AppFilter.valueOf(e.arguments?.getString("filter").orEmpty()) }.getOrDefault(AppFilter.ALL)
                    AppsScreen(vm, f)
                }
                composable("clean") { CleanScreen(vm) }
                composable("walls") { WallpaperScreen(onMessage = show) }
            }
        }
    }
}

private fun NavHostController.go(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
