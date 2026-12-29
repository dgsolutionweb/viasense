package com.scanner.obd.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class TripPhase { IDLE, SEARCHING, PREVIEW, NAVIGATING }

data class Guidance(
    val step: RouteStep?,
    val metresToStep: Double,
    val remainingMetres: Double,
    val remainingSeconds: Double,
    val arrived: Boolean = false,
    val recalculating: Boolean = false,
)

private const val OFF_ROUTE_METRES = 60.0
private const val OFF_ROUTE_FIXES = 4
private const val ARRIVED_METRES = 30.0
private const val MOVING_METRES_PER_SECOND = 2.5f

/** Everything about the current journey: finding places, choosing a route and following it. */
class TripController(context: Context, private val map: MapController) {
    private val appContext = context.applicationContext
    private val scope = MainScope()
    val store = PlaceStore(appContext)

    var phase by mutableStateOf(TripPhase.IDLE)
        private set
    /** stops in order; the last one is the destination */
    var stops by mutableStateOf(emptyList<Place>())
        private set
    var routes by mutableStateOf(emptyList<Route>())
        private set
    var selected by mutableIntStateOf(0)
        private set
    var results by mutableStateOf(emptyList<Place>())
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var guidance by mutableStateOf<Guidance?>(null)
        private set
    var muted by mutableStateOf(store.run { appContext.getSharedPreferences("trip", Context.MODE_PRIVATE).getBoolean("muted", false) })
        private set
    /** true while the search is for one more stop rather than a new destination */
    var addingStop by mutableStateOf(false)
        private set

    val route: Route? get() = routes.getOrNull(selected)
    val destination: Place? get() = stops.lastOrNull()

    private var searching: Job? = null
    private var planning: Job? = null
    private var progress: RouteProgress? = null
    private var offCount = 0
    private var spoken = ""
    /** stops of the route being followed, and how many of them are already behind */
    private var routed = emptyList<Place>()
    private var passedStops = 0
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var listening = false

    /** set by the owner: somebody else is speaking or listening */
    var holdVoice: () -> Boolean = { false }
    val speaking: Boolean get() = ttsReady && tts?.isSpeaking == true

    private val listener = LocationListener { follow(it) }

    init {
        map.onLongPress = { lat, lon ->
            if (phase != TripPhase.NAVIGATING) {
                addingStop = false
                pick(Place("Local marcado no mapa", String.format(Locale.US, "%.5f, %.5f", lat, lon), lat, lon))
            }
        }
    }

    private fun here(): Location? = map.currentPosition()

    fun openSearch(forStop: Boolean = false) {
        addingStop = forStop && stops.isNotEmpty()
        results = emptyList()
        message = null
        busy = false
        phase = TripPhase.SEARCHING
    }

    /** Leaves the search, back to whatever was on screen before it. */
    fun closeSearch() {
        searching?.cancel()
        busy = false
        message = null
        phase = when {
            guidance != null -> TripPhase.NAVIGATING
            stops.isNotEmpty() -> TripPhase.PREVIEW
            else -> TripPhase.IDLE
        }
        addingStop = false
    }

    fun search(query: String) {
        searching?.cancel()
        message = null
        if (query.trim().length < 3) {
            results = emptyList()
            busy = false
            return
        }
        look {
            delay(450)
            val from = here()
            withContext(Dispatchers.IO) { searchPlaces(appContext, query.trim(), from?.latitude ?: 0.0, from?.longitude ?: 0.0) }
        }
    }

    fun nearby(tag: String) {
        searching?.cancel()
        message = null
        val from = here() ?: run {
            message = "Aguardando o GPS."
            return
        }
        look { withContext(Dispatchers.IO) { nearbyPlaces(tag, from.latitude, from.longitude) } }
    }

    private fun look(find: suspend () -> List<Place>) {
        busy = true
        searching = scope.launch {
            runCatching { find() }
                .onSuccess {
                    results = it
                    if (it.isEmpty()) message = "Nada encontrado."
                    busy = false
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    results = emptyList()
                    message = "Sem conexão para pesquisar."
                    busy = false
                }
        }
    }

    fun distanceTo(place: Place): Double? = here()?.let { place.metresFrom(it.latitude, it.longitude) }

    fun position(): Location? = here()

    fun pick(place: Place, keep: Boolean = true) {
        searching?.cancel()
        if (keep) store.remember(place)
        stops = when {
            !addingStop || stops.isEmpty() -> listOf(place)
            // on the road a new stop is the next one; while planning it goes before the destination
            guidance != null -> listOf(place) + stops
            else -> stops.dropLast(1) + place + stops.last()
        }
        addingStop = false
        plan(keepNavigating = guidance != null)
    }

    fun removeStop(index: Int) {
        stops = stops.filterIndexed { i, _ -> i != index }
        if (stops.isEmpty()) cancel() else plan(keepNavigating = guidance != null)
    }

    fun moveStopUp(index: Int) {
        if (index !in 1 until stops.size) return
        stops = stops.toMutableList().also { it.add(index - 1, it.removeAt(index)) }
        plan(keepNavigating = guidance != null)
    }

    fun retry() = plan(keepNavigating = guidance != null)

    private fun plan(keepNavigating: Boolean) {
        planning?.cancel()
        message = null
        if (!keepNavigating) {
            phase = TripPhase.PREVIEW
            routes = emptyList()
            map.showTrip(emptyList(), 0, stops, frame = false)
        } else {
            phase = TripPhase.NAVIGATING
        }
        val from = here()
        if (from == null) {
            message = "Aguardando o GPS para traçar a rota."
            return
        }
        busy = true
        val points = listOf(from.latitude to from.longitude) + stops.map { it.lat to it.lon }
        // the GPS heading only means something while the car is moving
        val heading = from.bearing.takeIf { from.hasBearing() && from.speed > MOVING_METRES_PER_SECOND }
        planning = scope.launch {
            runCatching { withContext(Dispatchers.IO) { fetchRoutes(points, heading) } }
                .onSuccess {
                    busy = false
                    routed = stops
                    routes = it
                    selected = 0
                    if (keepNavigating) {
                        beginFollowing()
                    } else {
                        map.showTrip(routes, 0, stops, frame = true)
                    }
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    busy = false
                    message = "Não foi possível traçar a rota. Verifique a internet."
                    if (keepNavigating) {
                        stops = routed
                        offCount = 0
                        guidance = guidance?.copy(recalculating = false)
                    }
                }
        }
    }

    fun select(index: Int) {
        if (index !in routes.indices) return
        selected = index
        map.showTrip(routes, index, stops, frame = true)
    }

    /** Shows the whole route again. */
    fun overview() = map.showTrip(routes, selected, stops, frame = true)

    fun start() {
        if (route == null) return
        if (tts == null) {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.forLanguageTag("pt-BR")
                    ttsReady = true
                }
            }
        }
        phase = TripPhase.NAVIGATING
        beginFollowing()
        listen()
    }

    private fun beginFollowing() {
        val chosen = route ?: return
        progress = RouteProgress(chosen.points)
        offCount = 0
        spoken = ""
        passedStops = 0
        guidance = Guidance(chosen.steps.firstOrNull { it.type != "depart" }, 0.0, chosen.metres, chosen.seconds)
        map.showTrip(listOf(chosen), 0, stops, frame = false)
        map.follow(true)
        here()?.let { follow(it) }
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (listening) return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        listening = runCatching {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
        }.isSuccess
    }

    private fun unlisten() {
        if (!listening) return
        (appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.removeUpdates(listener)
        listening = false
    }

    private fun follow(location: Location) {
        val chosen = route ?: return
        val along = progress ?: return
        val now = guidance ?: return
        if (now.arrived || now.recalculating) return
        val fix = along.locate(location.latitude, location.longitude)

        offCount = if (fix.offRoute > OFF_ROUTE_METRES) offCount + 1 else 0
        if (offCount >= OFF_ROUTE_FIXES && planning?.isActive != true) {
            offCount = 0
            guidance = now.copy(recalculating = true)
            say("Recalculando a rota")
            plan(keepNavigating = true)
            return
        }

        // stops already passed leave the list, so a recalculation does not go back to them
        val passed = chosen.steps.count { it.type == "arrive" && it.startAt < fix.travelled - 1 }
        if (passed > passedStops && stops.size > 1) {
            passedStops++
            stops = stops.drop(1)
            routed = stops
        }

        val left = (along.length - fix.travelled).coerceAtLeast(0.0)
        if (left < ARRIVED_METRES && fix.offRoute < OFF_ROUTE_METRES) {
            guidance = Guidance(null, 0.0, 0.0, 0.0, arrived = true)
            say("Você chegou ao destino")
            unlisten()
            return
        }
        val index = nextStep(chosen.steps, fix.travelled)
        val step = index?.let { chosen.steps[it] }
        val ahead = step?.let { (it.startAt - fix.travelled).coerceAtLeast(0.0) } ?: left
        val share = if (along.length > 0) left / along.length else 0.0
        guidance = Guidance(step, ahead, left, chosen.seconds * share)
        if (step != null) announce(index, step, ahead)
    }

    private fun announce(index: Int, step: RouteStep, ahead: Double) {
        val text = if (step.type == "arrive" && stops.size > 1) "Parada" else instruction(step.type, step.modifier, step.street, step.exit)
        val stage = when {
            ahead < 45 -> "now"
            ahead < 350 -> "soon"
            else -> return
        }
        val key = "$index-$stage"
        // while the driver dictates, the turn waits for the next position instead of being lost
        if (key == spoken || holdVoice()) return
        spoken = key
        say(if (stage == "now") text else "Em ${(ahead / 50).toInt().coerceAtLeast(1) * 50} metros, $text")
    }

    private fun say(text: String) {
        if (!muted && ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "trip")
    }

    fun toggleMute() {
        muted = !muted
        if (muted) tts?.stop()
        appContext.getSharedPreferences("trip", Context.MODE_PRIVATE).edit().putBoolean("muted", muted).apply()
    }

    /** Ends the journey and clears the map. */
    fun cancel() {
        searching?.cancel()
        planning?.cancel()
        unlisten()
        tts?.stop()
        phase = TripPhase.IDLE
        stops = emptyList()
        routes = emptyList()
        guidance = null
        busy = false
        message = null
        addingStop = false
        map.showTrip(emptyList(), 0, emptyList(), frame = false)
        map.follow(false)
    }

    fun release() {
        unlisten()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
