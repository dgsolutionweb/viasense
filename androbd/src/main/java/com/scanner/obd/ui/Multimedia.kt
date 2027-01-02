package com.scanner.obd.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.scanner.obd.service.IncomingMessage
import com.scanner.obd.service.MediaSessionBridge

/**
 * Everything the phone does as a multimedia unit: map, player, web players and voice. Must be
 * created before the activity starts, as it registers a permission request.
 */
class Multimedia(private val activity: ComponentActivity, private val store: CockpitStore) {
    val hub = PlayerHub(activity.applicationContext)
    val web = WebTabs(activity)
    val voice = VoiceListener(activity)
    private val mapHolder = lazy { MapController(activity, activity.lifecycle) }
    val map: MapController by mapHolder
    private val tripHolder = lazy { TripController(activity, map).also { it.holdVoice = { carVoice.busy } } }
    val trip: TripController by tripHolder

    private var resumeMusic = false
    private val carVoice = CarVoice(activity) { busy ->
        if (busy) {
            resumeMusic = hub.playback.isPlaying
            hub.pause()
        } else if (resumeMusic) {
            resumeMusic = false
            if (!hub.playback.isPlaying) hub.toggle()
        }
    }
    val talk = MessageTalk(
        audio = carVoice,
        send = { message, text -> MediaSessionBridge.reply(activity, message, text) },
        onHandled = { MediaSessionBridge.inbox.handled(it) },
    )
    /** nothing else is speaking or listening, so a message may be read aloud */
    val quiet: Boolean get() = !voice.listening && !carVoice.inCall && !(tripHolder.isInitialized() && trip.speaking)

    var mediaSource by mutableStateOf(MediaSource.MUSIC)

    /** set by the screen, so that voice commands can change tabs */
    var onShowTab: (CockpitTab) -> Unit = {}
    /** set by the screen, to bring up the big map */
    var onShowMap: () -> Unit = {}

    private var withMicrophone: () -> Unit = {}
    private val microphone = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) withMicrophone() else toast("Permita o microfone para usar a voz.")
    }

    private fun needsMicrophone(action: () -> Unit) {
        if (MediaLibrary.has(activity, Manifest.permission.RECORD_AUDIO)) return action()
        withMicrophone = action
        microphone.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun answer(message: IncomingMessage) = needsMicrophone { talk.answer(message) }

    /** Reading on arrival also offers to answer, which takes the microphone. */
    fun setReadMessages(enabled: Boolean) {
        store.setReadMessages(enabled)
        if (enabled) needsMicrophone { }
    }

    fun listen() = needsMicrophone(::listenToCommand)

    private fun listenToCommand() {
        if (talk.busy) talk.close()
        // silence our own sound so the recognizer hears the driver
        val wasPlaying = hub.playback.isPlaying
        hub.pause()
        voice.start(
            onHeard = { heard ->
                val command = parseVoiceCommand(heard)
                when {
                    !wasPlaying || command is VoiceCommand.Pause -> run(command)
                    command is VoiceCommand.Next -> { hub.toggle(); hub.next() }
                    command is VoiceCommand.Previous -> { hub.toggle(); hub.previous() }
                    else -> { hub.toggle(); run(command) }
                }
            },
            onError = {
                if (wasPlaying) hub.toggle()
                toast(it)
            },
        )
    }

    private fun run(command: VoiceCommand) {
        when (command) {
            VoiceCommand.Play -> if (hub.playback.hasTrack) {
                if (!hub.playback.isPlaying) hub.toggle()
            } else {
                store.mediaPlayPause()
            }
            VoiceCommand.Pause -> {
                if (hub.playback.hasTrack) hub.pause() else store.mediaPlayPause()
                web.pauseAll()
            }
            VoiceCommand.Next -> when {
                hub.playback.isPlaying -> hub.next()
                web.nowPlaying?.isPlaying == true -> web.next()
                else -> store.mediaNext()
            }
            VoiceCommand.Previous -> when {
                hub.playback.isPlaying -> hub.previous()
                web.nowPlaying?.isPlaying == true -> web.previous()
                else -> store.mediaPrevious()
            }
            is VoiceCommand.Call -> call(command.name)
            // naming an app opens it; otherwise the search happens on our own map
            is VoiceCommand.Navigate -> if (command.target == NavTarget.ANY) search(command.destination) else navigate(command.destination, command.target)
            is VoiceCommand.Open -> open(command.app)
            is VoiceCommand.Unknown -> toast("Não sei fazer \"${command.heard}\".")
        }
    }

    private fun call(name: String) {
        if (!canMakeCalls(activity)) return toast("Este aparelho não faz ligações.")
        val matches = PhoneBook.contacts(activity).filter { matchesQuery(it.name, it.number, name) }
        val exact = matches.filter { stripAccents(it.name.lowercase()) == stripAccents(name) }
        val chosen = exact.firstOrNull() ?: matches.singleOrNull()
        if (chosen != null) {
            toast("Ligando para ${chosen.name}")
            dial(chosen.number)
        } else {
            onShowTab(CockpitTab.PHONE)
            toast(if (matches.isEmpty()) "Contato \"$name\" não encontrado." else "Há mais de um \"$name\". Escolha na lista.")
        }
    }

    /** Calls right away when allowed; otherwise, and for emergency numbers, opens the dialer. */
    fun dial(number: String) {
        val cleaned = number.filter { it.isDigit() || it in "+*#" }
        if (cleaned.isBlank()) return
        val direct = cleaned.length > 3 && MediaLibrary.has(activity, Manifest.permission.CALL_PHONE)
        val action = if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
        if (!start(Intent(action, Uri.fromParts("tel", cleaned, null)))) toast("Este aparelho não faz ligações.")
    }

    fun navigate(destination: String, target: NavTarget) {
        val place = Uri.encode(destination)
        val favorite = when (stripAccents(destination)) {
            "casa", "minha casa" -> "home"
            "trabalho", "o trabalho", "meu trabalho" -> "work"
            else -> null
        }
        val waze = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(if (favorite != null) "https://waze.com/ul?favorite=$favorite&navigate=yes" else "https://waze.com/ul?q=$place&navigate=yes"),
        ).setPackage("com.waze")
        val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$place")).setPackage("com.google.android.apps.maps")
        val order = if (target == NavTarget.MAPS) listOf(maps, waze) else listOf(waze, maps)
        if (order.none { start(it) } && !start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$place")))) {
            toast("Instale o Waze ou o Google Maps para navegar.")
        }
    }

    private fun search(destination: String) {
        onShowMap()
        val favourite = when (stripAccents(destination)) {
            "casa", "minha casa" -> trip.store.favourite("home")
            "trabalho", "o trabalho", "meu trabalho" -> trip.store.favourite("work")
            else -> null
        }
        if (favourite != null) {
            trip.openSearch()
            trip.pick(favourite)
        } else {
            trip.openSearch()
            trip.search(destination)
        }
    }

    /**
     * Hands the journey on our map to Waze or Maps by coordinates. Waze takes a single
     * destination, so it gets the next stop.
     */
    fun handOff(target: NavTarget) {
        val next = trip.stops.firstOrNull() ?: return
        val last = trip.stops.last()
        fun point(place: Place) = "${place.lat},${place.lon}"
        val waze = Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?ll=${point(next)}&navigate=yes")).setPackage("com.waze")
        val between = trip.stops.dropLast(1)
        val address = "https://www.google.com/maps/dir/?api=1&destination=${point(last)}&travelmode=driving&dir_action=navigate" +
            if (between.isEmpty()) "" else "&waypoints=" + Uri.encode(between.joinToString("|") { point(it) })
        val maps = Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage("com.google.android.apps.maps")
        if (!start(if (target == NavTarget.MAPS) maps else waze)) {
            toast(if (target == NavTarget.MAPS) "O Google Maps não está instalado." else "O Waze não está instalado.")
        }
    }

    private fun open(app: String) {
        val wanted = stripAccents(app)
        when (wanted) {
            "youtube" -> return showSource(MediaSource.YOUTUBE)
            "spotify" -> if (store.openAppByPackage("com.spotify.music")) return else return showSource(MediaSource.SPOTIFY)
            "telefone" -> if (canMakeCalls(activity)) return onShowTab(CockpitTab.PHONE)
            "musica", "musicas" -> return showSource(MediaSource.MUSIC)
        }
        val apps = installedApps(activity)
        val found = apps.firstOrNull { stripAccents(it.label.lowercase()) == wanted }
            ?: apps.firstOrNull { stripAccents(it.label.lowercase()).contains(wanted) }
        if (found == null || !store.openAppByPackage(found.packageName)) toast("Não encontrei o app \"$app\".")
    }

    fun showSource(source: MediaSource) {
        mediaSource = source
        onShowTab(CockpitTab.MEDIA)
    }

    fun openNotificationAccess() {
        if (!start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
            toast("Não foi possível abrir as configurações de notificações.")
        }
    }

    fun release() {
        voice.cancel()
        talk.close()
        carVoice.release()
        if (tripHolder.isInitialized()) trip.release()
        hub.release()
        web.release()
    }

    private fun start(intent: Intent): Boolean =
        runCatching { activity.startActivity(intent) }.isSuccess

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}

/** A web video in full screen, drawn over the whole app. */
@Composable
fun FullscreenWebVideo(web: WebTabs, moving: Boolean) {
    val view = web.fullscreen ?: return
    BackHandler { web.exitFullscreen() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { view.also { (it.parent as? ViewGroup)?.removeView(it) } }, modifier = Modifier.fillMaxSize())
        if (moving) DrivingCover(Modifier.fillMaxSize())
    }
}
