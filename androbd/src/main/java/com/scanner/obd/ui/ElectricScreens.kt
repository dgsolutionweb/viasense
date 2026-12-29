package com.scanner.obd.ui

import android.content.Context
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** Filled buttons keep one blue that takes white text by day and by night. */
internal val ActionBlue = Color(0xFF2166E0)
internal val LineBlue = Color(0xFF2B7BFF)
private val RedLine = Color(0xFFE5342F)
internal val PANEL_WIDTH = 300.dp
internal val ELECTRIC_DOCK_HEIGHT = 62.dp

// ---- small pieces -----------------------------------------------------------

@Composable
internal fun BigNumber(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    color: Color = CockpitTokens.colors.textPrimary,
) {
    Text(
        text,
        color = color,
        fontSize = size,
        lineHeight = size,
        fontWeight = weight,
        letterSpacing = (-0.045).em,
        maxLines = 1,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = modifier,
    )
}

@Composable
private fun Value(value: String, label: String, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    Column(modifier) {
        Text(value, color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun EvButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
    enabled: Boolean = true,
    tint: Color = CockpitTokens.colors.textPrimary,
    background: Color = CockpitTokens.colors.surfaceElevated,
    onClick: () -> Unit,
) {
    val color = (if (filled) Color.White else tint).copy(alpha = if (enabled) 1f else 0.45f)
    Row(
        modifier
            .height(50.dp)
            .pressable(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) ActionBlue else background)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(23.dp))
        Text(label, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun EvIconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 26.dp, onClick: () -> Unit) {
    Box(modifier.size(50.dp).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = CockpitTokens.colors.textPrimary, modifier = Modifier.size(size))
    }
}

/** A line under a row, instead of a box around it. */
@Composable
internal fun Modifier.hairline(): Modifier {
    val color = CockpitTokens.colors.border
    return drawBehind { drawRect(color, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
}

/** Speed with its unit; three digits take a smaller size so that the unit always fits beside them. */
@Composable
private fun Speed(text: String, size: Int, unit: String = "km/h", modifier: Modifier = Modifier) {
    Row(modifier) {
        BigNumber(text, (if (text.length > 2) size * 0.86f else size.toFloat()).sp, Modifier.alignByBaseline())
        Text(unit, color = CockpitTokens.colors.textSecondary, fontSize = 17.sp, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().padding(start = 7.dp))
    }
}

/** Names in a row with the current one underlined. */
@Composable
internal fun <T> EvTabs(items: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, gap: Dp = 8.dp, onSelect: (T) -> Unit) {
    val c = CockpitTokens.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
        items.forEach { (item, label) ->
            val active = item == selected
            Text(
                label,
                color = if (active) c.textPrimary else c.textSecondary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .pressable { onSelect(item) }
                    .drawBehind {
                        if (active) drawRect(LineBlue, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
                    }
                    .semantics { this.selected = active }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
            )
        }
    }
}

/** Surface of whatever floats over the map: lighter than the streets by night, so it never blends in. */
@Composable
internal fun Modifier.floating(): Modifier {
    val shape = RoundedCornerShape(10.dp)
    return shadow(5.dp, shape).clip(shape).background(if (CockpitTokens.colors.isDark) Color(0xFF2D333C) else Color.White)
}

/** The car with a soft shadow on the ground. */
@Composable
internal fun CarPicture(@DrawableRes image: Int, modifier: Modifier = Modifier) {
    val dark = CockpitTokens.colors.isDark
    val painter = painterResource(image)
    Image(
        painter,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.drawBehind {
            // the picture is fitted inside the space, so the ground follows the size it really has
            val fit = minOf(size.width / painter.intrinsicSize.width, size.height / painter.intrinsicSize.height)
            val drawn = Size(painter.intrinsicSize.width * fit, painter.intrinsicSize.height * fit)
            val centre = Offset(size.width / 2, (size.height + drawn.height) / 2 - drawn.height * 0.1f)
            val radius = drawn.width * 0.52f
            scale(1f, 0.13f, centre) {
                drawCircle(
                    Brush.radialGradient(listOf(Color.Black.copy(alpha = if (dark) 0.9f else 0.45f), Color.Transparent), centre, radius),
                    radius,
                    centre,
                )
            }
        },
    )
}

/** One reading per line, used by the four boxes the driver chooses. */
@Composable
fun ReadingRow(metric: PanelMetric, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Column(modifier.fillMaxWidth().pressable(onClick = onClick)) {
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(metric.label, color = c.textSecondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${metric.value} ${metric.unit}", color = color, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
    }
}

// ---- bottom bar -------------------------------------------------------------

private val CAR_TABS = listOf(CockpitTab.PANEL to "Agora", CockpitTab.SCANNER to "Falhas", CockpitTab.TRIP to "Viagem")

@Composable
fun ElectricDock(state: CockpitUiState, playing: NowPlaying, selected: CockpitTab, onSelect: (CockpitTab) -> Unit, onAuthorizeMedia: () -> Unit) {
    val c = CockpitTokens.colors
    Row(Modifier.fillMaxWidth().height(ELECTRIC_DOCK_HEIGHT).background(c.navBar).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        DockItem("Mapa", Icons.Rounded.Map, selected == CockpitTab.COCKPIT) { onSelect(CockpitTab.COCKPIT) }
        DockItem("Carro", Icons.Rounded.DirectionsCar, CAR_TABS.any { it.first == selected }, warn = state.dtcCodes.isNotEmpty()) {
            if (CAR_TABS.none { it.first == selected }) onSelect(CockpitTab.PANEL)
        }
        DockItem("Telefone", Icons.Rounded.Call, selected == CockpitTab.PHONE) { onSelect(CockpitTab.PHONE) }
        DockItem("Apps", Icons.Rounded.Apps, selected == CockpitTab.APPS) { onSelect(CockpitTab.APPS) }

        if (selected == CockpitTab.MEDIA) {
            // the player is already on screen: the speed is what is missing there
            Spacer(Modifier.weight(1f))
            BigNumber(state.shownSpeed()?.toString() ?: "--", 32.sp, weight = FontWeight.SemiBold)
            Text("km/h", color = c.textSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
            return@Row
        }
        Column(
            Modifier.weight(1f).pressable { if (playing.needsAccess) onAuthorizeMedia() else onSelect(CockpitTab.MEDIA) }.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                playing.title.ifBlank { "Abrir mídia" },
                color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (playing.needsAccess) "Toque para autorizar" else playing.subtitle,
                color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        EvIconButton(Icons.Rounded.SkipPrevious, "Anterior", size = 34.dp, onClick = playing.previous)
        EvIconButton(if (playing.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing.playing) "Pausar" else "Tocar", size = 42.dp, onClick = playing.toggle)
        EvIconButton(Icons.Rounded.SkipNext, "Próxima", size = 34.dp, onClick = playing.next)
    }
}

@Composable
private fun DockItem(label: String, icon: ImageVector, selected: Boolean, warn: Boolean = false, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    val color = if (selected) c.textPrimary else c.textSecondary
    Column(
        Modifier.width(88.dp).fillMaxHeight().pressable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(icon, null, tint = color, modifier = Modifier.size(27.dp))
            if (warn) Icon(Icons.Rounded.Warning, "Há falhas", tint = c.amber, modifier = Modifier.align(Alignment.TopEnd).padding(start = 22.dp).size(15.dp))
        }
        Text(label, color = color, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---- map --------------------------------------------------------------------

/** Map on the right, and on the left the car, the chosen route or the next turn. */
@Composable
fun ElectricHomeScreen(
    state: CockpitUiState,
    map: MapController,
    trip: TripController,
    actions: MultimediaActions,
    onOpenQuickPanel: () -> Unit,
    expanded: Boolean,
    onToggleMap: () -> Unit,
) {
    // choosing a place or a route, and ending the journey, need the panel
    val full = expanded && (trip.phase == TripPhase.IDLE || (trip.phase == TripPhase.NAVIGATING && trip.guidance?.arrived != true))
    LaunchedEffect(state.isDarkTheme) { map.setDark(state.isDarkTheme, AppLook.ELECTRIC) }
    LaunchedEffect(state.mapIcon, state.mapIconColor) { map.setMarker(state.mapIcon, state.mapIconColor) }
    LaunchedEffect(state.gpsReady) { if (state.gpsReady) map.refreshLocation() }
    DisposableEffect(Unit) {
        map.coveredLeft = 0
        onDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (!full) when (trip.phase) {
                TripPhase.PREVIEW -> ElectricRoutes(trip, actions.launchWaze, actions.launchMaps)
                TripPhase.NAVIGATING -> trip.guidance?.let { guidance ->
                    ElectricTurnPanel(
                        guidance = guidance,
                        after = stepAfter(trip.route?.steps.orEmpty(), guidance.step),
                        destination = trip.destination?.name.orEmpty(),
                        stopName = trip.stops.firstOrNull()?.name?.takeIf { trip.stops.size > 1 },
                        message = trip.message,
                        muted = trip.muted,
                        onEnd = { trip.cancel() },
                        onAddStop = { trip.openSearch(forStop = true) },
                        onToggleMute = { trip.toggleMute() },
                        notice = { if (state.latestMessage != null) CarNotice(state, actions) },
                    )
                }
                // the search lies here: nothing may be underneath to catch its touches
                TripPhase.SEARCHING -> Spacer(Modifier.width(PANEL_WIDTH))
                TripPhase.IDLE -> ElectricCarPanel(state, actions, onOpenQuickPanel)
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AndroidView(
                    factory = { map.view.also { (it.parent as? ViewGroup)?.removeView(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
                if (trip.phase != TripPhase.SEARCHING) ElectricMapControls(
                    state = state,
                    phase = trip.phase,
                    following = map.following,
                    onSearch = { trip.openSearch() },
                    onOverview = { trip.overview() },
                    onRecenter = { map.recenter() },
                    actions = actions,
                    full = full,
                    onToggleMap = onToggleMap,
                    guidance = trip.guidance,
                    stopName = trip.stops.firstOrNull()?.name?.takeIf { trip.stops.size > 1 },
                    message = trip.message,
                )
            }
        }
        if (trip.phase == TripPhase.SEARCHING) {
            ElectricSearch(trip, onVoice = actions.openVoice, onWaze = {
                trip.closeSearch()
                actions.searchPlace(it)
            })
        }
    }
}

@Composable
fun BoxScope.ElectricMapControls(
    state: CockpitUiState,
    phase: TripPhase,
    following: Boolean,
    onSearch: () -> Unit,
    onOverview: () -> Unit,
    onRecenter: () -> Unit,
    actions: MultimediaActions,
    full: Boolean,
    onToggleMap: () -> Unit,
    guidance: Guidance? = null,
    stopName: String? = null,
    message: String? = null,
) {
    val c = CockpitTokens.colors
    if (phase == TripPhase.IDLE) {
        Row(
            Modifier.align(Alignment.TopStart).padding(14.dp).width(270.dp).height(50.dp).floating(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).fillMaxHeight().pressable(onClick = onSearch).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.textPrimary, modifier = Modifier.size(26.dp))
                Text("Para onde?", color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            EvIconButton(Icons.Rounded.Mic, "Assistente de voz", size = 24.dp, onClick = actions.openVoice)
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EvButton("Waze", Modifier.floating(), background = Color.Transparent, onClick = actions.launchWaze)
            EvButton("Maps", Modifier.floating(), background = Color.Transparent, onClick = actions.launchMaps)
        }
    } else if (full && guidance != null) {
        TurnCard(guidance, stopName, message, Modifier.align(Alignment.TopStart).padding(14.dp))
    }
    Column(
        Modifier.align(Alignment.BottomStart).padding(14.dp).padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.roadLimitKmh?.let { SpeedSign(it, size = 62.dp) }
        if (full || phase != TripPhase.IDLE) {
            Column(Modifier.floating().padding(horizontal = 16.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BigNumber(state.shownSpeed()?.toString() ?: "--", 42.sp, color = speedColor(state), weight = FontWeight.SemiBold)
                Text("km/h", color = c.textSecondary, fontSize = 14.sp)
            }
        }
    }
    Column(Modifier.align(Alignment.TopEnd).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End) {
        val alert = state.activeAlert
        if ((full || phase != TripPhase.IDLE) && alert != null) {
            EvButton(alert.message, Modifier.widthIn(max = 320.dp).floating(), icon = Icons.Rounded.Warning, tint = if (alert.isCritical) c.red else c.amber, background = Color.Transparent, onClick = { actions.navigate(CockpitTab.PANEL) })
        }
        if (phase == TripPhase.IDLE || phase == TripPhase.NAVIGATING) {
            EvIconButton(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (full) "Dividir a tela" else "Mapa em tela cheia", Modifier.floating(), 32.dp, onToggleMap)
        }
        if (!following) EvIconButton(Icons.Rounded.MyLocation, "Centralizar", Modifier.floating(), onClick = onRecenter)
        if (phase == TripPhase.NAVIGATING) EvIconButton(Icons.Rounded.Route, "Ver a rota inteira", Modifier.floating(), onClick = onOverview)
    }
}

@Composable
fun ElectricCarPanel(state: CockpitUiState, actions: MultimediaActions, onOpenQuickPanel: () -> Unit) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    Column(Modifier.width(PANEL_WIDTH).fillMaxHeight().background(c.background).padding(start = 22.dp, end = 18.dp, top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Speed(state.shownSpeed()?.toString() ?: "--", 76, if (state.usesCar || state.gpsReady) "km/h" else "GPS…", Modifier.weight(1f))
            // opens brightness, volume and the other quick controls
            Column(Modifier.pressable(onClick = onOpenQuickPanel).padding(vertical = 6.dp), horizontalAlignment = Alignment.End) {
                Text(state.currentTime, color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
                if (state.weather.isLive) {
                    val rain = state.weather.rainChancePct?.takeIf { it >= 30 }?.let { " chuva $it%" }.orEmpty()
                    Text("${state.weather.tempC}°$rain", color = c.textSecondary, fontSize = 14.sp, maxLines = 1)
                }
            }
        }
        CarPicture(
            state.carPaint.rear,
            Modifier.weight(1f).align(Alignment.CenterHorizontally).padding(vertical = 4.dp).pressable { actions.navigate(CockpitTab.PANEL) },
        )
        CarNotice(state, actions)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (state.usesCar) {
                val prefs = remember { context.getSharedPreferences("panel", Context.MODE_PRIVATE) }
                Value(if (state.isConnected) formatIntPt(state.rpm) else "--", "rpm")
                DEFAULT_PANEL_SLOTS.take(2).forEachIndexed { index, fallback ->
                    val metric = panelMetric(prefs.getString("slot$index", null) ?: fallback, state, prefs.getInt("tank_liters", 50), prefs.getInt("price_cents", 600) / 100.0)
                    Value("${metric.value} ${metric.unit}", shortLabel(metric), Modifier.widthIn(max = 104.dp))
                }
            } else {
                Value("${formatDecimal(state.tripDistanceKm.toFloat())} km", "Distância")
                Value("${state.tripDurationSec / 60} min", "Tempo")
                Value("${state.maxSpeedKmh} km/h", "Máxima")
            }
        }
    }
}

private fun shortLabel(metric: PanelMetric) = if (metric.id == "coolant") "Motor" else metric.label

/** The one thing worth saying now. Nothing at all while everything is normal. */
@Composable
private fun CarNotice(state: CockpitUiState, actions: MultimediaActions) {
    val c = CockpitTokens.colors
    val message = state.latestMessage
    val alert = state.activeAlert
    val fault = state.dtcCodes.firstOrNull()
    when {
        message != null -> NoticeLine(null, c.accent, "${message.title}: ${message.lines.last().text}", actions.speakMessage, onClose = actions.dismissMessage)
        alert != null -> NoticeLine(Icons.Rounded.Warning, if (alert.isCritical) c.red else c.amber, alert.message, actions.openAlerts)
        fault != null -> NoticeLine(
            Icons.Rounded.Warning, c.amber,
            if (state.dtcCodes.size == 1) fault.title else "${state.dtcCodes.size} falhas no carro",
            { actions.navigate(CockpitTab.SCANNER) },
        )
        !state.isConnected -> NoticeLine(Icons.Rounded.Bluetooth, c.accent, if (state.isConnecting) "Conectando ao carro…" else "Conectar ao carro", actions.openSettings)
    }
}

@Composable
private fun NoticeLine(icon: ImageVector?, tint: Color, text: String, onClick: () -> Unit, onClose: (() -> Unit)? = null) {
    val c = CockpitTokens.colors
    Row(Modifier.fillMaxWidth().height(44.dp).pressable(onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon ?: Icons.AutoMirrored.Rounded.VolumeUp, null, tint = tint, modifier = Modifier.size(21.dp))
        Text(text, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onClose != null) {
            EvIconButton(Icons.Rounded.Close, "Dispensar", size = 22.dp, onClick = onClose)
        } else {
            Icon(Icons.Rounded.ChevronRight, null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
        }
    }
}

private fun whereToTurn(step: RouteStep?, stopName: String?) = when {
    step?.type == "arrive" && stopName != null -> "Parada: $stopName"
    step == null -> "Siga a rota"
    // the arrow already says which way: the street name is what has to be found outside
    step.street.isNotBlank() && step.type != "arrive" && step.exit == 0 -> step.street
    else -> instruction(step.type, step.modifier, step.street, step.exit)
}

/** The turn over the full-screen map: only what is needed until the next corner. */
@Composable
private fun TurnCard(guidance: Guidance, stopName: String?, message: String?, modifier: Modifier) {
    val c = CockpitTokens.colors
    Row(
        modifier.width(330.dp).floating().padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(manoeuvreIcon(guidance.step), null, tint = c.textPrimary, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            BigNumber(if (guidance.recalculating) "Recalculando…" else distanceLabel(guidance.metresToStep), if (guidance.recalculating) 22.sp else 32.sp, weight = FontWeight.SemiBold)
            Text(whereToTurn(guidance.step, stopName), color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                message ?: "Chegada às ${arrival(guidance.remainingSeconds)}, ${distanceLabel(guidance.remainingMetres)}",
                color = if (message != null) c.amber else c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The next manoeuvre large enough to read at a glance, the one after it, and what is left. */
@Composable
fun ElectricTurnPanel(
    guidance: Guidance,
    after: Pair<RouteStep, Double>?,
    destination: String,
    stopName: String?,
    message: String?,
    muted: Boolean,
    onEnd: () -> Unit,
    onAddStop: () -> Unit,
    onToggleMute: () -> Unit,
    notice: @Composable () -> Unit = {},
) {
    val c = CockpitTokens.colors
    val step = guidance.step
    Column(Modifier.width(PANEL_WIDTH).fillMaxHeight().background(c.background).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (guidance.arrived) Icons.Rounded.Flag else manoeuvreIcon(step), null, tint = c.textPrimary, modifier = Modifier.size(68.dp))
            when {
                guidance.arrived -> Text("Você chegou", color = c.textPrimary, fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)
                guidance.recalculating -> Text("Recalculando…", color = c.textPrimary, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                else -> BigNumber(distanceLabel(guidance.metresToStep), 44.sp, weight = FontWeight.SemiBold)
            }
        }
        val where = if (guidance.arrived) destination else whereToTurn(step, stopName)
        Text(where, color = c.textPrimary, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        val note = message ?: after?.takeIf { !guidance.arrived }?.let { (next, metres) ->
            val name = if (next.type == "arrive") "chegada" else next.street.ifBlank { instruction(next.type, next.modifier, "", next.exit).replaceFirstChar { it.lowercase() } }
            "Depois, $name em ${distanceLabel(metres)}"
        }
        if (note != null) Text(note, color = if (message != null) c.amber else c.textSecondary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        Spacer(Modifier.weight(1f))
        notice()
        if (!guidance.arrived) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Value(arrival(guidance.remainingSeconds), "Chegada")
            Value(durationLabel(guidance.remainingSeconds), "Restante")
            Value(distanceLabel(guidance.remainingMetres), "Distância")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EvButton("Encerrar", Modifier.weight(1f), filled = guidance.arrived, tint = c.red, onClick = onEnd)
            if (!guidance.arrived) {
                val shape = Modifier.clip(RoundedCornerShape(10.dp)).background(c.surfaceElevated)
                EvIconButton(Icons.Rounded.Add, "Adicionar parada", shape, onClick = onAddStop)
                EvIconButton(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (muted) "Ligar a voz" else "Silenciar a voz", shape, onClick = onToggleMute)
            }
        }
    }
}

// ---- car --------------------------------------------------------------------

@Composable
private fun CarHeader(selected: CockpitTab, onSelect: (CockpitTab) -> Unit, actions: @Composable RowScope.() -> Unit) {
    val c = CockpitTokens.colors
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EvTabs(CAR_TABS, selected, onSelect = onSelect)
        Spacer(Modifier.weight(1f))
        actions()
    }
}

@Composable
fun ElectricCarScreen(
    state: CockpitUiState,
    onSelect: (CockpitTab) -> Unit,
    onOpenPerformance: () -> Unit,
    onToggleHud: () -> Unit,
    onOpenAlerts: () -> Unit,
) {
    val c = CockpitTokens.colors
    Column(Modifier.fillMaxSize()) {
        CarHeader(CockpitTab.PANEL, onSelect) {
            EvButton("Desempenho", icon = Icons.Rounded.Timer, onClick = onOpenPerformance)
            EvButton("HUD", icon = Icons.Rounded.Flip, onClick = onToggleHud)
            EvIconButton(Icons.Rounded.Notifications, "Alertas", Modifier.clip(RoundedCornerShape(10.dp)).background(c.surfaceElevated), size = 24.dp, onClick = onOpenAlerts)
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.width(214.dp).fillMaxHeight()) {
                Speed(state.shownSpeed()?.toString() ?: "--", 104)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    BigNumber(if (state.isConnected) formatIntPt(state.rpm) else "--", 38.sp, weight = FontWeight.SemiBold)
                    Text("rpm", color = c.textSecondary, fontSize = 17.sp, modifier = Modifier.padding(start = 7.dp, bottom = 4.dp))
                }
                RpmBar(if (state.isConnected) state.rpm else 0, state.maxRpm, Modifier.padding(top = 10.dp))
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0", color = c.textSecondary, fontSize = 13.sp)
                    Text(formatIntPt(state.maxRpm), color = c.textSecondary, fontSize = 13.sp)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                CarPicture(state.carPaint.side, Modifier.weight(1f).fillMaxWidth())
                val alert = state.activeAlert
                when {
                    alert != null -> StatusLine(Icons.Rounded.Warning, if (alert.isCritical) c.red else c.amber, alert.message)
                    panelMetric("coolant", state, 50).value != "--" -> StatusLine(Icons.Rounded.CheckCircle, c.emerald, "Temperatura normal")
                    else -> StatusLine(Icons.Rounded.Info, c.textSecondary, if (state.usesCar && state.isConnected) "O carro não informou a temperatura" else "Sem leitura do carro")
                }
            }
            PanelSlots(state, Modifier.width(190.dp).fillMaxHeight(), asList = true)
        }
    }
}

@Composable
private fun StatusLine(icon: ImageVector, tint: Color, text: String) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, color = CockpitTokens.colors.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RpmBar(rpm: Int, maxRpm: Int, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    Canvas(modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))) {
        val redStart = size.width * 0.82f
        drawRect(c.gaugeTrack)
        drawRect(RedLine.copy(alpha = 0.55f), Offset(redStart, 0f), Size(size.width - redStart, size.height))
        val done = size.width * (rpm.toFloat() / maxRpm.coerceAtLeast(1)).coerceIn(0f, 1f)
        drawRect(if (done > redStart) RedLine else c.textPrimary, size = Size(done, size.height))
    }
}

/** What is wrong in plain words first, with the part of the car it belongs to lit up. */
@Composable
fun ElectricFaultsScreen(
    state: CockpitUiState,
    onSelect: (CockpitTab) -> Unit,
    onScanCodes: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onRequestClearCodes: () -> Unit,
    onOpenFreezeFrame: (DtcEntry) -> Unit,
) {
    val c = CockpitTokens.colors
    var chosen by remember { mutableIntStateOf(0) }
    val index = chosen.coerceIn(0, (state.dtcCodes.size - 1).coerceAtLeast(0))
    val fault = state.dtcCodes.getOrNull(index)
    Column(Modifier.fillMaxSize()) {
        CarHeader(CockpitTab.SCANNER, onSelect) {
            if (state.dtcsRead || state.dtcCodes.isNotEmpty()) Text(state.lastScanLabel, color = c.textSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp).padding(end = 6.dp))
            EvButton(if (state.isScanningDtcs) "Lendo…" else "Ler códigos", icon = Icons.Rounded.Refresh, filled = true, enabled = !state.isScanningDtcs, onClick = onScanCodes)
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val area = fault?.let { faultArea(it.code) } ?: FaultArea.NONE
                val faultTone = when (fault?.severity) {
                    DtcSeverity.CRITICAL -> c.red
                    DtcSeverity.WARNING -> c.amber
                    else -> c.amber
                }
                val baseArea = if (area == FaultArea.ENGINE) FaultArea.NONE else area
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1045f / 486f)) {
                        Image(
                            painterResource(if (c.isDark) baseArea.night else baseArea.day),
                            null,
                            Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                        if (area == FaultArea.ENGINE) {
                            Canvas(Modifier.fillMaxSize()) {
                                val center = Offset(size.width * 0.21f, size.height * 0.56f)
                                val glowRadius = size.width * 0.20f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0.0f to faultTone.copy(alpha = 0.42f),
                                            0.45f to faultTone.copy(alpha = 0.16f),
                                            1.0f to Color.Transparent,
                                        ),
                                        center = center,
                                        radius = glowRadius,
                                    ),
                                    radius = glowRadius,
                                    center = center,
                                )
                                drawCircle(
                                    color = faultTone.copy(alpha = 0.55f),
                                    radius = 18.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 1.5.dp.toPx()),
                                )
                                drawCircle(
                                    color = faultTone.copy(alpha = 0.25f),
                                    radius = 30.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                                drawCircle(color = faultTone, radius = 6.dp.toPx(), center = center)
                                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 2.5.dp.toPx(), center = center)
                            }
                        }
                    }
                }
                Readiness(state)
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (fault == null) {
                        Text(noFaultTitle(state), color = c.textPrimary, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold)
                        Text(noFaultDetail(state), color = c.textSecondary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
                    } else {
                        Text(fault.title, color = c.textPrimary, fontSize = 25.sp, lineHeight = 29.sp, letterSpacing = (-0.02).em, fontWeight = FontWeight.Bold)
                        val tone = when (fault.severity) {
                            DtcSeverity.CRITICAL -> c.red
                            DtcSeverity.WARNING -> c.amber
                            DtcSeverity.INFO -> c.textSecondary
                        }
                        Text("${fault.code}, ${fault.severity.label.lowercase()}", color = tone, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                        Text(fault.explanation, color = c.textPrimary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
                if (state.dtcCodes.size > 1) {
                    EvButton("Falha ${index + 1} de ${state.dtcCodes.size}, ver a próxima", Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        chosen = (index + 1) % state.dtcCodes.size
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fault != null && fault.freezeFrame.isNotEmpty()) EvButton("Dados", Modifier.weight(1f)) { onOpenFreezeFrame(fault) }
                    EvButton("CSV", Modifier.weight(0.8f), onClick = onExportCsv)
                    EvButton("PDF", Modifier.weight(0.8f), onClick = onExportPdf)
                    if (fault != null) EvButton("Limpar", Modifier.weight(1f), enabled = !state.isScanningDtcs, tint = c.red, onClick = onRequestClearCodes)
                }
            }
        }
    }
}

private fun noFaultTitle(state: CockpitUiState) = when {
    state.isScanningDtcs -> "Lendo os códigos do carro"
    confirmedNoFaults(state) -> "Nenhuma falha"
    state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> "Sem adaptador"
    else -> "Ainda não verificado"
}

private fun noFaultDetail(state: CockpitUiState) = when {
    state.isScanningDtcs -> state.lastScanLabel
    confirmedNoFaults(state) -> "O carro respondeu e não tem códigos de falha guardados."
    state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> "Conecte um adaptador ELM327 na tomada OBD do carro para ver as falhas."
    else -> "Toque em Ler códigos para verificar o carro."
}

/** "Prontos para inspeção: 3 de 4", naming what is missing. */
@Composable
private fun Readiness(state: CockpitUiState) {
    val supported = state.readinessMonitors.filter { it.statusLabel != MONITOR_UNSUPPORTED }
    if (supported.isEmpty()) return
    val c = CockpitTokens.colors
    val missing = supported.filterNot { it.ok }
    Column(Modifier.padding(top = 6.dp)) {
        StatusLine(
            if (missing.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
            if (missing.isEmpty()) c.emerald else c.amber,
            "Prontos para inspeção: ${supported.size - missing.size} de ${supported.size}",
        )
        if (missing.isNotEmpty()) Text(
            "Falta: " + missing.joinToString(", ") { it.name },
            color = c.textSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 27.dp),
        )
    }
}

@Composable
fun ElectricTripScreen(
    state: CockpitUiState,
    onSelect: (CockpitTab) -> Unit,
    onToggleRecord: () -> Unit,
    onNewTrip: () -> Unit,
    onExportCsv: () -> Unit,
) {
    val c = CockpitTokens.colors
    Column(Modifier.fillMaxSize()) {
        CarHeader(CockpitTab.TRIP, onSelect) {
            EvButton(if (state.isRecordingSession) "Gravando…" else "Gravar", icon = Icons.Rounded.FiberManualRecord, tint = if (state.isRecordingSession) c.red else c.textPrimary, onClick = onToggleRecord)
            EvButton("Nova viagem", icon = Icons.Rounded.Add, onClick = onNewTrip)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                BigNumber(formatDecimal(state.tripDistanceKm.toFloat()), 58.sp)
                Text("km", color = c.textSecondary, fontSize = 18.sp, modifier = Modifier.padding(start = 7.dp, bottom = 7.dp))
            }
            val average = panelMetric("avg_consumption", state, 50)
            Value("${state.tripDurationSec / 60} min", "Tempo")
            Value("${average.value} ${average.unit}", "Consumo médio")
            Value("${state.avgSpeedKmh} km/h", "Média")
            Value("${state.maxSpeedKmh} km/h", "Máxima")
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1.25f).fillMaxHeight()) {
                if (state.chartPoints.size >= 2) {
                    TrendRow(state.chartPoints.map { it.rpm }, 0f..state.maxRpm.toFloat(), LineBlue, formatIntPt(state.chartPoints.last().rpm.toInt()), "rpm", Modifier.weight(1.4f))
                    TrendRow(state.chartPoints.map { it.coolantC }, 40f..120f, c.textPrimary, "${state.chartPoints.last().coolantC.toInt()} °C", "Motor", Modifier.weight(1f))
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        Text(if (state.usesCar) "O gráfico aparece quando o carro enviar as leituras." else "Com o adaptador conectado, o gráfico do motor aparece aqui.", color = c.textSecondary, fontSize = 16.sp, lineHeight = 22.sp)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Anteriores", color = c.textSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("Exportar CSV", color = c.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.pressable(onClick = onExportCsv).padding(vertical = 13.dp, horizontal = 4.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if (state.recentSessions.isEmpty()) Text("Nenhuma viagem salva ainda.", color = c.textSecondary, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
                    state.recentSessions.forEach { session ->
                        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(session.label.replace(" · ", ", "), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${formatDecimal(session.distanceKm.toFloat())} km", color = c.textPrimary, fontSize = 15.sp)
                            if (session.avgConsumptionKmL > 0) Text("${formatDecimal(session.avgConsumptionKmL.toFloat())} km/L", color = c.textSecondary, fontSize = 15.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                    }
                }
            }
        }
    }
}

/** One line with its own scale and its present value beside the end of it. */
@Composable
private fun TrendRow(values: List<Float>, range: ClosedFloatingPointRange<Float>, color: Color, now: String, label: String, modifier: Modifier) {
    val c = CockpitTokens.colors
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            drawLine(c.border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            val inset = 3.dp.toPx()
            val usable = size.height - inset * 2
            fun x(i: Int) = size.width * i / (values.size - 1)
            fun y(i: Int) = inset + usable * (1f - ((values[i] - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f))
            val path = Path().apply {
                moveTo(x(0), y(0))
                for (i in 1 until values.size) {
                    val middle = (x(i - 1) + x(i)) / 2
                    cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i))
                }
            }
            drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
        Value(now, label, Modifier.width(76.dp))
    }
}
