package dev.azm.grabby.data

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Minimal playback for the Now Playing screen. */
class AudioPlayer {

    private var player: MediaPlayer? = null

    var path by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var durationMs by mutableStateOf(0)
        private set
    var positionMs by mutableStateOf(0)
        private set

    fun open(context: Context, file: String) {
        if (path == file && player != null) { resume(); return }
        release()
        runCatching {
            player = MediaPlayer().apply {
                // Works for both a content:// entry and a plain file path.
                if (file.startsWith("content://")) setDataSource(context, Uri.parse(file))
                else setDataSource(file)
                prepare()
                setOnCompletionListener { this@AudioPlayer.playing = false }
                start()
            }
            path = file
            durationMs = player?.duration ?: 0
            playing = true
        }
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
    }

    private fun resume() { player?.start(); playing = true }

    fun seekTo(fraction: Float) {
        val p = player ?: return
        p.seekTo((fraction.coerceIn(0f, 1f) * durationMs).toInt())
        positionMs = p.currentPosition
    }

    /** Called on a timer while the player screen is visible. */
    fun syncPosition() {
        positionMs = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        playing = false
        positionMs = 0
        durationMs = 0
    }
}
