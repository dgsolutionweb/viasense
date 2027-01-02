package com.scanner.obd.ui

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HomeStyle(val label: String) { MAP("Mapa"), COCKPIT("Cockpit"), WIDGETS("Widgets") }

private fun homePrefs(context: Context) = context.getSharedPreferences("multimedia_home", Context.MODE_PRIVATE)

class MultimediaActions(
    val openVoice: () -> Unit,
    val enterPip: () -> Unit,
    val toggleTheme: () -> Unit,
    val openAlerts: () -> Unit,
    val openSettings: () -> Unit,
    val launchWaze: () -> Unit,
    val launchMaps: () -> Unit,
    val navigate: (CockpitTab) -> Unit,
    val openYouTube: () -> Unit,
    val speakMessage: () -> Unit,
    val dismissMessage: () -> Unit,
    /** controls for music playing in another app */
    val externalPlayPause: () -> Unit,
    val externalNext: () -> Unit,
    val externalPrevious: () -> Unit,
    val authorizeMedia: () -> Unit,
    val searchPlace: (String) -> Unit,
)

/** Home screen: map, music and phone, plus a line of car readings when a scanner is in use. */
@Composable
fun MultimediaHomeScreen(
    state: CockpitUiState,
    map: MapController,
    hub: PlayerHub,
    web: WebTabs,
    trip: TripController,
    actions: MultimediaActions,
    mapExpanded: Boolean,
    onToggleMap: () -> Unit,
) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    var style by remember {
        mutableStateOf(
            runCatching { HomeStyle.valueOf(homePrefs(context).getString("style", null).orEmpty()) }
                .getOrDefault(HomeStyle.MAP),
        )
    }
    LaunchedEffect(hub.playback.isPlaying) {
        while (hub.playback.isPlaying) {
            delay(1000)
            hub.refresh()
        }
    }

    if (mapExpanded) {
        FullMapScreen(state, map, hub, web, trip, actions, onCollapse = onToggleMap)
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopStatusBar(state = state, showClock = false) {
            HomeStyle.entries.forEach { item ->
                TopPillButton(label = item.label, active = item == style) {
                    style = item
                    homePrefs(context).edit().putString("style", item.name).apply()
                }
            }
            TopIconButton(Icons.Outlined.Mic, "Assistente de voz", c.accent, actions.openVoice)
            TopIconButton(Icons.Outlined.PictureInPictureAlt, "Mini janela (PiP)", onClick = actions.enterPip)
            QuickThemeAndSettingsIcons(
                isDarkTheme = state.isDarkTheme,
                hasAlert = state.activeAlert != null,
                onToggleTheme = actions.toggleTheme,
                onOpenAlerts = actions.openAlerts,
                onOpenSettings = actions.openSettings,
            )
        }

        if (state.usesCar) {
            CarStrip(
                state,
                onClick = { actions.navigate(CockpitTab.PANEL) },
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                stacked = LocalScreenFit.current.stacked,
            )
        }

        Crossfade(style, Modifier.weight(1f), animationSpec = tween(180, easing = EaseOut), label = "home style") { shown ->
            if (LocalScreenFit.current.stacked) {
                StackedHome(shown, state, map, hub, web, trip, actions, onToggleMap)
                return@Crossfade
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (shown) {
                    HomeStyle.MAP -> {
                        MapPanel(
                            map, state, actions.launchWaze, actions.launchMaps, Modifier.weight(0.62f).fillMaxHeight(),
                            trip = trip,
                            onToggleExpanded = onToggleMap,
                        )
                        SideColumn(0.38f) {
                            NowPlayingWidget(state, hub, web, actions, Modifier.weight(0.52f))
                            MessageOrWeather(state, actions, Modifier.weight(0.28f))
                            Shortcuts(actions, Modifier.weight(0.2f))
                        }
                    }
                    HomeStyle.COCKPIT -> {
                        SideColumn(0.34f) {
                            SpeedWidget(state, actions, Modifier.weight(1f))
                            TripPills(state)
                        }
                        MapPanel(map, state, actions.launchWaze, actions.launchMaps, Modifier.weight(0.33f).fillMaxHeight(), showSpeed = false, trip = trip, onToggleExpanded = onToggleMap)
                        SideColumn(0.33f) {
                            NowPlayingWidget(state, hub, web, actions, Modifier.weight(0.6f))
                            Shortcuts(actions, Modifier.weight(0.4f))
                        }
                    }
                    HomeStyle.WIDGETS -> {
                        SideColumn(0.33f) {
                            ClockWidget(Modifier.weight(0.5f))
                            MessageOrWeather(state, actions, Modifier.weight(0.5f))
                        }
                        SideColumn(0.34f) {
                            SpeedWidget(state, actions, Modifier.weight(1f))
                            TripPills(state)
                        }
                        SideColumn(0.33f) {
                            NowPlayingWidget(state, hub, web, actions, Modifier.weight(0.62f))
                            Shortcuts(actions, Modifier.weight(0.38f))
                        }
                    }
                }
            }
        }
    }
}

/** The same three homes for a tablet standing up: the big piece across the top, the rest in two columns. */
@Composable
private fun StackedHome(
    style: HomeStyle,
    state: CockpitUiState,
    map: MapController,
    hub: PlayerHub,
    web: WebTabs,
    trip: TripController,
    actions: MultimediaActions,
    onToggleMap: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val bottomRow = Modifier.fillMaxWidth()
        val gap = Arrangement.spacedBy(10.dp)
        when (style) {
            HomeStyle.MAP -> {
                MapPanel(map, state, actions.launchWaze, actions.launchMaps, Modifier.weight(0.68f).fillMaxWidth(), trip = trip, onToggleExpanded = onToggleMap)
                Row(bottomRow.weight(0.32f), horizontalArrangement = gap) {
                    SideColumn(0.5f) { NowPlayingWidget(state, hub, web, actions, Modifier.weight(1f)) }
                    SideColumn(0.5f) {
                        MessageOrWeather(state, actions, Modifier.weight(0.5f))
                        Shortcuts(actions, Modifier.weight(0.5f))
                    }
                }
            }
            HomeStyle.COCKPIT -> {
                MapPanel(map, state, actions.launchWaze, actions.launchMaps, Modifier.weight(0.55f).fillMaxWidth(), showSpeed = false, trip = trip, onToggleExpanded = onToggleMap)
                Row(bottomRow.weight(0.45f), horizontalArrangement = gap) {
                    SideColumn(0.5f) {
                        SpeedWidget(state, actions, Modifier.weight(1f))
                        TripPills(state)
                    }
                    SideColumn(0.5f) {
                        NowPlayingWidget(state, hub, web, actions, Modifier.weight(0.64f))
                        Shortcuts(actions, Modifier.weight(0.36f))
                    }
                }
            }
            HomeStyle.WIDGETS -> {
                SpeedWidget(state, actions, Modifier.weight(0.5f))
                TripPills(state)
                Row(bottomRow.weight(0.5f), horizontalArrangement = gap) {
                    SideColumn(0.5f) {
                        ClockWidget(Modifier.weight(0.6f))
                        MessageOrWeather(state, actions, Modifier.weight(0.4f))
                    }
                    SideColumn(0.5f) {
                        NowPlayingWidget(state, hub, web, actions, Modifier.weight(0.6f))
                        Shortcuts(actions, Modifier.weight(0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SideColumn(weight: Float, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.weight(weight).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** Whatever is playing: our own player, a site open in the app, or another app. */
@Composable
private fun NowPlayingWidget(state: CockpitUiState, hub: PlayerHub, web: WebTabs, actions: MultimediaActions, modifier: Modifier) {
    val c = CockpitTokens.colors
    val playing = nowPlaying(state, hub, web, actions)
    val from = playing.from
    val art = playing.art
    val needsAccess = playing.needsAccess
    CockpitCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().pressable {
                    if (needsAccess) actions.authorizeMedia() else actions.navigate(CockpitTab.MEDIA)
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (art != null) {
                    androidx.compose.foundation.Image(
                        art.asImageBitmap(),
                        null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Artwork(if (from == PlayingFrom.OWN) hub.playback.uri else null, Modifier.size(52.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(playing.title, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (needsAccess) "Toque para mostrar o player" else playing.subtitle,
                        color = if (needsAccess) c.accent else c.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TransportRow(playing.playing, playing.previous, playing.toggle, playing.next)
        }
    }
}

@Composable
private fun MessageOrWeather(state: CockpitUiState, actions: MultimediaActions, modifier: Modifier) {
    val c = CockpitTokens.colors
    val message = state.latestMessage
    CockpitCard(
        modifier = modifier.fillMaxWidth(),
        accentLeftColor = if (message != null) c.accent else null,
        onClick = if (message != null) actions.speakMessage else null,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            // a short card (update notice, large font) shows fewer lines instead of cutting one in half
            val roomForAir = with(LocalDensity.current) { maxHeight >= 48.sp.toDp() }
            if (message != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("${message.appName} · ${message.title}", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(message.text, color = c.textPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    TopPillButton(label = "Ouvir", active = true, onClick = actions.speakMessage)
                    TopPillButton(label = "OK", onClick = actions.dismissMessage)
                }
            } else {
                val weather = state.weather
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (weather.isLive) "${weather.tempC}°" else "--°",
                            color = c.textPrimary,
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (weather.isLive && roomForAir) Text("Open-Meteo", color = c.textSecondary, fontSize = 9.sp, maxLines = 1)
                    }
                    Column {
                        Text(
                            if (weather.isLive) weather.condition else "Clima indisponível",
                            color = c.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        val range = listOfNotNull(
                            weather.maxC?.let { "Máx $it°" },
                            weather.minC?.let { "Mín $it°" },
                            weather.rainChancePct?.let { "Chuva $it%" },
                        ).joinToString(" · ")
                        val air = listOfNotNull(
                            weather.humidityPct?.let { "Umidade $it%" },
                            weather.windKmh?.let { "Vento $it km/h" },
                        ).joinToString(" · ")
                        if (range.isNotEmpty()) Text(range, color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (air.isNotEmpty() && roomForAir) Text(air, color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Shortcuts(actions: MultimediaActions, modifier: Modifier) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val calls = remember { canMakeCalls(context) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (calls) Shortcut("Telefone", Icons.Outlined.Call, c.accent) { actions.navigate(CockpitTab.PHONE) }
        Shortcut("YouTube", Icons.Outlined.SmartDisplay, c.red, actions.openYouTube)
        Shortcut("Apps", Icons.Outlined.Apps, c.accent) { actions.navigate(CockpitTab.APPS) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Shortcut(
    label: String,
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val c = CockpitTokens.colors
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, color = c.textPrimary, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun SpeedWidget(state: CockpitUiState, actions: MultimediaActions, modifier: Modifier) {
    CockpitCard(modifier = modifier.fillMaxWidth(), onClick = { actions.navigate(CockpitTab.PANEL) }) {
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
            ArcSpeedGauge(
                value = state.shownSpeed() ?: 0,
                maxValue = 200,
                unit = when {
                    state.usesCar -> "km/h"
                    state.gpsReady -> "km/h · GPS"
                    else -> "aguardando GPS"
                },
                valueFontSize = 48,
                showMinMaxLabels = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TripPills(state: CockpitUiState) {
    val c = CockpitTokens.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TelemetryPill("Vel. Máxima", "${state.maxSpeedKmh} km/h", dotColor = c.accent, modifier = Modifier.weight(1f))
        TelemetryPill("Distância", "${formatDecimal(state.tripDistanceKm.toFloat())} km", dotColor = c.textSecondary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ClockWidget(modifier: Modifier) {
    val c = CockpitTokens.colors
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    val locale = Locale.forLanguageTag("pt-BR")
    CockpitCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                SimpleDateFormat("HH:mm", locale).format(now),
                color = c.textPrimary,
                fontSize = 52.sp,
                fontWeight = FontWeight.Light,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                SimpleDateFormat("EEEE, d 'de' MMMM", locale).format(now).replaceFirstChar { it.uppercase() },
                color = c.textSecondary,
                fontSize = 12.sp,
            )
        }
    }
}
