package com.sonodial.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.lifecycleScope
import java.util.Locale
import kotlin.math.pow
import kotlinx.coroutines.launch

private val AUDIO_PERMISSION =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

private val NAV = 56.dp
private val MINI = 56.dp
private val GAP = 8.dp

class MainActivity : ComponentActivity() {
    /** The language picked in the settings of the app wins over the one of the phone. */
    override fun attachBaseContext(base: Context) {
        Store.init(base)
        val code = Store.language
        if (code.isEmpty()) return super.attachBaseContext(base)
        val c = Configuration(base.resources.configuration)
        c.setLocale(Locale.forLanguageTag(code))
        super.attachBaseContext(base.createConfigurationContext(c))
    }

    override fun onResume() {
        super.onResume()
        // Back from the page of Last.fm where the app is allowed.
        if (Store.lastFm.token.isNotEmpty()) lifecycleScope.launch { LastFm.finish() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        super.onCreate(savedInstanceState)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        setContent {
            // Tablets show the same design, moderately bigger (same formula as the web app).
            val width = LocalConfiguration.current.smallestScreenWidthDp
            val scale = if (width > 420) (width / 390f).pow(.4f) else 1f
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density * scale, d.fontScale.coerceAtMost(1.15f))) {
                Box(Modifier.fillMaxSize().background(Background)) { Sonodial() }
            }
        }
    }
}

@Composable
private fun Sonodial(vm: PlayerViewModel = viewModel()) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    // Coming back from the phone's settings counts too.
    LifecycleResumeEffect(Unit) {
        allowed = granted()
        onPauseOrDispose { }
    }
    LaunchedEffect(allowed) { if (allowed) vm.startLibrary() }
    if (allowed) Main(vm) else AskPermission { allowed = it }
}

@Composable
private fun AskPermission(onResult: (Boolean) -> Unit) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val ok = it[AUDIO_PERMISSION] == true
        refused = !ok
        onResult(ok)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.noteFull, Color.White, size = 72.dp)
        Spacer(Modifier.height(24.dp))
        Label(stringResource(R.string.allow_title), size = 22.sp, weight = FontWeight.SemiBold, lines = 3, align = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Label(stringResource(R.string.allow_body), size = 16.sp, color = Soft, lines = 6, align = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.clip(Corner).background(Color.White).tap {
                if (refused) context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
                else ask.launch(
                    if (Build.VERSION.SDK_INT >= 33) arrayOf(AUDIO_PERMISSION, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(AUDIO_PERMISSION)
                )
            }.height(48.dp).padding(horizontal = 28.dp), Alignment.Center
        ) { Label(stringResource(if (refused) R.string.open_settings else R.string.allow), weight = FontWeight.SemiBold, color = Color.Black) }
    }
}

@Composable
private fun Main(vm: PlayerViewModel) {
    val nav = vm.nav
    val scope = rememberCoroutineScope()
    val track = vm.current
    val accent = vm.cover?.takeIf { track != null }?.let { Color(it.accent) } ?: Color.White
    val bars = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = PaddingValues(bottom = bars + NAV + (if (track != null) MINI + GAP * 2 else GAP) + 8.dp)

    // 0 = mini player, 1 = full player. Both are one piece: the mini rides on the top edge of the panel.
    val sheet = remember { Animatable(if (nav.overlay != Overlay.NONE) 1f else 0f) }
    val open by remember { derivedStateOf { sheet.value > .001f } }
    val full by remember { derivedStateOf { sheet.value >= 1f } }
    fun move(to: Float) = scope.launch { sheet.animateTo(to, tween(360, easing = EASE)) }
    LaunchedEffect(nav.closePlayer) {
        if (nav.closePlayer) {
            nav.closePlayer = false
            move(0f)
        }
    }

    BackHandler(!open && (nav.stack.isNotEmpty() || nav.tab != Tab.HOME)) { nav.back() }
    BackHandler(open) { move(0f) }

    val catalog = vm.catalog
    val ui = remember(catalog, accent, track?.key, vm.playing, bottom) {
        catalog?.let { Ui(vm, it, accent, NowPlaying(track?.key, vm.playing, accent), bottom) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val travel = with(LocalDensity.current) { (maxHeight - bars - NAV - GAP - MINI).toPx() }
        val drag = Modifier.draggable(
            rememberDraggableState { d -> scope.launch { sheet.snapTo((sheet.value - d / travel).coerceIn(0f, 1f)) } },
            Orientation.Vertical,
            onDragStopped = { v ->
                move(if (v < -900) 1f else if (v > 900) 0f else if (sheet.value > .5f) 1f else 0f)
            }
        )

        if (ui != null) Pages(ui)

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Background).padding(bottom = bars).height(NAV),
            Arrangement.SpaceAround, Alignment.CenterVertically
        ) {
            Tab.entries.forEach { t ->
                val on = t == nav.tab
                Column(
                    Modifier.weight(1f).tap { nav.go(t) }.height(NAV),
                    Arrangement.Center, Alignment.CenterHorizontally
                ) {
                    Icon(t.icon, if (on) accent else Soft, size = 25.dp)
                    Label(stringResource(t.title), size = 11.sp, weight = FontWeight.Medium, color = if (on) accent else Soft)
                }
            }
        }

        if (track != null) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val p = sheet.value
                    // Kept ready below the screen, so it opens at once with its colours in place.
                    translationY = if (p <= .001f) size.height * 1.1f else travel * (1 - p)
                    alpha = (p * 2.5f).coerceAtMost(1f)
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                    clip = p < 1f
                }.then(drag).tap { }
            ) { FullPlayer(vm, track, open) }

            if (!full) Box(
                Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = bars + NAV + GAP).graphicsLayer {
                    translationY = -travel * sheet.value
                    alpha = (1 - sheet.value * 3f).coerceIn(0f, 1f)
                }.then(drag)
            ) { MiniPlayer(vm, track) { move(1f) } }

            Overlays(vm, track)
        }

        if (ui != null) {
            nav.draft?.let { d -> key(d) { SmartEditor(ui, d) } }
            nav.story?.let { s -> key(s) { StoryScreen(vm, s) } }
            Sheets(ui)
        }
    }
}

/** Shows the page on top and remembers how far the ones below were scrolled. */
@Composable
private fun Pages(ui: Ui) {
    val nav = ui.nav
    val holder = rememberSaveableStateHolder()
    val keys = listOf(nav.tab.name) + nav.stack.mapIndexed { i, s -> "${nav.tab}/$i/$s" }
    val before = remember { ArrayList<String>() }
    LaunchedEffect(keys) {
        before.filter { it !in keys && '/' in it }.forEach(holder::removeState)
        before.clear()
        before.addAll(keys)
    }
    holder.SaveableStateProvider(keys.last()) {
        when (val s = nav.stack.lastOrNull()) {
            null -> when (nav.tab) {
                Tab.HOME -> HomeScreen(ui)
                Tab.SEARCH -> SearchScreen(ui)
                Tab.STATIONS -> StationsScreen(ui)
                Tab.LIBRARY -> LibraryScreen(ui)
            }
            is Screen.Songs -> SongsScreen(ui, s.list)
            is Screen.Albums -> AlbumsScreen(ui, s.singles)
            Screen.Artists -> ArtistsScreen(ui)
            Screen.Genres -> GenresScreen(ui)
            Screen.Playlists -> PlaylistsScreen(ui)
            is Screen.AlbumPage -> AlbumPage(ui, s.id)
            is Screen.ArtistPage -> ArtistPage(ui, s.name)
            is Screen.GenrePage -> GenrePage(ui, s.name)
            is Screen.QualityPage -> QualityPage(ui, s.quality)
            is Screen.BpmPage -> BpmPage(ui, s.bpm)
            is Screen.PlaylistPage -> PlaylistPage(ui, s.id)
            is Screen.SmartPage -> SmartPage(ui, s.id)
            Screen.SettingsPage -> SettingsScreen(ui)
            Screen.Duplicates -> DuplicatesScreen(ui)
            Screen.Downloads -> DownloadsScreen(ui)
        }
    }
}
