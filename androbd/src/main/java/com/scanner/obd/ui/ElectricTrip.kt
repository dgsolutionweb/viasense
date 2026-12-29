package com.scanner.obd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Finding where to go, with the map still in sight: places on the left, kinds of place over the map. */
@Composable
fun ElectricSearch(trip: TripController, onVoice: () -> Unit, onWaze: (String) -> Unit) {
    val c = CockpitTokens.colors
    var query by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf(false) }
    var recents by remember { mutableStateOf(trip.store.recents()) }
    var parking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val parked = remember(parking) { Parking.last(context) }
    if (parking) ParkingDialog(trip) { parking = false }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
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

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(PANEL_WIDTH).fillMaxHeight().background(c.background).imePadding().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            Row(
                Modifier.fillMaxWidth().height(50.dp)
                    .border(2.dp, if (typing) LineBlue else c.border, RoundedCornerShape(10.dp))
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.textPrimary, modifier = Modifier.size(24.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(if (trip.addingStop) "Adicionar parada" else "Endereço ou lugar", color = c.textSecondary, fontSize = 16.sp, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            trip.search(it)
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = c.textPrimary, fontSize = 16.sp, fontFamily = ElectricFont),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            trip.search(query)
                            focusManager.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { typing = it.isFocused },
                    )
                }
                if (query.isEmpty()) {
                    EvIconButton(Icons.Rounded.Mic, "Falar o destino", size = 23.dp, onClick = onVoice)
                } else {
                    EvIconButton(Icons.Rounded.Close, "Limpar", size = 23.dp) {
                        query = ""
                        trip.search("")
                        focus.requestFocus()
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp)) {
                if (trip.busy) LinearProgressIndicator(Modifier.fillMaxSize(), color = LineBlue, trackColor = c.surface)
            }
            saving?.let {
                Text("Procure o endereço para salvar como ${if (it == "home") "Casa" else "Trabalho"}.", color = c.accent, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 6.dp))
            }
            trip.message?.let { Text(it, color = c.amber, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 6.dp)) }

            val idle = trip.results.isEmpty() && query.isBlank() && !trip.busy && trip.message == null
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (idle) {
                    if (saving == null) {
                        listOf(Triple("home", "Casa", Icons.Rounded.Home), Triple("work", "Trabalho", Icons.Rounded.Work)).forEach { (key, name, icon) ->
                            item(key) {
                                val saved = trip.store.favourite(key)
                                PlaceLine(icon, name, saved?.let { trip.distanceTo(it) }?.let(::distanceLabel) ?: saved?.detail ?: "Tocar para salvar o endereço") { favourite(key) }
                            }
                        }
                    }
                    if (saving == null) item("parking") {
                        PlaceLine(Icons.Rounded.LocalParking, "Onde estacionei", parked?.let { car -> listOfNotNull(dayAndTime(car.at).replace(" · ", ", "), trip.distanceTo(car.place())?.let(::distanceLabel)).joinToString(", ") } ?: "Tocar para salvar o local") { parking = true }
                    }
                    items(recents) { PlaceLine(Icons.Rounded.History, it.name, detail(trip, it)) { choose(it) } }
                    if (recents.isNotEmpty()) item {
                        Text(
                            "Limpar histórico", color = c.textSecondary, fontSize = 14.sp,
                            modifier = Modifier.pressable {
                                trip.store.clearRecents()
                                recents = emptyList()
                            }.padding(vertical = 14.dp),
                        )
                    }
                } else {
                    items(trip.results) { PlaceLine(Icons.Rounded.LocationOn, it.name, detail(trip, it)) { choose(it) } }
                }
                if (query.isNotBlank()) item { PlaceLine(Icons.Rounded.Navigation, "Procurar no Waze", query.trim()) { onWaze(query.trim()) } }
                item { Text("Busca: Photon, OpenStreetMap", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp)) }
            }
        }
        Row(Modifier.weight(1f).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PLACE_CATEGORIES.forEach { (label, tag) ->
                    EvButton(label, Modifier.floating(), background = Color.Transparent) {
                        focusManager.clearFocus()
                        query = ""
                        trip.nearby(tag)
                    }
                }
            }
            EvIconButton(Icons.Rounded.Close, "Fechar a busca", Modifier.floating()) { trip.closeSearch() }
        }
    }
}

private fun detail(trip: TripController, place: Place) =
    listOfNotNull(trip.distanceTo(place)?.let { distanceLabel(it) }, place.detail.ifBlank { null }).joinToString(", ")

@Composable
private fun PlaceLine(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Row(
        Modifier.fillMaxWidth().height(54.dp).pressable(onClick = onClick).padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The chosen destination and the routes to pick from. */
@Composable
fun ElectricRoutes(trip: TripController, onWaze: () -> Unit, onMaps: () -> Unit) {
    val c = CockpitTokens.colors
    BackHandler { trip.cancel() }
    var saved by remember(trip.destination) { mutableStateOf<String?>(null) }
    Column(Modifier.width(PANEL_WIDTH).fillMaxHeight().background(c.background).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Cancelar a viagem") { trip.cancel() }
            Column(Modifier.weight(1f).padding(start = 2.dp)) {
                Text(trip.destination?.name.orEmpty(), color = c.textPrimary, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    trip.route?.let { "Chegada às ${arrival(it.seconds)}" } ?: trip.destination?.detail.orEmpty(),
                    color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.weight(1f).padding(top = 8.dp).verticalScroll(rememberScrollState())) {
            if (trip.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = LineBlue, trackColor = c.surface)
            trip.message?.let {
                Text(it, color = c.amber, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(6.dp))
                EvButton("Tentar de novo", Modifier.fillMaxWidth()) { trip.retry() }
            }
            val allRoutes = trip.routes.map { it.seconds to it.metres }
            trip.routes.forEachIndexed { index, route ->
                Row(
                    Modifier.fillMaxWidth().height(74.dp)
                        .pressable { trip.select(index) }
                        .border(2.dp, if (index == trip.selected) LineBlue else Color.Transparent, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(durationLabel(route.seconds), color = c.textPrimary, fontSize = 23.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        val kind = routeKindLabel(route.seconds, route.metres, allRoutes, "Outra opção")
                        Text(if (route.via.isBlank()) kind else "$kind, ${route.via}", color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(distanceLabel(route.metres), color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (trip.stops.size > 1) trip.stops.forEachIndexed { index, place ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}. ${place.name}", color = c.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 14.dp))
                    if (index > 0) EvIconButton(Icons.Rounded.KeyboardArrowUp, "Subir parada") { trip.moveStopUp(index) }
                    EvIconButton(Icons.Rounded.Close, "Remover parada", size = 22.dp) { trip.removeStop(index) }
                }
            }
            Text("Tempo calculado sem trânsito.", color = c.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            EvButton("Adicionar parada", Modifier.fillMaxWidth(), Icons.Rounded.Add) { trip.openSearch(forStop = true) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("home", "Casa", Icons.Rounded.Home), Triple("work", "Trabalho", Icons.Rounded.Work)).forEach { (key, name, icon) ->
                    EvButton(if (saved == key) "Salvo" else name, Modifier.weight(1f), icon) {
                        trip.destination?.let { trip.store.saveFavourite(key, it) }
                        saved = key
                    }
                }
            }
            Text("Os dois botões salvam este destino. Rotas: OSRM, OpenStreetMap.", color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (trip.route != null) EvButton("Iniciar", Modifier.weight(1f), Icons.Rounded.Navigation, filled = true) { trip.start() }
            EvButton("Waze", onClick = onWaze)
            EvButton("Maps", onClick = onMaps)
        }
    }
}
