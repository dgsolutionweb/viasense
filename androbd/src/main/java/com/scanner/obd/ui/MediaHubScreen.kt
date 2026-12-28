package com.scanner.obd.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class MediaSource(val label: String, val icon: ImageVector, val url: String? = null, val appPackage: String? = null) {
    MUSIC("Músicas", Icons.Outlined.LibraryMusic),
    VIDEOS("Vídeos", Icons.Outlined.OndemandVideo),
    YOUTUBE("YouTube", Icons.Outlined.SmartDisplay, "https://m.youtube.com", "com.google.android.youtube"),
    YT_MUSIC("YT Music", Icons.Outlined.MusicNote, "https://music.youtube.com", "com.google.android.apps.youtube.music"),
    SPOTIFY("Spotify", Icons.Outlined.GraphicEq, "https://open.spotify.com", "com.spotify.music"),
    PHONE_APP("Outro app", Icons.Outlined.PhoneAndroid),
}

/** Above this GPS speed the picture is covered and only the sound goes on. */
const val VIDEO_MAX_SPEED_KMH = 8

@Composable
fun MediaHubScreen(
    state: CockpitUiState,
    hub: PlayerHub,
    web: WebTabs,
    source: MediaSource,
    onSelectSource: (MediaSource) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenMusicApp: (String, String) -> Unit,
    onAuthorizeMedia: () -> Unit,
) {
    val c = CockpitTokens.colors
    val moving = (state.shownSpeed() ?: 0) > VIDEO_MAX_SPEED_KMH
    val content: @Composable () -> Unit = {
        when (source) {
            MediaSource.MUSIC -> MusicLibrary(hub)
            MediaSource.VIDEOS -> VideoLibrary(moving = moving, onStartVideo = { hub.pause() })
            MediaSource.PHONE_APP -> ExternalPlayer(
                state = state,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onOpenMusicApp = onOpenMusicApp,
                onAuthorizeMedia = onAuthorizeMedia,
            )
            else -> StreamingSource(
                state = state,
                hub = hub,
                web = web,
                source = source,
                moving = moving,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onOpenMusicApp = onOpenMusicApp,
                onAuthorizeMedia = onAuthorizeMedia,
            )
        }
    }
    if (LocalAppLook.current == AppLook.ELECTRIC) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
            EvTabs(MediaSource.entries.map { it to it.label }, source, Modifier.horizontalScroll(rememberScrollState()), onSelect = onSelectSource)
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) { content() }
        }
        return
    }
    Row(modifier = Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier.width(112.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MediaSource.entries.forEach { item ->
                val selected = item == source
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pressable { onSelectSource(item) }
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) c.accentSoft else c.surface)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(item.icon, null, tint = if (selected) c.accent else c.textSecondary, modifier = Modifier.size(20.dp))
                    Text(
                        item.label,
                        color = if (selected) c.textPrimary else c.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) { content() }
    }
}

/** A streaming service: its site inside this app, or the installed app with the user's account. */
@Composable
private fun StreamingSource(
    state: CockpitUiState,
    hub: PlayerHub,
    web: WebTabs,
    source: MediaSource,
    moving: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenMusicApp: (String, String) -> Unit,
    onAuthorizeMedia: () -> Unit,
) {
    val context = LocalContext.current
    val installed = remember(source) {
        source.appPackage?.let { context.packageManager.getLaunchIntentForPackage(it) } != null
    }
    val prefs = remember { context.getSharedPreferences("multimedia_home", Context.MODE_PRIVATE) }
    // videos are watched here; the music services are mostly wanted with the user's library
    var inside by remember(source) {
        mutableStateOf(prefs.getBoolean("inside_${source.name}", source == MediaSource.YOUTUBE))
    }
    fun choose(value: Boolean) {
        inside = value
        prefs.edit().putBoolean("inside_${source.name}", value).apply()
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (installed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TopPillButton(label = "Aqui dentro (sem login do celular)", active = inside) { choose(true) }
                TopPillButton(label = "Minha conta (app ${source.label})", active = !inside) { choose(false) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
            if (inside || !installed) {
                LaunchedEffect(source) { hub.pause() }
                WebTab(web, source.url.orEmpty(), Modifier.fillMaxSize())
                if (moving && source == MediaSource.YOUTUBE) DrivingCover(Modifier.fillMaxSize())
            } else {
                AccountApp(
                    state = state,
                    source = source,
                    onOpen = { onOpenMusicApp(source.appPackage.orEmpty(), source.label) },
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onAuthorizeMedia = onAuthorizeMedia,
                )
            }
        }
    }
}

/** The installed app, where the user is already signed in, with its playback controlled from here. */
@Composable
private fun AccountApp(
    state: CockpitUiState,
    source: MediaSource,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onAuthorizeMedia: () -> Unit,
) {
    val c = CockpitTokens.colors
    val isThisApp = state.media.isRealSession && state.media.appPackage == source.appPackage
    CockpitCard(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            val art = state.media.albumArt
            if (isThisApp && art != null) {
                Image(
                    art.asImageBitmap(),
                    "Capa",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(16.dp)),
                )
            } else {
                Icon(source.icon, null, tint = c.accent, modifier = Modifier.size(56.dp))
            }
            Text(
                if (isThisApp) state.media.title else "${source.label} com a sua conta",
                color = c.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    isThisApp -> state.media.source
                    !state.hasMediaAccess -> "Autorize o acesso a notificações para ver a música e a capa aqui"
                    else -> "Abra o app, escolha o que ouvir e volte: os controles aparecem aqui"
                },
                color = c.textSecondary,
                fontSize = 13.sp,
                maxLines = 2,
            )
            if (isThisApp) TransportRow(state.media.isPlaying, onPrevious, onPlayPause, onNext)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpen) { Text("Abrir ${source.label}") }
                if (!state.hasMediaAccess) Button(onClick = onAuthorizeMedia) { Text("Autorizar") }
            }
        }
    }
}

@Composable
fun DrivingCover(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(Color.Black).clickable(enabled = false) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.VideocamOff, null, tint = Color.White, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(10.dp))
        Text("Vídeo oculto com o carro em movimento", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("O áudio continua. A imagem volta quando você parar.", color = Color(0xFF9AA6B5), fontSize = 12.sp)
    }
}

@Composable
private fun PermissionGate(permission: String, explanation: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember(permission) { mutableStateOf(MediaLibrary.has(context, permission)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) {
        content()
    } else {
        val c = CockpitTokens.colors
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(explanation, color = c.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Button(onClick = { ask.launch(permission) }) { Text("Permitir acesso") }
        }
    }
}

@Composable
fun Artwork(uri: Uri?, modifier: Modifier = Modifier, fallback: ImageVector = Icons.Outlined.MusicNote) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri) {
        value = uri?.let { withContext(Dispatchers.IO) { MediaLibrary.thumbnail(context, it, 512) } }
    }
    Box(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(c.surfaceElevated), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(fallback, null, tint = c.accent, modifier = Modifier.fillMaxSize(0.45f))
        }
    }
}

@Composable
private fun MusicLibrary(hub: PlayerHub) = PermissionGate(
    MediaLibrary.audioPermission,
    "Para tocar as músicas guardadas no celular,\no app precisa ler os arquivos de áudio.",
) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val songs by produceState<List<LocalMedia>?>(null) {
        value = withContext(Dispatchers.IO) { MediaLibrary.songs(context) }
    }
    val playback = hub.playback
    LaunchedEffect(playback.isPlaying) {
        while (playback.isPlaying) {
            delay(500)
            hub.refresh()
        }
    }
    val start = {
        val list = songs
        if (!playback.hasTrack && !list.isNullOrEmpty()) hub.play(list, 0) else hub.toggle()
    }
    val electric = LocalAppLook.current == AppLook.ELECTRIC
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (electric) 30.dp else 10.dp)) {
        if (electric) ElectricPlayer(playback, hub, start, Modifier.weight(1f)) else CockpitCard(modifier = Modifier.weight(0.44f).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Artwork(playback.uri, Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true))
                Text(
                    playback.title.ifBlank { "Nada tocando" },
                    color = c.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(playback.artist, color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SeekBar(playback, hub)
                TransportRow(
                    playing = playback.isPlaying,
                    onPrevious = hub::previous,
                    onToggle = start,
                    onNext = hub::next,
                    shuffle = playback.shuffle,
                    onShuffle = hub::toggleShuffle,
                )
            }
        }

        val list = songs
        Box(modifier = Modifier.weight(if (electric) 1f else 0.56f).fillMaxHeight()) {
            when {
                list == null -> CenterNote("Lendo músicas...")
                list.isEmpty() -> CenterNote("Nenhuma música no aparelho.\nUse YouTube, YT Music ou Spotify ${if (electric) "acima" else "ao lado"}.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(if (electric) 0.dp else 6.dp)) {
                    itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
                        val current = playback.uri == track.uri
                        if (electric) {
                            TrackLine(track, current) { hub.play(list, index) }
                            return@itemsIndexed
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .pressable { hub.play(list, index) }
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (current) c.accentSoft else c.surface)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Artwork(track.uri, Modifier.size(42.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = c.textPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatSeconds((track.durationMs / 1000).toInt()), color = c.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

/** The song in large type, with bare controls big enough to hit without looking twice. */
@Composable
private fun ElectricPlayer(playback: LocalPlayback, hub: PlayerHub, onToggle: () -> Unit, modifier: Modifier) {
    val c = CockpitTokens.colors
    Column(modifier.fillMaxHeight().padding(start = 16.dp, bottom = 12.dp)) {
        Text(
            playback.title.ifBlank { "Nada tocando" },
            color = c.textPrimary, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(playback.artist, color = c.textSecondary, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.weight(1f))
        SeekBar(playback, hub)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundControl(Icons.Rounded.Shuffle, "Aleatório", 52, Color.Transparent, if (playback.shuffle) c.accent else c.textSecondary, hub::toggleShuffle)
            TransportRow(playback.isPlaying, hub::previous, onToggle, hub::next)
            Spacer(Modifier.size(52.dp))
        }
    }
}

@Composable
private fun TrackLine(track: LocalMedia, current: Boolean, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Row(
        Modifier.fillMaxWidth().height(63.dp).pressable(onClick = onClick)
            .clip(RoundedCornerShape(10.dp)).background(if (current) c.surface else Color.Transparent)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(track.title, color = if (current) c.accent else c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatSeconds((track.durationMs / 1000).toInt()), color = c.textSecondary, fontSize = 15.sp)
    }
}

@Composable
private fun SeekBar(playback: LocalPlayback, hub: PlayerHub) {
    val c = CockpitTokens.colors
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = if (playback.durationMs > 0) playback.positionMs.toFloat() / playback.durationMs else 0f
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(formatSeconds((playback.positionMs / 1000).toInt()), color = c.textSecondary, fontSize = 11.sp)
        Slider(
            value = (dragging ?: fraction).coerceIn(0f, 1f),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let(hub::seekTo)
                dragging = null
            },
            enabled = playback.hasTrack,
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(formatSeconds((playback.durationMs / 1000).toInt()), color = c.textSecondary, fontSize = 11.sp)
    }
}

@Composable
fun TransportRow(
    playing: Boolean,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    shuffle: Boolean = false,
    onShuffle: (() -> Unit)? = null,
) {
    val c = CockpitTokens.colors
    if (LocalAppLook.current == AppLook.ELECTRIC && onShuffle == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            EvIconButton(Icons.Rounded.SkipPrevious, "Anterior", Modifier.size(60.dp), 46.dp, onPrevious)
            EvIconButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pausar" else "Tocar", Modifier.size(76.dp), 72.dp, onToggle)
            EvIconButton(Icons.Rounded.SkipNext, "Próxima", Modifier.size(60.dp), 46.dp, onNext)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        RoundControl(Icons.Outlined.SkipPrevious, "Anterior", 48, c.surfaceElevated, c.textPrimary, onPrevious)
        RoundControl(
            if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            if (playing) "Pausar" else "Tocar",
            60,
            c.accent,
            c.onAccent,
            onToggle,
        )
        RoundControl(Icons.Outlined.SkipNext, "Próxima", 48, c.surfaceElevated, c.textPrimary, onNext)
        if (onShuffle != null) {
            RoundControl(
                Icons.Outlined.Shuffle,
                "Aleatório",
                40,
                if (shuffle) c.accentSoft else Color.Transparent,
                if (shuffle) c.accent else c.textSecondary,
                onShuffle,
            )
        }
    }
}

@Composable
fun RoundControl(icon: ImageVector, label: String, size: Int, background: Color, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(size.dp).pressable(onClick = onClick).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@Composable
private fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = CockpitTokens.colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun VideoLibrary(moving: Boolean, onStartVideo: () -> Unit) = PermissionGate(
    MediaLibrary.videoPermission,
    "Para assistir aos vídeos guardados no celular,\no app precisa ler os arquivos de vídeo.",
) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val videos by produceState<List<LocalMedia>?>(null) {
        value = withContext(Dispatchers.IO) { MediaLibrary.videos(context) }
    }
    var playing by rememberSaveable { mutableStateOf<String?>(null) }
    val current = playing
    if (current != null) {
        VideoPlayer(Uri.parse(current), moving = moving, onClose = { playing = null })
    } else {
        val list = videos
        when {
            list == null -> CenterNote("Lendo vídeos...")
            list.isEmpty() -> CenterNote("Nenhum vídeo no aparelho.\nUse o YouTube ${if (LocalAppLook.current == AppLook.ELECTRIC) "acima" else "ao lado"}.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(180.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { video ->
                    Column(
                        modifier = Modifier.pressable {
                            onStartVideo()
                            playing = video.uri.toString()
                        },
                    ) {
                        Artwork(video.uri, Modifier.fillMaxWidth().aspectRatio(16f / 9f), Icons.Outlined.OndemandVideo)
                        Text(video.title, color = c.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayer(uri: Uri, moving: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
        AndroidView(factory = { PlayerView(it).apply { this.player = player } }, modifier = Modifier.fillMaxSize())
        if (moving) DrivingCover(Modifier.fillMaxSize())
        Text(
            "Fechar",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .pressable(onClick = onClose)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** Remote control for whatever another app is playing. */
@Composable
private fun ExternalPlayer(
    state: CockpitUiState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenMusicApp: (String, String) -> Unit,
    onAuthorizeMedia: () -> Unit,
) {
    val c = CockpitTokens.colors
    CockpitCard(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            val art = state.media.albumArt
            if (art != null) {
                Image(
                    art.asImageBitmap(),
                    "Capa do álbum",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(16.dp)),
                )
            }
            Text(state.media.title, color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.media.source, color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TransportRow(state.media.isPlaying, onPrevious, onPlayPause, onNext)
            if (!state.hasMediaAccess) {
                Button(onClick = onAuthorizeMedia) { Text("Mostrar capa e nome da música") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "com.spotify.music" to "Spotify",
                    "com.google.android.apps.youtube.music" to "YouTube Music",
                    "deezer.android.app" to "Deezer",
                ).forEach { (pkg, label) ->
                    Text(
                        "Abrir $label",
                        color = c.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .pressable { onOpenMusicApp(pkg, label) }
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
