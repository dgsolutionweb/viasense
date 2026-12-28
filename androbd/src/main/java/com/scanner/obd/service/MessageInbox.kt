package com.scanner.obd.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChatLine(val sender: String, val text: String, val atMs: Long)

/** What is still unanswered in one conversation of a messaging app. */
data class IncomingMessage(
    val chat: String,
    val appName: String,
    val lines: List<ChatLine>,
    /** name of the group, empty when talking to one person */
    val group: String = "",
    val canReply: Boolean = false,
) {
    val sender: String get() = lines.last().sender
    val atMs: Long get() = lines.last().atMs
    val id: String get() = "$chat@$atMs"
    /** who an answer goes to */
    val title: String get() = group.ifEmpty { sender }
    val text: String
        get() = if (lines.map { it.sender }.distinct().size > 1) lines.joinToString("\n") { "${it.sender}: ${it.text}" } else lines.joinToString("\n") { it.text }
}

/** Conversations waiting for the driver, the most recent one last. Kept in memory only. */
class MessageInbox {
    private val _chats = MutableStateFlow<List<IncomingMessage>>(emptyList())
    val chats: StateFlow<List<IncomingMessage>> = _chats.asStateFlow()
    private val handledUntil = HashMap<String, Long>()

    /** Apps post the same notification again and again: only lines not seen yet count. */
    @Synchronized
    fun post(message: IncomingMessage) {
        val before = _chats.value.firstOrNull { it.chat == message.chat }
        val done = handledUntil[message.chat] ?: Long.MIN_VALUE
        val lines = (before?.lines.orEmpty() + message.lines.filter { it.atMs > done }).distinct().sortedBy { it.atMs }.takeLast(MAX_LINES)
        if (lines.isEmpty()) return
        val merged = message.copy(lines = lines)
        if (merged == before) return
        // only something new brings a conversation to the front
        _chats.value = if (before != null && merged.id == before.id) _chats.value.map { if (it.chat == merged.chat) merged else it }
        else _chats.value.filter { it.chat != merged.chat } + merged
    }

    /** Answered or dismissed here: what was on screen does not come back, newer lines do. */
    @Synchronized
    fun handled(message: IncomingMessage) {
        handledUntil[message.chat] = message.atMs
        _chats.value = _chats.value.mapNotNull { chat ->
            if (chat.chat != message.chat) return@mapNotNull chat
            val newer = chat.lines.filter { it.atMs > message.atMs }
            if (newer.isEmpty()) null else chat.copy(lines = newer)
        }
    }

    /** Read or answered in the messaging app itself. */
    @Synchronized
    fun remove(chat: String) {
        _chats.value = _chats.value.filter { it.chat != chat }
    }

    private companion object {
        const val MAX_LINES = 6
    }
}

/** The "reply" button of a notification, which lets a message be answered without opening its app. */
class ReplyAction(private val intent: PendingIntent, private val inputs: Array<RemoteInput>) {
    /** True when the messaging app took the answer; delivering it is then up to that app. */
    fun send(context: Context, text: String): Boolean {
        val filled = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle().apply { inputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, text) } }
        RemoteInput.addResultsToIntent(inputs, filled, results)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) RemoteInput.setResultsSource(filled, RemoteInput.SOURCE_FREE_FORM_INPUT)
        return try {
            intent.send(context, 0, filled)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }
}

fun replyActionOf(notification: Notification): ReplyAction? {
    val actions = notification.actions.orEmpty().toList() + Notification.WearableExtender(notification).actions
    return actions.firstNotNullOfOrNull { action ->
        val inputs = action.remoteInputs?.takeIf { all -> all.any { it.allowFreeFormInput } } ?: return@firstNotNullOfOrNull null
        action.actionIntent?.let { ReplyAction(it, inputs) }
    }
}

sealed interface ParsedNotification {
    data class Incoming(val message: IncomingMessage) : ParsedNotification
    /** the last word was ours: nothing is waiting any more */
    data object Answered : ParsedNotification
}

private val COUNT_SUFFIX = Regex("""\s*\(\d+ [^)]*\)$""")

/** The conversation in a notification, or null when it is not one (summary, call, backup...). */
fun parseMessageNotification(sbn: StatusBarNotification, appName: String): ParsedNotification? {
    val notification = sbn.notification ?: return null
    val canReply = replyActionOf(notification) != null
    if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 && !canReply) return null
    if (notification.category == Notification.CATEGORY_CALL) return null

    val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
    if (style != null && style.messages.isNotEmpty()) {
        val me = style.user.name?.toString()
        fun mine(m: NotificationCompat.MessagingStyle.Message): Boolean {
            val person = m.person ?: return true
            return (person.key != null && person.key == style.user.key) || (person.key == null && person.name?.toString() == me)
        }
        val waiting = style.messages.takeLastWhile { !mine(it) }
        if (waiting.isEmpty()) return ParsedNotification.Answered
        val group = if (style.isGroupConversation) style.conversationTitle?.toString()?.replace(COUNT_SUFFIX, "")?.trim().orEmpty() else ""
        val lines = waiting.mapNotNull { m ->
            val sender = m.person?.name?.toString()?.trim().orEmpty()
            val text = m.text?.toString()?.trim().orEmpty()
            if (sender.isEmpty() || text.isEmpty()) null else ChatLine(sender, text, m.timestamp)
        }
        if (lines.isEmpty()) return null
        return ParsedNotification.Incoming(IncomingMessage(sbn.key, appName, lines, group, canReply))
    }

    if (!canReply && notification.category != Notification.CATEGORY_MESSAGE) return null
    val sender = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.replace(COUNT_SUFFIX, "")?.trim().orEmpty()
    val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    if (sender.isEmpty() || text.isEmpty()) return null
    val at = notification.`when`.takeIf { it > 0 } ?: sbn.postTime
    return ParsedNotification.Incoming(IncomingMessage(sbn.key, appName, listOf(ChatLine(sender, text, at)), canReply = canReply))
}
