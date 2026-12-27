package com.scanner.obd.ui

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.scanner.obd.service.PlayerService

@Immutable
data class LocalPlayback(
    val hasTrack: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val uri: Uri? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
)

/** The screen's handle on [PlayerService]. */
class PlayerHub(private val context: Context) {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    var playback by mutableStateOf(LocalPlayback())
        private set

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlayerService::class.java))
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending
        pending.addListener(
            {
                controller = runCatching { pending.get() }.getOrNull()
                controller?.addListener(
                    object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) = refresh()
                    },
                )
                refresh()
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun release() {
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }

    /** Position does not raise events; the screen polls while it shows a progress bar. */
    fun refresh() {
        val player = controller ?: return
        val item = player.currentMediaItem
        playback = LocalPlayback(
            hasTrack = item != null,
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            artist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            uri = item?.mediaId?.let(Uri::parse),
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.coerceAtLeast(0L),
            shuffle = player.shuffleModeEnabled,
        )
    }

    fun play(queue: List<LocalMedia>, startIndex: Int) {
        val player = controller ?: return
        val items = queue.map { track ->
            MediaItem.Builder()
                .setMediaId(track.uri.toString())
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).build(),
                )
                .build()
        }
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
    }

    fun toggle() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun pause() {
        controller?.pause()
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun seekTo(fraction: Float) {
        controller?.let { if (it.duration > 0) it.seekTo((it.duration * fraction).toLong()) }
    }
}
