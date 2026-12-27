package com.scanner.obd.ui

import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

enum class NavTarget { ANY, WAZE, MAPS }

sealed interface VoiceCommand {
    data class Call(val name: String) : VoiceCommand
    data class Navigate(val destination: String, val target: NavTarget) : VoiceCommand
    data class Open(val app: String) : VoiceCommand
    data object Play : VoiceCommand
    data object Pause : VoiceCommand
    data object Next : VoiceCommand
    data object Previous : VoiceCommand
    data class Unknown(val heard: String) : VoiceCommand
}

private val CALL = Regex("^(?:ligar|liga|ligue|chamar|chame|telefonar)(?: para| pro| pra)?(?: o| a)? (.+)$")
private val NAVIGATE = Regex("^(?:navegar|navegue|ir|vamos|rota|me leve|me leva)(?: para| pra| ate| até)?(?: o| a)? (.+)$")
private val OPEN = Regex("^(?:abrir|abra|abre)(?: o| a)? (.+)$")
private val SUFFIX_TARGET = Regex("^(.+?) (?:no|pelo|com o) (waze|maps|google maps)$")
private val FILLERS = setOf("para", "pro", "pra", "o", "a", "ate", "até")

fun parseVoiceCommand(spoken: String): VoiceCommand {
    val text = spoken.lowercase(Locale.forLanguageTag("pt-BR")).trim().trimEnd('.', '!', '?')
    val plain = stripAccents(text)

    when {
        plain.startsWith("proxim") || plain.startsWith("pular") || plain.startsWith("avancar") -> return VoiceCommand.Next
        plain.endsWith("anterior") || plain.startsWith("voltar musica") -> return VoiceCommand.Previous
        plain.startsWith("pausar") || plain.startsWith("pausa") || plain.startsWith("parar a musica") -> return VoiceCommand.Pause
        plain.startsWith("tocar") || plain.startsWith("toque") || plain.startsWith("continuar") -> return VoiceCommand.Play
    }
    CALL.find(text)?.let { match ->
        val name = match.groupValues[1].trim()
        if (name !in FILLERS) return VoiceCommand.Call(name)
    }
    NAVIGATE.find(text)?.let { match ->
        var destination = match.groupValues[1].trim()
        var target = NavTarget.ANY
        SUFFIX_TARGET.find(destination)?.let {
            destination = it.groupValues[1]
            target = if (it.groupValues[2] == "waze") NavTarget.WAZE else NavTarget.MAPS
        }
        if (destination !in FILLERS) return VoiceCommand.Navigate(destination, target)
    }
    OPEN.find(text)?.let { return VoiceCommand.Open(it.groupValues[1].trim()) }
    return VoiceCommand.Unknown(text)
}

fun stripAccents(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Name (ignoring accents and case) or digits of the number. */
fun matchesQuery(name: String, number: String, query: String): Boolean {
    val wanted = stripAccents(query.trim().lowercase())
    if (wanted.isEmpty()) return true
    if (stripAccents(name.lowercase()).contains(wanted)) return true
    val digits = wanted.filter(Char::isDigit)
    return digits.length == wanted.length && number.filter(Char::isDigit).contains(digits)
}

enum class DayGroup(val label: String) { TODAY("Hoje"), YESTERDAY("Ontem"), OLDER("Mais antigos") }

fun dayGroup(timeMs: Long, nowMs: Long): DayGroup {
    val day = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (timeMs >= day.timeInMillis) return DayGroup.TODAY
    day.add(Calendar.DAY_OF_YEAR, -1)
    return if (timeMs >= day.timeInMillis) DayGroup.YESTERDAY else DayGroup.OLDER
}

/** Which player the home screen shows and controls. */
enum class PlayingFrom { OWN, WEB, OTHER_APP }

fun pickNowPlaying(
    ownTrack: Boolean,
    ownPlaying: Boolean,
    webTrack: Boolean,
    webPlaying: Boolean,
    otherPlaying: Boolean,
): PlayingFrom = when {
    ownPlaying -> PlayingFrom.OWN
    webPlaying -> PlayingFrom.WEB
    otherPlaying -> PlayingFrom.OTHER_APP
    ownTrack -> PlayingFrom.OWN
    webTrack -> PlayingFrom.WEB
    else -> PlayingFrom.OTHER_APP
}

/** Page titles carry the site name and an unread counter; the player only wants the track. */
fun cleanWebTitle(title: String): String {
    val bare = title.trim()
        .replace(Regex("^\\(\\d+\\)\\s*"), "")
        .replace(Regex("\\s*[-|]\\s*(YouTube Music|YouTube|Spotify)$"), "")
    return if (bare in setOf("YouTube", "YouTube Music", "Spotify")) "" else bare
}

/** Whether readings come from the car (or its demo) and not from the phone alone. */
val CockpitUiState.usesCar get() = sourceMode != DataSourceMode.GPS_MULTIMEDIA

/** Speed to put on screen: the car's when a scanner is in use, otherwise the GPS one. */
fun CockpitUiState.shownSpeed(): Int? = speedKmh.takeIf { if (usesCar) isConnected else gpsReady }
