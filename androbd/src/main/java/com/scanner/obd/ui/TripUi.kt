package com.scanner.obd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.RampLeft
import androidx.compose.material.icons.outlined.RampRight
import androidx.compose.material.icons.outlined.RoundaboutRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TurnLeft
import androidx.compose.material.icons.outlined.TurnRight
import androidx.compose.material.icons.outlined.TurnSharpLeft
import androidx.compose.material.icons.outlined.TurnSharpRight
import androidx.compose.material.icons.outlined.TurnSlightLeft
import androidx.compose.material.icons.outlined.TurnSlightRight
import androidx.compose.material.icons.outlined.UTurnLeft
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** width of the route panel and of the turn banner, which sit on the left of the map */
val TRIP_PANEL_WIDTH: Dp = 320.dp

private val tabular = TextStyle(fontFeatureSettings = "tnum")

internal fun arrival(seconds: Double) =
    SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(System.currentTimeMillis() + (seconds * 1000).toLong()))

internal fun manoeuvreIcon(step: RouteStep?): ImageVector {
    if (step == null) return Icons.Outlined.Navigation
    val left = step.modifier.contains("left")
    return when {
        step.type == "arrive" -> Icons.Outlined.Flag
        step.type == "roundabout" || step.type == "rotary" -> Icons.Outlined.RoundaboutRight
        step.modifier == "uturn" -> Icons.Outlined.UTurnLeft
        step.type == "merge" -> Icons.Outlined.Merge
        step.type == "on ramp" || step.type == "off ramp" -> if (left) Icons.Outlined.RampLeft else Icons.Outlined.RampRight
        step.modifier == "left" -> Icons.Outlined.TurnLeft
        step.modifier == "right" -> Icons.Outlined.TurnRight
        step.modifier == "slight left" -> Icons.Outlined.TurnSlightLeft
        step.modifier == "slight right" -> Icons.Outlined.TurnSlightRight
        step.modifier == "sharp left" -> Icons.Outlined.TurnSharpLeft
        step.modifier == "sharp right" -> Icons.Outlined.TurnSharpRight
        else -> Icons.Outlined.ArrowUpward
    }
}

private fun Modifier.card(color: Color, radius: Dp = 16.dp) = clip(RoundedCornerShape(radius)).background(color)

@Composable
private fun IconAction(icon: ImageVector, label: String, tint: Color = CockpitTokens.colors.textPrimary, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).pressable(onClick = onClick).clip(RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp)) }
}

@Composable
internal fun TextAction(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
    tint: Color = CockpitTokens.colors.textPrimary,
    onClick: () -> Unit,
) {
    val c = CockpitTokens.colors
    Row(
        modifier.height(48.dp).pressable(onClick = onClick).card(if (filled) c.accent else c.surfaceElevated, 14.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, tint = if (filled) c.onAccent else tint, modifier = Modifier.size(20.dp))
        Text(label, color = if (filled) c.onAccent else tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Finding where to go: typing suggests places, chips search around the car. */
@Composable
fun TripSearch(trip: TripController, onWaze: (String) -> Unit) {
    val c = CockpitTokens.colors
    var query by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf<String?>(null) }
    var parking by remember { mutableStateOf(false) }
    if (parking) ParkingDialog(trip) { parking = false }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var typing by remember { mutableStateOf(false) }
    BackHandler { trip.closeSearch() }

    fun choose(place: Place) {
        focusManager.clearFocus()
        saving?.let { trip.store.saveFavourite(it, place) }
        saving = null
        trip.pick(place)
    }

    fun favourite(key: String) {
        val saved = trip.store.favourite(key)
        if (saved != null && saving == null) {
            choose(saved)
        } else {
            // nothing saved yet: the next place picked becomes it
            saving = if (saving == key) null else key
            if (saving != null) focus.requestFocus()
        }
    }

    Column(Modifier.fillMaxSize().background(c.background).imePadding().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar") { trip.closeSearch() }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    trip.search(it)
                },
                singleLine = true,
                placeholder = { Text(if (trip.addingStop) "Adicionar parada" else "Para onde vamos?") },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = c.textSecondary) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    trip.search(query)
                    focusManager.clearFocus()
                }),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).focusRequester(focus).onFocusChanged { typing = it.isFocused },
            )
            if (query.isNotBlank()) {
                IconAction(Icons.Outlined.Close, "Limpar") {
                    query = ""
                    trip.search("")
                    focus.requestFocus()
                }
                TextAction("Abrir no Waze", icon = Icons.Outlined.Navigation, tint = c.accent) { onWaze(query.trim()) }
            }
        }

        // lying down the keyboard leaves room for one row; standing up the full list fits above it
        val suggesting = typing && query.isNotBlank() && !LocalScreenFit.current.stacked
        if (suggesting) {
            if (trip.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 2.dp).height(2.dp), color = c.accent, trackColor = c.surface)
            trip.message?.let { Text(it, color = c.amber, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(trip.results) { _, place ->
                    PlaceRow(place, trip.distanceTo(place), Icons.Outlined.LocationOn, Modifier.width(260.dp)) { choose(place) }
                }
            }
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextAction("Casa", icon = Icons.Outlined.Home, filled = saving == "home") { favourite("home") }
            TextAction("Trabalho", icon = Icons.Outlined.Work, filled = saving == "work") { favourite("work") }
            TextAction("Onde estacionei", icon = Icons.Outlined.LocalParking) { parking = true }
            PLACE_CATEGORIES.forEach { (label, tag) ->
                TextAction(label) {
                    focusManager.clearFocus()
                    query = ""
                    trip.nearby(tag)
                }
            }
        }

        saving?.let {
            val name = if (it == "home") "Casa" else "Trabalho"
            Text("Pesquise e toque no endereço para salvar como $name.", color = c.accent, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (trip.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = c.accent, trackColor = c.surface)
        trip.message?.let { Text(it, color = c.amber, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)) }

        val showingRecents = trip.results.isEmpty() && query.isBlank() && !trip.busy && trip.message == null
        var recents by remember { mutableStateOf(trip.store.recents()) }
        val places = if (showingRecents) recents else trip.results

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showingRecents) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (recents.isEmpty()) "Digite um endereço, um lugar, ou segure o dedo num ponto do mapa." else "Recentes",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (recents.isNotEmpty()) TextAction("Limpar histórico", tint = c.textSecondary) {
                        trip.store.clearRecents()
                        recents = emptyList()
                    }
                }
            }
            itemsIndexed(places) { _, place ->
                PlaceRow(place, trip.distanceTo(place), if (showingRecents) Icons.Outlined.History else Icons.Outlined.LocationOn, Modifier.fillMaxWidth()) { choose(place) }
            }
            item {
                Text("Busca: Photon / OpenStreetMap", color = c.textSecondary, fontSize = 10.sp, modifier = Modifier.padding(vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun PlaceRow(place: Place, metres: Double?, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Row(
        modifier.pressable(onClick = onClick).card(c.surface, 14.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(place.name, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = listOfNotNull(metres?.let { distanceLabel(it) }, place.detail.ifBlank { null }).joinToString(" · ")
            Text(detail, color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = tabular)
        }
    }
}

/** The chosen destination with its stops and the routes to pick from. */
@Composable
fun TripPreview(trip: TripController, onWaze: () -> Unit, onMaps: () -> Unit, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    BackHandler { trip.cancel() }
    var saved by remember(trip.destination) { mutableStateOf<String?>(null) }

    Column(modifier.width(TRIP_PANEL_WIDTH).card(c.surface.copy(alpha = 0.97f)).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(trip.destination?.name.orEmpty(), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(trip.destination?.detail.orEmpty(), color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconAction(Icons.Outlined.Close, "Cancelar a viagem") { trip.cancel() }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (trip.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = c.accent, trackColor = c.surfaceElevated)
            trip.message?.let {
                Text(it, color = c.amber, fontSize = 13.sp)
                TextAction("Tentar de novo") { trip.retry() }
            }
            val allRoutes = trip.routes.map { it.seconds to it.metres }
            trip.routes.forEachIndexed { index, route ->
                val active = index == trip.selected
                Column(
                    Modifier.fillMaxWidth()
                        .pressable { trip.select(index) }
                        .card(if (active) c.accentSoft else c.surfaceElevated, 14.dp)
                        .border(1.dp, if (active) c.accent else Color.Transparent, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        "${durationLabel(route.seconds)} · ${distanceLabel(route.metres)}",
                        color = c.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        style = tabular,
                    )
                    val kind = routeKindLabel(route.seconds, route.metres, allRoutes, "Alternativa")
                    val color = if (kind != "Alternativa") c.textPrimary else c.textSecondary
                    Text("$kind · chegada ${arrival(route.seconds)}", color = color, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // two long road names need two lines
                    if (route.via.isNotBlank()) Text("via ${route.via}", color = color, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            trip.stops.forEachIndexed { index, place ->
                if (trip.stops.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${index + 1}. ${place.name}",
                        color = c.textPrimary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    if (index > 0) IconAction(Icons.Outlined.KeyboardArrowUp, "Subir parada") { trip.moveStopUp(index) }
                    IconAction(Icons.Outlined.Close, "Remover parada") { trip.removeStop(index) }
                }
            }
            TextAction("Adicionar parada", Modifier.fillMaxWidth(), Icons.Outlined.Add) { trip.openSearch(forStop = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("home" to "Casa", "work" to "Trabalho").forEach { (key, name) ->
                    TextAction(
                        if (saved == key) "Salvo: $name" else "Salvar $name",
                        Modifier.weight(1f),
                        tint = if (saved == key) c.textPrimary else c.textSecondary,
                    ) {
                        trip.destination?.let { trip.store.saveFavourite(key, it) }
                        saved = key
                    }
                }
            }
            Text("Sem dados de trânsito · OSRM / OpenStreetMap", color = c.textSecondary, fontSize = 10.sp)
        }

        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (trip.route != null) TextAction("Iniciar", Modifier.weight(1f), Icons.Outlined.Navigation, filled = true) { trip.start() }
            TextAction("Waze", onClick = onWaze)
            TextAction("Maps", onClick = onMaps)
        }
    }
}

/** The next manoeuvre, large enough to read at a glance. */
@Composable
fun TurnBanner(trip: TripController, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    val guidance = trip.guidance ?: return
    val step = guidance.step
    val stop = step?.type == "arrive" && trip.stops.size > 1
    Row(
        modifier.width(TRIP_PANEL_WIDTH).card(c.surface.copy(alpha = 0.97f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (guidance.arrived) Icons.Outlined.Flag else manoeuvreIcon(step),
            null,
            tint = c.accent,
            modifier = Modifier.size(44.dp),
        )
        Column(Modifier.weight(1f)) {
            val title = when {
                guidance.recalculating -> "Recalculando…"
                guidance.arrived -> "Você chegou"
                else -> distanceLabel(guidance.metresToStep)
            }
            Text(title, color = c.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = tabular)
            val text = when {
                guidance.arrived -> trip.destination?.name.orEmpty()
                stop -> "Parada: ${trip.stops.first().name}"
                step != null -> instruction(step.type, step.modifier, step.street, step.exit)
                else -> "Siga a rota"
            }
            Text(text, color = c.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            trip.message?.let { Text(it, color = c.amber, fontSize = 11.sp) }
        }
    }
}

/** Arrival time, what is left and the controls used while driving. */
@Composable
fun TripBar(trip: TripController, showRecenter: Boolean, onRecenter: () -> Unit, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    val guidance = trip.guidance ?: return
    Row(
        modifier.card(c.surface.copy(alpha = 0.97f)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (guidance.arrived) {
            TextAction("Encerrar", icon = Icons.Outlined.Flag, filled = true) { trip.cancel() }
            return@Row
        }
        Column(Modifier.widthIn(min = 96.dp).padding(horizontal = 8.dp)) {
            Text(arrival(guidance.remainingSeconds), color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = tabular)
            Text(routeSummary(guidance.remainingMetres, guidance.remainingSeconds), color = c.textSecondary, fontSize = 11.sp, style = tabular)
        }
        if (showRecenter) IconAction(Icons.Outlined.MyLocation, "Centralizar", onClick = onRecenter)
        IconAction(Icons.Outlined.ZoomOutMap, "Ver a rota inteira") { trip.overview() }
        IconAction(if (trip.muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp, if (trip.muted) "Ligar a voz" else "Silenciar a voz") { trip.toggleMute() }
        IconAction(Icons.Outlined.Add, "Adicionar parada") { trip.openSearch(forStop = true) }
        TextAction("Sair", tint = c.red) { trip.cancel() }
    }
}

/** A short line about the journey over the small map; touching it opens the big one. */
@Composable
fun TripChip(trip: TripController, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    val guidance = trip.guidance
    val title: String
    val detail: String
    when {
        guidance != null -> {
            title = if (guidance.arrived) "Você chegou" else
                "${distanceLabel(guidance.metresToStep)} · " + (guidance.step?.let { instruction(it.type, it.modifier, it.street, it.exit) } ?: "Siga a rota")
            detail = if (guidance.arrived) trip.destination?.name.orEmpty() else
                "Chegada ${arrival(guidance.remainingSeconds)} · ${routeSummary(guidance.remainingMetres, guidance.remainingSeconds)}"
        }
        else -> {
            title = trip.destination?.name ?: return
            detail = trip.route?.let { routeSummary(it.metres, it.seconds) } ?: trip.message ?: "Traçando a rota…"
        }
    }
    Column(modifier.widthIn(max = 280.dp).pressable(onClick = onClick).card(c.surface.copy(alpha = 0.96f), 14.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(title, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = tabular)
    }
}
