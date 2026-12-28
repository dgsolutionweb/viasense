package com.scanner.obd.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RealMediaInfo(
    val hasActiveSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val albumArt: Bitmap? = null,
)

class MediaSessionBridge : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshFromSessions(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        val appName = messagingAppName(sbn.packageName) ?: return
        when (val parsed = parseMessageNotification(sbn, appName)) {
            is ParsedNotification.Incoming -> {
                sbn.notification?.let(::replyActionOf)?.let { replies[sbn.key] = it }
                inbox.post(parsed.message)
            }
            ParsedNotification.Answered -> inbox.remove(sbn.key)
            null -> Unit
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        // the reply action is kept: an answer may be halfway through
        sbn?.let { inbox.remove(it.key) }
    }

    private fun messagingAppName(pkg: String): String? = when (pkg) {
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "org.telegram.messenger" -> "Telegram"
        "com.google.android.apps.messaging" -> "SMS"
        "com.facebook.orca" -> "Messenger"
        "org.thoughtcrime.securesms" -> "Signal"
        else -> null
    }

    companion object {
        private val _media = MutableStateFlow(RealMediaInfo())
        val media: StateFlow<RealMediaInfo> = _media.asStateFlow()

        val inbox = MessageInbox()
        private val replies = java.util.concurrent.ConcurrentHashMap<String, ReplyAction>()

        /** Answers through the messaging app's own notification. False when that is no longer possible. */
        fun reply(context: Context, message: IncomingMessage, text: String): Boolean =
            replies[message.chat]?.send(context, text) ?: false

        fun hasNotificationAccess(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            return flat.contains(context.packageName)
        }

        /** Sessions of other apps; ours is left out, as the app shows its own players itself. */
        private fun otherSession(context: Context): MediaController? {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val others = msm.getActiveSessions(ComponentName(context, MediaSessionBridge::class.java))
                .filter { it.packageName != context.packageName }
            return others.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: others.firstOrNull()
        }

        /** Sends a media key code straight to the app being shown. False when there is no access to it. */
        fun control(context: Context, keyCode: Int): Boolean = runCatching {
            if (!hasNotificationAccess(context)) return false
            val session = otherSession(context) ?: return false
            val controls = session.transportControls
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> controls.skipToNext()
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> controls.skipToPrevious()
                else -> if (session.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
            }
            true
        }.getOrDefault(false)

        fun refreshFromSessions(context: Context) {
            if (!hasNotificationAccess(context)) {
                _media.value = RealMediaInfo(hasActiveSession = false)
                return
            }
            try {
                val active = otherSession(context)

                if (active == null) {
                    _media.value = RealMediaInfo(hasActiveSession = false)
                    return
                }
                val meta = active.metadata
                val state = active.playbackState
                val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
                val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                val position = state?.position ?: 0L
                val playing = state?.state == PlaybackState.STATE_PLAYING
                val appLabel = when (active.packageName) {
                    "com.spotify.music" -> "Spotify"
                    "com.google.android.apps.youtube.music" -> "YouTube Music"
                    "com.google.android.youtube" -> "YouTube"
                    "deezer.android.app" -> "Deezer"
                    else -> "Mídia do celular"
                }

                _media.value = RealMediaInfo(
                    hasActiveSession = title.isNotBlank(),
                    title = title,
                    artist = listOf(artist, appLabel).filter { it.isNotBlank() }.joinToString(" · "),
                    packageName = active.packageName,
                    isPlaying = playing,
                    positionMs = position.coerceAtLeast(0L),
                    durationMs = duration.coerceAtLeast(0L),
                    albumArt = art,
                )
            } catch (_: SecurityException) {
                _media.value = RealMediaInfo(hasActiveSession = false)
            } catch (_: Exception) {
                _media.value = RealMediaInfo(hasActiveSession = false)
            }
        }
    }
}
