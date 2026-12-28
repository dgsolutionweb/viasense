package com.scanner.obd

import com.scanner.obd.service.ChatLine
import com.scanner.obd.service.IncomingMessage
import com.scanner.obd.service.MessageInbox
import com.scanner.obd.ui.MessageTalk
import com.scanner.obd.ui.ReplyAnswer
import com.scanner.obd.ui.TalkAudio
import com.scanner.obd.ui.TalkPhase
import com.scanner.obd.ui.parseReplyAnswer
import com.scanner.obd.ui.speakable
import com.scanner.obd.ui.spokenMessage
import com.scanner.obd.ui.wantsToReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageTalkTest {
    private fun msg(chat: String = "maria", at: Long = 1000, text: String = "Cadê você?", group: String = "", sender: String = "Maria") =
        IncomingMessage(chat, "WhatsApp", listOf(ChatLine(sender, text, at)), group, canReply = true)

    private class FakeAudio : TalkAudio {
        val said = mutableListOf<String>()
        var spoken: (() -> Unit)? = null
        var hear: ((String) -> Unit)? = null
        var fail: ((String) -> Unit)? = null
        var stops = 0
        override val heard = ""
        override val level = 0f
        override var canListen = true
        override fun say(text: String, then: () -> Unit) { said += text; spoken = then }
        override fun listen(longSentence: Boolean, onHeard: (String) -> Unit, onFail: (String) -> Unit) { hear = onHeard; fail = onFail }
        override fun hush() = Unit
        override fun stop() { stops++ }
        fun endSpeech() = spoken!!.also { spoken = null }()
        fun user(text: String) = hear!!.also { hear = null }(text)
        fun silence() = fail!!.also { fail = null }("Não entendi. Tente de novo.")
    }

    private val audio = FakeAudio()
    private val sent = mutableListOf<Pair<String, String>>()
    private val handled = mutableListOf<String>()
    private var accepts = true
    private val talk = MessageTalk(audio, { m, t -> accepts.also { if (it) sent += m.title to t } }, { handled += it.chat }, now = { 2000 })

    @Test fun onlyPlainConsentSends() {
        for (yes in listOf("enviar", "Pode enviar", "sim, manda", "ok", "Sim, pode mandar a mensagem", "enviar para ela")) assertEquals(yes, ReplyAnswer.SEND, parseReplyAnswer(yes))
        for (no in listOf("não", "não envia", "cancelar", "deixa pra lá")) assertEquals(no, ReplyAnswer.CANCEL, parseReplyAnswer(no))
        for (again in listOf("repetir", "de novo", "não, repete")) assertEquals(again, ReplyAnswer.REPEAT, parseReplyAnswer(again))
        for (talk in listOf("manda um beijo pra ela", "sim mas fala que atrasei", "", "vira à direita", "pode")) assertEquals(talk, ReplyAnswer.UNKNOWN, parseReplyAnswer(talk))
    }

    @Test fun wantsToReply() {
        assertEquals(true, wantsToReply("quero sim"))
        assertEquals(true, wantsToReply("responder para ela"))
        assertEquals(false, wantsToReply("agora não quero"))
        assertNull(wantsToReply("depois"))
    }

    @Test fun answersByTouchAndVoice() {
        talk.answer(msg())
        assertEquals(TalkPhase.DICTATING, talk.phase)
        audio.user("chego em dez minutos")
        assertEquals("Enviar para Maria: Chego em dez minutos?", audio.said.last())
        assertTrue(sent.isEmpty())
        audio.endSpeech()
        audio.user("enviar")
        assertEquals(listOf("Maria" to "Chego em dez minutos"), sent)
        assertEquals(listOf("maria"), handled)
        audio.endSpeech()
        assertNull(talk.phase)
        assertNull(talk.shown)
    }

    @Test fun nothingIsSentWithoutConfirmation() {
        talk.answer(msg())
        audio.user("oi")
        audio.endSpeech()
        audio.user("vira à direita ali")
        audio.endSpeech()
        audio.silence()
        assertTrue(sent.isEmpty())
        // by touch the buttons stay
        assertEquals(TalkPhase.CONFIRMING, talk.phase)
        talk.confirmSend()
        talk.confirmSend()
        assertEquals(1, sent.size)
    }

    @Test fun repeatStartsTheSentenceAgain() {
        talk.answer(msg())
        audio.user("errado")
        audio.endSpeech()
        audio.user("repetir")
        assertEquals(TalkPhase.DICTATING, talk.phase)
        audio.user("certo agora")
        assertEquals("Certo agora", talk.reply)
        talk.close()
        assertTrue(sent.isEmpty() && handled.isEmpty())
    }

    @Test fun lateCallbacksOfAClosedCardDoNothing() {
        talk.answer(msg())
        audio.user("oi")
        audio.endSpeech()
        val late = audio.hear!!
        talk.close()
        late("enviar")
        assertTrue(sent.isEmpty())
        assertNull(talk.phase)
    }

    @Test fun handsFreeFromArrivalToSent() {
        assertTrue(talk.readArrivals(listOf(msg()), clear = true))
        assertEquals("Mensagem de Maria: Cadê você?", audio.said.last())
        audio.endSpeech()
        assertEquals("Quer responder?", audio.said.last())
        audio.endSpeech()
        audio.user("sim")
        audio.endSpeech()
        audio.user("tô chegando")
        audio.endSpeech()
        audio.user("pode enviar")
        assertEquals(listOf("Maria" to "Tô chegando"), sent)
    }

    @Test fun handsFreeGivesUpInSilenceWithoutSending() {
        talk.readArrivals(listOf(msg()), clear = true)
        audio.endSpeech(); audio.endSpeech(); audio.user("sim"); audio.endSpeech(); audio.user("oi")
        audio.endSpeech(); audio.silence(); audio.endSpeech(); audio.silence()
        assertEquals("Resposta não enviada.", audio.said.last())
        audio.endSpeech()
        assertNull(talk.phase)
        assertTrue(sent.isEmpty())
    }

    @Test fun arrivalsAreReadOnceAndWaitTheirTurn() {
        assertFalse(talk.readArrivals(listOf(msg()), clear = false))
        assertTrue(audio.said.isEmpty())
        talk.readArrivals(listOf(msg()), clear = true)
        talk.close()
        assertTrue(talk.readArrivals(listOf(msg()), clear = true))
        assertEquals(1, audio.said.size)
        // only the new line is read
        val more = msg().copy(lines = msg().lines + ChatLine("Maria", "Alô?", 1500))
        talk.readArrivals(listOf(more), clear = true)
        assertEquals("Mensagem de Maria: Alô?", audio.said.last())
        talk.close()
        // older than a minute: arrived with the app closed
        assertTrue(talk.readArrivals(listOf(msg("ana", at = -70_000)), clear = true))
        assertEquals(2, audio.said.size)
    }

    @Test fun aNewMessageDoesNotChangeWhoGetsTheAnswer() {
        talk.answer(msg())
        talk.update(listOf(msg(), msg("ana", 1900, sender = "Ana")))
        audio.user("oi")
        talk.confirmSend()
        assertEquals("Maria", sent.single().first)
        talk.close()
        talk.update(listOf(msg("ana", 1900, sender = "Ana")))
        assertEquals("ana", talk.shown?.chat)
    }

    @Test fun refusedReplyIsReported() {
        accepts = false
        talk.answer(msg())
        audio.user("oi")
        talk.confirmSend()
        assertEquals(TalkPhase.FAILED, talk.phase)
        assertTrue(handled.isEmpty())
    }

    @Test fun groupsAreNamedBeforeSending() {
        talk.answer(msg(group = "Família"))
        audio.user("oi")
        assertEquals("Enviar para o grupo Família: Oi?", audio.said.last())
    }

    @Test fun textIsMadeForTheEar() {
        assertEquals("olha um link", speakable("olha https://exemplo.com/a?b=1 😀👍🏽"))
        assertEquals("um emoji", speakable("❤️"))
        assertEquals("25° aqui", speakable("25° aqui"))
        assertEquals("Maria, mandou um áudio, que só toca no WhatsApp", spokenMessage(msg(text = "🎤 Mensagem de voz (0:12)")))
        val group = msg(group = "Família").copy(lines = listOf(ChatLine("Ana", "oi", 1), ChatLine("Beto", "opa", 2)))
        assertEquals("No grupo Família. Ana: oi. Beto: opa", spokenMessage(group))
    }

    @Test fun inboxKeepsConversationsApart() {
        val inbox = MessageInbox()
        inbox.post(msg()); inbox.post(msg("ana", 1100)); inbox.post(msg())
        assertEquals(listOf("maria", "ana"), inbox.chats.value.map { it.chat })
        inbox.post(msg(at = 1200, text = "Alô?"))
        assertEquals(listOf("ana", "maria"), inbox.chats.value.map { it.chat })
        val maria = inbox.chats.value.last()
        assertEquals("Cadê você?\nAlô?", maria.text)
        inbox.post(msg(at = 1300, text = "Oi"))
        inbox.handled(maria)
        assertEquals("Oi", inbox.chats.value.last().text)
        // the app posts the old notification again
        inbox.post(maria)
        assertEquals("Oi", inbox.chats.value.last().text)
        inbox.remove("ana")
        assertEquals(1, inbox.chats.value.size)
    }
}
