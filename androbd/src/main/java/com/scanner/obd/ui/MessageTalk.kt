package com.scanner.obd.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scanner.obd.service.ChatLine
import com.scanner.obd.service.IncomingMessage

enum class ReplyAnswer { SEND, REPEAT, CANCEL, UNKNOWN }

private val NO_WORDS = setOf("nao", "cancela", "cancelar", "cancele", "deixa", "esquece", "parar")
private val REPEAT_WORDS = setOf("repetir", "repete", "repita", "refazer", "corrigir", "corrige", "mudar", "novo", "outra")
private val SEND_WORDS = setOf("enviar", "envia", "envie", "manda", "mandar", "mande", "sim", "confirma", "confirmar", "confirmo", "ok", "isso")
private val FILLERS = setOf("pode", "a", "o", "mensagem", "agora", "por", "favor", "claro", "certo", "ela", "ele", "pra", "para", "quero")

private fun words(heard: String) = stripAccents(heard.lowercase()).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

/**
 * What was said to "send this?". Sending cannot be undone, so it takes a sentence made only of
 * words of consent: a longer one ("manda um beijo") is somebody talking, not an answer.
 */
fun parseReplyAnswer(heard: String): ReplyAnswer {
    val said = words(heard)
    return when {
        said.any { it in REPEAT_WORDS } -> ReplyAnswer.REPEAT
        said.any { it in NO_WORDS || it == "depois" } -> ReplyAnswer.CANCEL
        said.any { it in SEND_WORDS } && said.all { it in SEND_WORDS || it in FILLERS } -> ReplyAnswer.SEND
        else -> ReplyAnswer.UNKNOWN
    }
}

/** What was said to "do you want to answer?". */
fun wantsToReply(heard: String): Boolean? {
    val said = words(heard)
    return when {
        said.any { it in NO_WORDS } -> false
        said.any { it in setOf("sim", "quero", "responder", "responde", "pode", "claro", "ok") } -> true
        else -> null
    }
}

fun isVoiceNote(line: ChatLine) =
    line.text.startsWith("🎤") || Regex("""^(mensagem de voz|voice message)\b.*""", RegexOption.IGNORE_CASE).matches(line.text)

/** Text as it should be heard: no addresses spelled out, no names of little pictures. */
fun speakable(text: String): String {
    val plain = StringBuilder()
    var i = 0
    val source = text.replace(Regex("""https?://\S+"""), "um link")
    while (i < source.length) {
        val point = source.codePointAt(i)
        val picture = point == 0x200D || point in 0xFE00..0xFE0F || point in 0x2190..0x2BFF || point >= 0x1F000
        if (!picture) plain.appendCodePoint(point)
        i += Character.charCount(point)
    }
    return plain.toString().replace(Regex("\\s+"), " ").trim().ifEmpty { "um emoji" }
}

fun spokenMessage(message: IncomingMessage, since: Long = Long.MIN_VALUE): String {
    val lines = message.lines.filter { it.atMs > since }.ifEmpty { message.lines }
    fun said(line: ChatLine) = if (isVoiceNote(line)) "mandou um áudio, que só toca no WhatsApp".replace("WhatsApp", message.appName) else speakable(line.text)
    val oneSender = lines.map { it.sender }.distinct().size == 1
    val text = if (oneSender) {
        val from = speakable(lines.first().sender) + if (message.group.isEmpty()) "" else ", no grupo ${speakable(message.group)}"
        if (lines.all(::isVoiceNote)) "$from, ${said(lines.first())}" else "Mensagem de $from: " + lines.joinToString(". ") { said(it) }
    } else {
        "No grupo ${speakable(message.group)}. " + lines.joinToString(". ") { "${speakable(it.sender)}: ${said(it)}" }
    }
    return if (text.length > 600) text.take(600) + "… e continua." else text
}

/** The car's mouth and ears. Every callback comes on the main thread, and none after [hush] or [stop]. */
interface TalkAudio {
    val heard: String
    /** how loud the driver is being heard, from 0 to 1 */
    val level: Float
    val canListen: Boolean
    fun say(text: String, then: () -> Unit)
    fun listen(longSentence: Boolean, onHeard: (String) -> Unit, onFail: (String) -> Unit)
    /** Drops what is being said or heard, going straight on to something else. */
    fun hush()
    /** The same, and gives the speakers back to the music. */
    fun stop()
}

enum class TalkPhase { READING, ASKING, DICTATING, CONFIRMING, SENT, FAILED }

/** Reads a message and takes a spoken answer to it. Nothing is sent before it is confirmed. */
class MessageTalk(
    private val audio: TalkAudio,
    private val send: (IncomingMessage, String) -> Boolean,
    private val onHandled: (IncomingMessage) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** the conversation on the card; it stays the same during an answer, whatever arrives meanwhile */
    var shown by mutableStateOf<IncomingMessage?>(null)
        private set
    var phase by mutableStateOf<TalkPhase?>(null)
        private set
    var reply by mutableStateOf("")
        private set
    var problem by mutableStateOf("")
        private set
    val heard: String get() = audio.heard
    val level: Float get() = audio.level
    val busy: Boolean get() = phase != null

    private var handsFree = false
    private var lastArrived = ""
    private val readUntil = HashMap<String, Long>()
    /** callbacks of a step that was left behind are ignored */
    private var step = 0

    private fun enter(next: TalkPhase): Int {
        phase = next
        return ++step
    }

    private fun say(at: Int, text: String, then: () -> Unit) = audio.say(text) { if (at == step) then() }

    private fun listen(at: Int, long: Boolean, onHeard: (String) -> Unit, onFail: (String) -> Unit) =
        audio.listen(long, { if (at == step) onHeard(it) }, { if (at == step) onFail(it) })

    /** The waiting conversations changed. */
    fun update(chats: List<IncomingMessage>) {
        if (busy) return
        val newest = chats.lastOrNull()
        val current = shown?.let { card -> chats.firstOrNull { it.chat == card.chat } }
        shown = if (newest != null && newest.id != lastArrived) newest else current
        lastArrived = newest?.id.orEmpty()
    }

    /** Reads what has just arrived. False while something is waiting and cannot be read yet. */
    fun readArrivals(chats: List<IncomingMessage>, clear: Boolean): Boolean {
        if (busy) return true
        // what came in while the app was closed is old news
        val next = chats.firstOrNull { it.atMs > (readUntil[it.chat] ?: 0L) && now() - it.atMs < FRESH_MS } ?: return true
        if (!clear) return false
        read(next, offerReply = true)
        return true
    }

    fun read(message: IncomingMessage, offerReply: Boolean = false) {
        audio.hush()
        shown = message
        handsFree = offerReply
        val at = enter(TalkPhase.READING)
        val since = if (offerReply) readUntil[message.chat] ?: Long.MIN_VALUE else Long.MIN_VALUE
        readUntil[message.chat] = message.atMs
        say(at, spokenMessage(message, since)) {
            if (offerReply && message.canReply && audio.canListen) ask() else rest()
        }
    }

    private fun ask() {
        val at = enter(TalkPhase.ASKING)
        say(at, "Quer responder?") {
            listen(at, false, {
                when (wantsToReply(it)) {
                    true -> say(at, "Pode falar.") { dictate() }
                    false -> dismiss()
                    null -> close()
                }
            }, { close() })
        }
    }

    /** The driver asked to answer with a touch. */
    fun answer(message: IncomingMessage) {
        audio.hush()
        shown = message
        handsFree = false
        readUntil[message.chat] = message.atMs
        dictate()
    }

    fun dictate() {
        audio.hush()
        reply = ""
        val at = enter(TalkPhase.DICTATING)
        listen(at, true, {
            reply = it.trim().replaceFirstChar(Char::uppercase)
            confirm()
        }, ::fail)
    }

    private fun confirm() {
        val message = shown ?: return close()
        val at = enter(TalkPhase.CONFIRMING)
        val to = if (message.group.isEmpty()) speakable(message.title) else "o grupo ${speakable(message.group)}"
        say(at, "Enviar para $to: ${speakable(reply)}?") { hearConfirmation(at, again = true) }
    }

    private fun hearConfirmation(at: Int, again: Boolean) {
        fun unclear() {
            when {
                again -> say(at, "Diga enviar, repetir ou cancelar.") { hearConfirmation(at, again = false) }
                // nobody may be looking at the screen: do not leave it hanging
                handsFree -> say(at, "Resposta não enviada.") { close() }
                // the buttons are still there
                else -> audio.stop()
            }
        }
        listen(at, false, {
            when (parseReplyAnswer(it)) {
                ReplyAnswer.SEND -> confirmSend()
                ReplyAnswer.REPEAT -> dictate()
                ReplyAnswer.CANCEL -> close()
                ReplyAnswer.UNKNOWN -> unclear()
            }
        }, { unclear() })
    }

    fun confirmSend() {
        val message = shown ?: return
        if (phase != TalkPhase.CONFIRMING || reply.isBlank()) return
        audio.hush()
        if (send(message, reply)) {
            val at = enter(TalkPhase.SENT)
            onHandled(message)
            say(at, "Enviado.") { close() }
        } else {
            fail("Esta conversa não aceita mais resposta por aqui. Responda no ${message.appName}.")
        }
    }

    private fun fail(reason: String) {
        val at = enter(TalkPhase.FAILED)
        problem = reason
        if (handsFree) say(at, reason) { close() } else audio.stop()
    }

    /** Done with this conversation: it leaves the list. */
    fun dismiss() {
        val message = shown
        close()
        if (message != null) onHandled(message)
    }

    /** Back to the card with its buttons. */
    private fun rest() {
        step++
        phase = null
        audio.stop()
    }

    /** Takes the card away; the conversation goes on waiting on the home screen. */
    fun close() {
        rest()
        shown = null
    }

    private companion object {
        const val FRESH_MS = 60_000L
    }
}
