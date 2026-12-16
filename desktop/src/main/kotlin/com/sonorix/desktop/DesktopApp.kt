@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sonorix.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sonorix.androidx.data.YtMusicRepository
import com.sonorix.androidx.data.model.*
import com.sonorix.androidx.data.LikeState
import com.sonorix.androidx.data.settings.AudioQuality
import com.sonorix.androidx.data.innertube.StreamResolver
import com.sonorix.androidx.playback.EqualizerPreset
import com.sonorix.androidx.data.innertube.Innertube
import com.sonorix.androidx.data.lyrics.LyricLine
import com.sonorix.androidx.data.lyrics.LyricsRepository
import com.sonorix.androidx.data.lyrics.LyricsSource
import com.sonorix.androidx.ui.LocalPullToRefreshEnabled
import com.sonorix.androidx.ui.LyricsProviderState
import com.sonorix.androidx.ui.player.NowPlayingScreen
import com.sonorix.androidx.ui.player.PlayerPlatform
import com.sonorix.androidx.ui.player.RepeatModes
import com.sonorix.androidx.ui.screens.LibraryScreen
import com.sonorix.androidx.ui.screens.CompactTrackRow
import com.sonorix.androidx.ui.screens.ExploreScreen
import com.sonorix.androidx.ui.screens.HomeScreen
import com.sonorix.androidx.ui.screens.MoodGenrePlaylistsScreen
import com.sonorix.androidx.ui.screens.SearchScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val Accent = Color(0xFF3E8FD8)

private sealed interface Page {
    data object Home : Page
    data object Explore : Page
    data object Search : Page
    data object Library : Page
    data object Downloads : Page
    data object Settings : Page
    data class Mood(val genre: MoodGenre) : Page
    data class Detail(val title: String, val browseId: String) : Page
}

@Composable
fun DesktopApp(onExit: () -> Unit) {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    val player = remember { PlayerController(scope).also { PlayerPlatform.install(DesktopPlayerHost(it)) } }
    DisposableEffect(Unit) { onDispose { player.shutdown() } }

    var signedIn by remember { mutableStateOf(Innertube.cookie != null) }
    var accountName by remember { mutableStateOf<String?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    var showPlayer by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(signedIn) {
        accountName = if (signedIn) YtMusicRepository.account().getOrNull()?.name else null
    }
    LaunchedEffect(Unit) {
        DesktopMessages.message.collect { msg -> if (msg != null) { snackbar.showSnackbar(msg); DesktopMessages.message.value = null } }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, background = Color.Black, surface = Color(0xFF0E0E10),
            surfaceVariant = Color(0xFF1A1A1E), onBackground = Color.White, onSurface = Color.White,
        ),
    ) {
        CompositionLocalProvider(LocalPullToRefreshEnabled provides false) {
            var page by remember { mutableStateOf<Page>(Page.Home) }
            val history = remember { mutableStateListOf<Page>() }
            fun go(p: Page) { history.add(page); page = p; showPlayer = false }

            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    Row(Modifier.weight(1f)) {
                        Sidebar(
                            page = page,
                            onSelect = { history.clear(); page = it },
                            onBack = history.takeIf { it.isNotEmpty() }?.let { { page = history.removeAt(history.lastIndex) } },
                            accountName = accountName,
                            signedIn = signedIn,
                            onLogin = { showLogin = true },
                            onLogout = { Session.signOut(); LikeState.clear(); signedIn = false },
                        )
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            Content(page, player, scope, signedIn, { showLogin = true }, ::go)
                        }
                    }
                    PlayerBar(player, scope, onOpen = { if (player.current != null) showPlayer = true })
                }
                if (showPlayer && player.current != null) {
                    NowPlayingOverlay(player, scope, signedIn, accountName, ::go, onClose = { showPlayer = false })
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp))
                if (showLogin) {
                    LoginDialog(
                        onDismiss = { showLogin = false },
                        onConfirm = { Session.signIn(it); signedIn = true; showLogin = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var cookie by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Iniciar sesión en YouTube Music") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "1. Entra a music.youtube.com en tu navegador con tu cuenta.\n" +
                        "2. Pulsa F12 → pestaña Red (Network) y recarga la página.\n" +
                        "3. Abre cualquier petición a music.youtube.com y copia el valor de la cabecera Cookie.\n" +
                        "4. Pégalo aquí. Se guarda solo en este equipo.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(cookie, { cookie = it }, label = { Text("Cookie") }, modifier = Modifier.fillMaxWidth().height(140.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(cookie) }, enabled = cookie.length > 20) { Text("Entrar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Sidebar(
    page: Page, onSelect: (Page) -> Unit, onBack: (() -> Unit)?,
    accountName: String?, signedIn: Boolean, onLogin: () -> Unit, onLogout: () -> Unit,
) {
    Column(
        Modifier.width(220.dp).fillMaxHeight().background(Color(0xFF0A0A0C)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Sonorix", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(8.dp, 12.dp))
        if (onBack != null) {
            NavItem(Icons.Default.ArrowBack, "Atrás", false) { onBack() }
        }
        NavItem(Icons.Default.Home, "Inicio", page == Page.Home) { onSelect(Page.Home) }
        NavItem(Icons.Default.Explore, "Explorar", page == Page.Explore || page is Page.Mood) { onSelect(Page.Explore) }
        NavItem(Icons.Default.Search, "Buscar", page == Page.Search) { onSelect(Page.Search) }
        NavItem(Icons.Default.LibraryMusic, "Biblioteca", page == Page.Library) { onSelect(Page.Library) }
        NavItem(Icons.Default.Download, "Descargas", page == Page.Downloads) { onSelect(Page.Downloads) }
        NavItem(Icons.Default.Settings, "Ajustes", page == Page.Settings) { onSelect(Page.Settings) }
        Spacer(Modifier.weight(1f))
        if (signedIn) {
            Text(accountName ?: "Sesión iniciada", color = Color.LightGray, modifier = Modifier.padding(8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            NavItem(Icons.Default.Logout, "Cerrar sesión", false, onLogout)
        } else {
            NavItem(Icons.Default.Login, "Iniciar sesión", false, onLogin)
        }
    }
}

@Composable
private fun NavItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF1F2A36) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = if (selected) Accent else Color.LightGray)
        Text(label, color = if (selected) Color.White else Color.LightGray)
    }
}

private fun ShelfItem.asSong() = Song(
    videoId = videoId ?: "", title = title, artist = subtitle, thumbnailUrl = thumbnailUrl, isVideo = isVideo,
)

@Composable
private fun Content(
    page: Page, player: PlayerController, scope: CoroutineScope,
    signedIn: Boolean, onLogin: () -> Unit, go: (Page) -> Unit,
) {
    val onItem: (ShelfItem) -> Unit = { item ->
        when {
            item.videoId != null -> player.playSingle(item.asSong())
            item.browseId != null -> go(Page.Detail(item.title, item.browseId!!))
        }
    }
    val current by player.index.collectAsState()
    val queue by player.queue.collectAsState()
    val playing by player.playing.collectAsState()
    val currentSong = queue.getOrNull(current)

    when (page) {
        Page.Home -> HomePage(onItem, currentSong, playing)
        Page.Explore -> ExplorePage(onCategory = { go(Page.Mood(it)) })
        is Page.Mood -> MoodPage(page.genre, onItem)
        Page.Search -> SearchPage(player, currentSong, playing, go)
        Page.Library -> LibraryTab(signedIn, onLogin, onItem)
        Page.Downloads -> DownloadsPage(player)
        Page.Settings -> SettingsPage()
        is Page.Detail -> DetailPage(page, player)
    }
}

@Composable
private fun HomePage(onItem: (ShelfItem) -> Unit, currentSong: Song?, playing: Boolean) {
    var state by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        state = UiState.Loading
        state = YtMusicRepository.home().fold(
            onSuccess = { UiState.Success(it.shelves) },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    HomeScreen(
        state = state,
        listState = rememberLazyListState(),
        onItemClick = { item, _ -> onItem(item) },
        onRetry = { reload++ },
        refreshing = false,
        onRefresh = { reload++ },
        pullState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(16.dp),
        title = null,
        currentSong = currentSong,
        isPlaying = playing,
    )
}

@Composable
private fun ExplorePage(onCategory: (MoodGenre) -> Unit) {
    var state by remember { mutableStateOf<UiState<List<MoodGenreSection>>>(UiState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        state = UiState.Loading
        state = YtMusicRepository.moodAndGenres().fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    ExploreScreen(
        state = state, listState = rememberLazyListState(), onCategoryClick = onCategory,
        onRetry = { reload++ }, refreshing = false, onRefresh = { reload++ },
        pullState = rememberPullToRefreshState(), contentPadding = PaddingValues(16.dp), showTitle = false,
    )
}

@Composable
private fun MoodPage(genre: MoodGenre, onItem: (ShelfItem) -> Unit) {
    var state by remember(genre) { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(genre, reload) {
        state = UiState.Loading
        state = YtMusicRepository.moodGenreShelves(genre.browseId, genre.params).fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    MoodGenrePlaylistsScreen(
        title = genre.title, state = state, listState = rememberLazyListState(),
        onItemClick = onItem, onRetry = { reload++ }, contentPadding = PaddingValues(16.dp),
    )
}

@Composable
private fun SearchPage(player: PlayerController, currentSong: Song?, playing: Boolean, go: (Page) -> Unit) {
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var results by remember { mutableStateOf<UiState<List<SearchResult>>?>(null) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var focus by remember { mutableStateOf(true) }

    LaunchedEffect(submitted, filter) {
        if (submitted.isBlank()) return@LaunchedEffect
        results = UiState.Loading
        results = YtMusicRepository.search(submitted, filter).fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    LaunchedEffect(query) {
        suggestions = if (query.length < 2) emptyList()
        else YtMusicRepository.searchSuggestions(query).getOrDefault(emptyList())
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Buscar canciones, álbumes, artistas…") },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submitted = query }),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        )
        SearchScreen(
            query = query, onQueryChange = { query = it }, filter = filter, currentSong = currentSong,
            isPlaying = playing, onFilterChange = { filter = it }, results = results,
            loadingMore = false, onLoadMore = {}, listState = rememberLazyListState(),
            scrollResetTrigger = 0, focusRequested = focus, onFocusHandled = { focus = false },
            onSongClick = { songs, i -> player.play(songs, i) },
            onSongLongPress = { player.addToQueue(it) },
            onSongSwipe = { player.playNext(it) },
            onTopResultPlay = { player.playSingle(it) },
            onTopResultPlaylist = { player.playSingle(it) },
            onBrowseClick = { go(Page.Detail(it.title, it.browseId)) },
            history = emptyList(), suggestions = suggestions, typeaheadResults = emptyList(),
            onSubmit = { submitted = query }, onSuggestionClick = { query = it; submitted = it },
            onHistoryClick = {}, onHistoryRemove = {}, onHistoryClear = {},
            contentPadding = PaddingValues(horizontal = 16.dp), topPadding = 0.dp, showField = false,
        )
    }
}

@Composable
private fun DetailPage(page: Page.Detail, player: PlayerController) {
    var state by remember(page) { mutableStateOf<UiState<List<Song>>>(UiState.Loading) }
    LaunchedEffect(page) {
        state = YtMusicRepository.allSongs(page.browseId).fold(
            onSuccess = { UiState.Success(it) },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    val index by player.index.collectAsState()
    val queue by player.queue.collectAsState()
    val playing by player.playing.collectAsState()
    val currentId = queue.getOrNull(index)?.videoId

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(page.title, style = MaterialTheme.typography.headlineMedium)
        when (val s = state) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is UiState.Error -> Text(s.message, color = Color.Red)
            is UiState.Success -> {
                Button(onClick = { player.play(s.data, 0) }, modifier = Modifier.padding(vertical = 12.dp)) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Reproducir todo")
                }
                LazyColumn {
                    items(s.data.size) { i ->
                        val song = s.data[i]
                        CompactTrackRow(
                            title = song.title, subtitle = song.artist, thumbnailUrl = song.thumbnailUrl,
                            onClick = { player.play(s.data, i) }, onLongPress = { player.addToQueue(song) },
                            isCurrent = song.videoId == currentId, isPlaying = playing && song.videoId == currentId,
                            isVideo = song.isVideo,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBar(player: PlayerController, scope: CoroutineScope, onOpen: () -> Unit) {
    var showEq by remember { mutableStateOf(false) }
    val activeDownloads by Downloads.active.collectAsState()
    val index by player.index.collectAsState()
    val queue by player.queue.collectAsState()
    val playing by player.playing.collectAsState()
    val loading by player.loading.collectAsState()
    val pos by player.positionMs.collectAsState()
    val dur by player.durationMs.collectAsState()
    val vol by player.volume.collectAsState()
    val error by player.error.collectAsState()
    val shuffle by player.shuffle.collectAsState()
    val repeat by player.repeatAll.collectAsState()
    val song = queue.getOrNull(index)
    if (showEq) EqualizerDialog(player) { showEq = false }

    Surface(color = Color(0xFF111114), modifier = Modifier.fillMaxWidth().height(88.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (song != null) {
                    AsyncImage(
                        model = song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Column {
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(error ?: song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (error != null) Color(0xFFFF6B6B) else Color.Gray,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Column(Modifier.weight(1.6f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = player::toggleShuffle) {
                        Icon(Icons.Default.Shuffle, null, tint = if (shuffle) Accent else Color.Gray)
                    }
                    IconButton(onClick = player::previous) { Icon(Icons.Default.SkipPrevious, null) }
                    IconButton(onClick = player::toggle) {
                        if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(32.dp))
                    }
                    IconButton(onClick = player::next) { Icon(Icons.Default.SkipNext, null) }
                    IconButton(onClick = player::toggleRepeat) {
                        Icon(Icons.Default.Repeat, null, tint = if (repeat) Accent else Color.Gray)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt(pos), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Slider(
                        value = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f,
                        onValueChange = { drag = it },
                        onValueChangeFinished = { drag?.let { player.seek((it * dur).toLong()) }; drag = null },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text(fmt(dur), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showEq = true }) { Icon(Icons.Default.Tune, "Ecualizador", tint = Color.Gray) }
                IconButton(
                    enabled = song != null && song.videoId !in activeDownloads,
                    onClick = {
                        song?.let { s ->
                            DesktopMessages.message.value = "Descargando ${s.title}…"
                            scope.launch {
                                Downloads.download(s).fold(
                                    onSuccess = { DesktopMessages.message.value = "Guardada en ${it.parent}" },
                                    onFailure = { DesktopMessages.message.value = "No se pudo descargar: ${it.message}" },
                                )
                            }
                        }
                    },
                ) {
                    if (song != null && song.videoId in activeDownloads) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Download, "Descargar", tint = Color.Gray)
                }
                Icon(Icons.Default.VolumeUp, null, tint = Color.Gray)
                Slider(value = vol, onValueChange = player::setVolume, modifier = Modifier.width(140.dp))
            }
        }
    }
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun LibraryTab(signedIn: Boolean, onSignIn: () -> Unit, onItem: (ShelfItem) -> Unit) {
    var state by remember { mutableStateOf<UiState<LibraryPage>>(UiState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(signedIn, reload) {
        if (!signedIn) return@LaunchedEffect
        state = UiState.Loading
        state = YtMusicRepository.library().fold(
            onSuccess = { page ->
                LikeState.seedLiked(page.likedSongs.map { it.videoId }.toSet())
                UiState.Success(page)
            },
            onFailure = { UiState.Error(it.message ?: "Error") },
        )
    }
    LibraryScreen(
        signedIn = signedIn, state = state, listState = rememberLazyListState(),
        onShelfItemClick = onItem, onShelfItemLongPress = {}, onNewPlaylist = {},
        onShowAll = {}, replay = {}, onSignIn = onSignIn, onRetry = { reload++ },
        refreshing = false, onRefresh = { reload++ }, pullState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(16.dp), links = emptyList(), deviceItems = emptyList(), showTitle = false,
    )
}

@Composable
private fun NowPlayingOverlay(
    player: PlayerController, scope: CoroutineScope, signedIn: Boolean, accountName: String?,
    go: (Page) -> Unit, onClose: () -> Unit,
) {
    val queue by player.queue.collectAsState()
    val index by player.index.collectAsState()
    val playing by player.playing.collectAsState()
    val loading by player.loading.collectAsState()
    val dur by player.durationMs.collectAsState()
    val shuffle by player.shuffle.collectAsState()
    val repeat by player.repeatAll.collectAsState()
    val autoplay by player.autoplay.collectAsState()
    val likes by LikeState.overrides.collectAsState()
    val song = queue.getOrNull(index) ?: return

    var lyrics by remember(song.videoId) { mutableStateOf<List<LyricLine>?>(null) }
    var lyricsSource by remember(song.videoId) { mutableStateOf<LyricsSource?>(null) }
    var unavailable by remember(song.videoId) { mutableStateOf(false) }
    val providerStates = remember(song.videoId) { mutableStateMapOf<LyricsSource, LyricsProviderState>() }

    suspend fun fetch(only: LyricsSource?) {
        unavailable = false
        val sources = only?.let { setOf(it) } ?: LyricsSource.offered.toSet()
        val result = LyricsRepository.lyrics(
            videoId = song.videoId, title = song.title, artist = song.artist,
            durationMs = dur, album = song.albumName,
            sources = sources, order = only?.let { listOf(it) } ?: LyricsSource.offered,
            onSourceStarted = { providerStates[it] = LyricsProviderState.FETCHING },
            onSourceResult = { s, r -> providerStates[s] = if (r != null) LyricsProviderState.FOUND else LyricsProviderState.NOT_FOUND },
        )
        if (result != null) { lyrics = result.lines; lyricsSource = result.source } else unavailable = true
    }
    LaunchedEffect(song.videoId) { runCatching { fetch(null) }.onFailure { unavailable = true } }
    var reselect by remember { mutableStateOf<LyricsSource?>(null) }
    LaunchedEffect(reselect) { reselect?.let { runCatching { fetch(it) }; reselect = null } }

    var offsetOpen by remember { mutableStateOf(false) }
    val status = likes[song.videoId] ?: LikeStatus.INDIFFERENT

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        NowPlayingScreen(
            song = song, isPlaying = playing, isLoading = loading,
            position = player.position, durationMs = dur,
            audioVersionSwitching = false, qualityUpgraded = false,
            queue = queue, queueIndex = index,
            hasPrevious = index > 0, hasNext = index < queue.lastIndex || repeat,
            repeatMode = if (repeat) RepeatModes.ALL else RepeatModes.OFF,
            shuffleEnabled = shuffle, autoplayEnabled = autoplay,
            signedIn = signedIn, accountName = accountName, likeStatus = status,
            onToggleLike = {
                val next = if (status == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE
                if (!signedIn) DesktopMessages.message.value = "Inicia sesión para guardar Me gusta"
                else {
                    LikeState.set(song.videoId, next)
                    scope.launch { YtMusicRepository.rate(song.videoId, next) }
                }
            },
            onPlayPause = player::toggle, onNext = player::next, onPrevious = player::previous,
            previousRestarts = { player.positionMs.value > 3000 },
            currentPlaybackSong = { player.current },
            onBlockedControl = {},
            onSeek = player::seek,
            onSeekFraction = { f -> player.seek((f * dur).toLong()) },
            onToggleShuffle = player::toggleShuffle, onCycleRepeat = player::toggleRepeat,
            onToggleAutoplay = player::toggleAutoplay,
            onJumpTo = player::jumpTo, onRemoveFromQueue = player::removeAt,
            onMoveInQueue = player::move, onClearQueue = player::clearUpcoming,
            onOpenMenu = {},
            onOpenAlbum = { id -> go(Page.Detail(song.albumName ?: "Álbum", id)) },
            onOpenArtist = { id, name -> if (id != null) go(Page.Detail(name, id)) },
            onOpenPlaybackSource = {},
            onListenTogether = { DesktopMessages.message.value = "Listen Together aún no está disponible en Windows" },
            lyrics = lyrics, lyricsSource = lyricsSource, lyricsProviderStates = providerStates,
            onSelectLyricsProvider = { reselect = it }, lyricsUnavailable = unavailable,
            lyricsOffsetOpen = offsetOpen, onDismissLyricsOffset = { offsetOpen = false },
            windowWidth = maxWidth, windowHeight = maxHeight,
        )
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, "Cerrar", tint = Color.White)
        }
    }
}

@Composable
private fun EqualizerDialog(player: PlayerController, onDismiss: () -> Unit) {
    val bands by player.eq.collectAsState()
    val labels = listOf("60", "150", "400", "1k", "2.4k", "6k", "15k")
    var draft by remember { mutableStateOf(bands) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ecualizador") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { menu = true }) { Text(EqualizerPreset.matching(draft).name.replace('_', ' ')) }
                    DropdownMenu(menu, { menu = false }) {
                        EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name.replace('_', ' ')) }, onClick = { draft = p.bands; menu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.forEachIndexed { i, g ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%+.0f".format(g), style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = g, onValueChange = { v -> draft = draft.toMutableList().also { it[i] = v } },
                                valueRange = -12f..12f, modifier = Modifier.width(120.dp),
                            )
                            Text(labels.getOrElse(i) { "" }, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { player.setEq(draft); onDismiss() }) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun DownloadsPage(player: PlayerController) {
    val files by Downloads.files.collectAsState()
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("Descargas", style = MaterialTheme.typography.headlineMedium)
        Text(Downloads.dir.absolutePath, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        if (files.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Aún no hay descargas. Usa el botón ↓ del reproductor.", color = Color.Gray) }
        } else {
            val songs = files.map { f ->
                val parts = f.nameWithoutExtension.split(" - ", limit = 2)
                Song(videoId = "local:" + f.absolutePath, title = parts.getOrElse(1) { f.nameWithoutExtension },
                    artist = parts.first(), thumbnailUrl = null)
            }
            LazyColumn {
                items(songs.size) { i ->
                    Row(Modifier.fillMaxWidth().clickable { player.play(songs, i) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(songs[i].title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(songs[i].artist, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { Downloads.delete(files[i]) }) { Icon(Icons.Default.Delete, "Borrar", tint = Color.Gray) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage() {
    var quality by remember { mutableStateOf(AudioQuality.entries.last()) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ajustes", style = MaterialTheme.typography.headlineMedium)
        Text("Calidad de audio", style = MaterialTheme.typography.titleMedium)
        AudioQuality.entries.forEach { q ->
            Row(Modifier.fillMaxWidth().clickable {
                quality = q
                StreamResolver.maxKbps = { q.maxKbps }
                Downloads.maxKbps = q.maxKbps
                StreamResolver.forgetResolved()
            }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = quality == q, onClick = null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(q.label)
                    Text(q.detail, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("Datos: ${appDataDir().absolutePath}", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
    }
}
