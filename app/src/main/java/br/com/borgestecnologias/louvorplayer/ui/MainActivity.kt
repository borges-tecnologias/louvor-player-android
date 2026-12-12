package br.com.borgestecnologias.louvorplayer.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import br.com.borgestecnologias.louvorplayer.ui.screens.*
import br.com.borgestecnologias.louvorplayer.ui.theme.LouvorTheme
import br.com.borgestecnologias.louvorplayer.ui.theme.APP_THEMES
import br.com.borgestecnologias.louvorplayer.ui.theme.accentFor
import androidx.compose.runtime.getValue
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by vm.theme.collectAsState()
            val now by vm.player.state.collectAsState()
            val lib by vm.library.collectAsState()
            val hue = APP_THEMES.firstOrNull { it.first == theme }?.third
            val accent = when {
                hue != null -> accentFor(hue)
                theme == "auto" -> now.trackId?.let { id -> lib?.tracks?.firstOrNull { it.id == id } }
                    ?.let { br.com.borgestecnologias.louvorplayer.share.palette(it).h1 }?.let { accentFor(it) } ?: accentFor(262f)
                else -> accentFor(262f)
            }
            LouvorTheme(accent) { Surface(Modifier.fillMaxSize()) { Root(vm) } }
        }
    }
}

private enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("Início", Icons.Rounded.Home),
    SEARCH("Buscar", Icons.Rounded.Search),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic),
    PRAYER("Oração", Icons.Rounded.SelfImprovement),
    OPTIONS("Opções", Icons.Rounded.Settings),
}

@Composable
private fun Root(vm: AppViewModel) {
    when (vm.stage.collectAsState().value) {
        Stage.SERVER -> ServerScreen(vm)
        Stage.LOGIN -> LoginScreen(vm)
        Stage.MAIN -> MainScreen(vm)
    }
}

@Composable
private fun MainScreen(vm: AppViewModel) {
    // Android 13+: permissão para mostrar os controles de mídia na notificação.
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var full by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
    val snack = remember { SnackbarHostState() }
    val msg by vm.message.collectAsState()
    val err by vm.error.collectAsState()
    LaunchedEffect(msg) { msg?.let { snack.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(err) { err?.let { snack.showSnackbar(it); vm.error.value = null } }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column {
                    MiniPlayer(vm) { full = true }
                    NavigationBar(containerColor = Surface1) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(selected = tab == t, onClick = { tab = t }, icon = { Icon(t.icon, null) }, label = { Text(t.label) })
                        }
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).consumeWindowInsets(pad)) {
                when (tab) {
                    Tab.HOME -> HomeScreen(vm) { key -> tab = when (key) { "library" -> Tab.LIBRARY; "prayer" -> Tab.PRAYER; else -> Tab.HOME } }
                    Tab.SEARCH -> SearchScreen(vm)
                    Tab.LIBRARY -> LibraryScreen(vm)
                    Tab.PRAYER -> PrayerScreen(vm)
                    Tab.OPTIONS -> OptionsScreen(vm)
                }
            }
        }
        AnimatedVisibility(full, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            BackHandler { full = false }
            Surface(Modifier.fillMaxSize()) { FullPlayer(vm) { full = false } }
        }
        val edit by vm.editFor.collectAsState()
        edit?.let { t -> Surface(Modifier.fillMaxSize()) { EditTrackScreen(vm, t) { vm.editFor.value = null } } }
        val worship by vm.worshipFor.collectAsState()
        worship?.let { _ -> WorshipScreen(vm) { vm.worshipFor.value = null } }
        val share by vm.shareFor.collectAsState()
        share?.let { t -> Surface(Modifier.fillMaxSize()) { br.com.borgestecnologias.louvorplayer.share.ShareCardScreen(vm, t) { vm.shareFor.value = null } } }
    }
}
