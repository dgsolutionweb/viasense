package com.scanner.obd.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scanner.obd.service.IncomingMessage
import kotlinx.coroutines.delay

private const val CARD_MS = 20_000L

/** The message that has just arrived, over whatever screen is open. Left alone, it goes away by itself. */
@Composable
fun MessageOverlay(talk: MessageTalk, others: Int, onAnswer: (IncomingMessage) -> Unit) {
    val shown = talk.shown
    // what was on the card stays on it while it leaves
    var last by remember { mutableStateOf(shown) }
    if (shown != null) last = shown
    LaunchedEffect(shown?.id, talk.phase) {
        if (shown != null && talk.phase == null) {
            delay(CARD_MS)
            talk.close()
        }
    }
    Box(Modifier.fillMaxSize().displayCutoutPadding().padding(10.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = shown != null,
            enter = fadeIn(tween(200, easing = EaseOut)) + slideInVertically(tween(260, easing = EaseOut)) { -it / 3 },
            exit = fadeOut(tween(140, easing = EaseOut)) + slideOutVertically(tween(160, easing = EaseOut)) { -it / 4 },
        ) {
            last?.let { MessageCard(talk, it, others, onAnswer) }
        }
    }
}

@Composable
fun MessageCard(talk: MessageTalk, message: IncomingMessage, others: Int, onAnswer: (IncomingMessage) -> Unit) {
    val c = CockpitTokens.colors
    val electric = LocalAppLook.current == AppLook.ELECTRIC
    val shape = RoundedCornerShape(16.dp)
    val surface = if (electric) Modifier.floating() else Modifier.shadow(8.dp, shape).clip(shape).background(c.surface).border(1.dp, c.border, shape)
    // by night the floating surface has the very colour of a plain button
    val quiet = if (electric && c.isDark) Color(0xFF444D59) else c.surfaceElevated
    Column(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().then(surface)
            // the map underneath must not move when the card is touched
            .pointerInput(Unit) {}
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (talk.phase) {
            null, TalkPhase.READING, TalkPhase.ASKING -> {
                Title(message.title, if (others > 0) "${message.appName}, mais $others ${if (others == 1) "conversa" else "conversas"}" else message.appName)
                Lines(message)
                if (talk.phase == TalkPhase.ASKING) Listening(talk.level, talk.heard.ifBlank { "Quer responder? Diga sim ou não" })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (message.canReply) EvButton("Responder", Modifier.weight(1.15f), Icons.Rounded.Mic, filled = true) { onAnswer(message) }
                    if (talk.phase == null) EvButton("Ouvir", Modifier.weight(1f), Icons.AutoMirrored.Rounded.VolumeUp, background = quiet) { talk.read(message) }
                    else EvButton("Parar", Modifier.weight(1f), background = quiet, onClick = talk::close)
                    EvButton("Dispensar", Modifier.weight(1f), background = quiet, onClick = talk::dismiss)
                }
            }
            TalkPhase.DICTATING -> {
                Title("Resposta para ${message.title}", if (message.group.isEmpty()) message.appName else "Todo o grupo vai receber")
                Listening(talk.level, talk.heard.ifBlank { "Pode falar" }, big = true)
                EvButton("Cancelar", Modifier.fillMaxWidth(), background = quiet, onClick = talk::close)
            }
            TalkPhase.CONFIRMING -> {
                Title("Enviar para ${message.title}?", if (message.group.isEmpty()) message.appName else "Todo o grupo vai receber")
                Body(talk.reply)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvButton("Enviar", Modifier.weight(1.15f), filled = true, onClick = talk::confirmSend)
                    EvButton("Repetir", Modifier.weight(1f), background = quiet, onClick = talk::dictate)
                    EvButton("Cancelar", Modifier.weight(1f), background = quiet, onClick = talk::close)
                }
            }
            TalkPhase.SENT -> {
                Title("Enviado para ${message.title}", message.appName)
                Body(talk.reply)
            }
            TalkPhase.FAILED -> {
                Title("Nada foi enviado", message.title)
                Body(talk.problem)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvButton("Tentar de novo", Modifier.weight(1f), Icons.Rounded.Mic, filled = true) { onAnswer(message) }
                    EvButton("Fechar", Modifier.weight(1f), background = quiet, onClick = talk::close)
                }
            }
        }
    }
}

@Composable
private fun Title(title: String, detail: String) {
    val c = CockpitTokens.colors
    Column {
        Text(title, color = c.textPrimary, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Body(text: String, maxLines: Int = 4) =
    Text(text, color = CockpitTokens.colors.textPrimary, fontSize = 18.sp, lineHeight = 24.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** The latest lines, each cut on its own so that the newest one always shows. */
@Composable
private fun Lines(message: IncomingMessage) {
    val lines = message.lines.takeLast(3)
    val names = message.group.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lines.forEach { Body(if (names) "${it.sender}: ${it.text}" else it.text, if (lines.size == 1) 4 else 2) }
    }
}

/** The circle grows with the voice: proof, at a glance, that the car is hearing. */
@Composable
private fun Listening(level: Float, text: String, big: Boolean = false) {
    val c = CockpitTokens.colors
    val grown by animateFloatAsState(1f + level * 0.35f, tween(120, easing = EaseOut), label = "voice level")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(if (big) 56.dp else 40.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(if (big) 48.dp else 34.dp).graphicsLayer {
                    scaleX = grown
                    scaleY = grown
                }.clip(CircleShape).background(ActionBlue.copy(alpha = 0.25f)),
            )
            Icon(Icons.Rounded.Mic, null, tint = c.textPrimary, modifier = Modifier.size(if (big) 28.dp else 22.dp))
        }
        Text(text, color = c.textPrimary, fontSize = if (big) 20.sp else 16.sp, lineHeight = if (big) 26.sp else 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
