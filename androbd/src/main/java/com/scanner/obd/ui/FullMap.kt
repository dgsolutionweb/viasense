package com.scanner.obd.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What is playing, wherever it comes from, with the controls that reach it. */
class NowPlaying(
    val title: String,
    val subtitle: String,
    val art: Bitmap?,
    val from: PlayingFrom,
    val playing: Boolean,
    val needsAccess: Boolean,
    val previous: () -> Unit,
    val toggle: () -> Unit,
    val next: () -> Unit,
)

fun nowPlaying(state: CockpitUiState, hub: PlayerHub, web: WebTabs, actions: MultimediaActions): NowPlaying {
    val own = hub.playback
    val site = web.nowPlaying
    val from = pickNowPlaying(
        ownTrack = own.hasTrack,
        ownPlaying = own.isPlaying,
        webTrack = site != null,
        webPlaying = site?.isPlaying == true,
        otherPlaying = state.media.isRealSession && state.media.isPlaying,
    )
    return when (from) {
        PlayingFrom.OWN -> NowPlaying(
            own.title, own.artist, null, from, own.isPlaying, false, hub::previous, hub::toggle, hub::next,
        )
        PlayingFrom.WEB -> NowPlaying(
            site?.title.orEmpty(), site?.artist.orEmpty(), site?.art, from, site?.isPlaying == true, false,
            web::previous, web::toggle, web::next,
        )
        PlayingFrom.OTHER_APP -> NowPlaying(
            state.media.title, state.media.source, state.media.albumArt, from, state.media.isPlaying,
            !state.hasMediaAccess, actions.externalPrevious, actions.externalPlayPause, actions.externalNext,
        )
    }
}

/** What the route card takes at the foot of the map on a tablet standing up. */
private val STACKED_PREVIEW_HEIGHT = 320.dp

/** The map over the whole screen, with a slim bar below it so nothing covers the streets. */
@Composable
fun FullMapScreen(
    state: CockpitUiState,
    map: MapController,
    hub: PlayerHub,
    web: WebTabs,
    trip: TripController,
    actions: MultimediaActions,
    onCollapse: () -> Unit,
) {
    val c = CockpitTokens.colors
    val phase = trip.phase
    // the route is framed in the part of the map the panel does not cover
    val covered = with(LocalDensity.current) { (TRIP_PANEL_WIDTH + 24.dp).roundToPx() }
    val stacked = LocalScreenFit.current.stacked
    val coveredBelow = with(LocalDensity.current) { (STACKED_PREVIEW_HEIGHT + 24.dp).roundToPx() }
    DisposableEffect(covered, coveredBelow, phase, stacked) {
        map.coveredLeft = if (phase == TripPhase.IDLE || stacked) 0 else covered
        map.coveredBottom = if (phase == TripPhase.PREVIEW && stacked) coveredBelow else 0
        onDispose {
            map.coveredLeft = 0
            map.coveredBottom = 0
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                MapPanel(
                    map, state, actions.launchWaze, actions.launchMaps, Modifier.fillMaxSize(),
                    showButtons = phase == TripPhase.IDLE,
                    expanded = true, onToggleExpanded = onCollapse,
                )
                // above the map's own buttons would cover streets, so it sits beside the search box
                if (state.usesCar && !stacked) {
                    CarStrip(
                        state,
                        onClick = { actions.navigate(CockpitTab.PANEL) },
                        modifier = Modifier.align(Alignment.TopStart)
                            .padding(start = if (phase == TripPhase.IDLE) 304.dp else TRIP_PANEL_WIDTH + 24.dp, top = 12.dp, end = 76.dp),
                        stacked = true,
                    )
                }
                when (phase) {
                    TripPhase.IDLE -> Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .width(280.dp)
                            .pressable { trip.openSearch() }
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surface.copy(alpha = 0.94f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Search, null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        Text("Para onde vamos?", color = c.textSecondary, fontSize = 14.sp)
                    }
                    TripPhase.PREVIEW -> TripPreview(
                        trip, actions.launchWaze, actions.launchMaps,
                        if (stacked) {
                            Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth().height(STACKED_PREVIEW_HEIGHT)
                        } else {
                            Modifier.align(Alignment.TopStart).padding(12.dp)
                        },
                    )
                    TripPhase.NAVIGATING -> {
                        // leaves the corner to the button that closes the map
                        TurnBanner(trip, Modifier.align(Alignment.TopStart).padding(12.dp).then(if (stacked) Modifier.padding(end = 60.dp).fillMaxWidth() else Modifier))
                        TripBar(
                            trip, showRecenter = !map.following, onRecenter = { map.recenter() },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                        )
                    }
                    TripPhase.SEARCHING -> Unit
                }
            }
            if (state.usesCar && stacked) {
                CarStrip(state, onClick = { actions.navigate(CockpitTab.PANEL) }, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), stacked = true)
            }
            MapBar(state, nowPlaying(state, hub, web, actions), actions)
        }

        AnimatedVisibility(
            visible = phase == TripPhase.SEARCHING,
            enter = fadeIn(tween(180, easing = EaseOut)) + slideInVertically(tween(220, easing = EaseOut)) { it / 24 },
            exit = fadeOut(tween(120, easing = EaseOut)),
        ) {
            TripSearch(trip, onWaze = {
                trip.closeSearch()
                actions.searchPlace(it)
            })
        }
    }
}

@Composable
private fun MapBar(state: CockpitUiState, playing: NowPlaying, actions: MultimediaActions) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val calls = remember { canMakeCalls(context) }
    Row(
        modifier = Modifier.fillMaxWidth().height(68.dp).background(c.surface).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BarButton(Icons.Outlined.Apps, "Apps") { actions.navigate(CockpitTab.APPS) }
        if (calls) BarButton(Icons.Outlined.Call, "Telefone") { actions.navigate(CockpitTab.PHONE) }
        BarButton(Icons.Outlined.Notifications, "Avisos", actions.openAlerts)
        BarButton(Icons.Outlined.Mic, "Assistente de voz", actions.openVoice)

        Row(
            modifier = Modifier.padding(start = 6.dp).clip(CircleShape).background(c.surfaceElevated).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .pressable { actions.navigate(CockpitTab.MEDIA) }
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface),
                contentAlignment = Alignment.Center,
            ) {
                val art = playing.art
                if (art != null) {
                    Image(art.asImageBitmap(), "Abrir mídia", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(
                        if (!playing.needsAccess && playing.subtitle.contains("YouTube", ignoreCase = true)) Icons.Outlined.SmartDisplay else Icons.Outlined.MusicNote,
                        "Abrir mídia",
                        tint = c.accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            BarButton(Icons.Outlined.SkipPrevious, "Anterior", playing.previous)
            RoundControl(
                if (playing.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                if (playing.playing) "Pausar" else "Tocar",
                52,
                c.accent,
                c.onAccent,
                playing.toggle,
            )
            BarButton(Icons.Outlined.SkipNext, "Próxima", playing.next)
        }

        // standing up the cover says what is playing; a few letters of the name would not
        if (LocalScreenFit.current.stacked) Spacer(Modifier.weight(1f)) else Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .pressable { if (playing.needsAccess) actions.authorizeMedia() else actions.navigate(CockpitTab.MEDIA) },
        ) {
            Text(playing.title, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (playing.needsAccess) "Toque para autorizar" else playing.subtitle,
                color = if (playing.needsAccess) c.accent else c.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        ClockAndBattery()
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    RoundControl(icon, label, 48, Color.Transparent, CockpitTokens.colors.textPrimary, onClick)
}

@Composable
private fun ClockAndBattery() {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    var battery by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        while (true) {
            now = Date()
            battery = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
            delay(1000)
        }
    }
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
        if (battery in 1..100) Text("$battery%", color = c.textSecondary, fontSize = 11.sp)
        Text(
            SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(now),
            color = c.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
