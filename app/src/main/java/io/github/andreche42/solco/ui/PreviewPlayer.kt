package io.github.andreche42.solco.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Previews
import io.github.andreche42.solco.data.Track
import io.github.andreche42.solco.solco
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The track whose preview was asked for, and what came of it. */
data class Listening(val trackId: Long, val phase: Phase, val page: String? = null) {
    enum class Phase { LOADING, PLAYING, NONE, FAILED }

    val active get() = phase == Phase.LOADING || phase == Phase.PLAYING
}

/** Plays one preview at a time, straight from the network: nothing is saved. */
class PreviewPlayer(private val context: Context, private val previews: Previews, private val scope: CoroutineScope) {
    var listening by mutableStateOf<Listening?>(null)
        private set

    /** From 0 to 1. */
    var progress by mutableFloatStateOf(0f)
        private set

    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) stop() }
        .build()
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stop()
    }
    private var player: MediaPlayer? = null
    private var work: Job? = null

    fun play(album: Album, track: Track) {
        stop()
        listening = Listening(track.id, Listening.Phase.LOADING)
        work = scope.launch {
            try {
                val preview = previews.of(album, track)
                if (preview == null) listening = Listening(track.id, Listening.Phase.NONE)
                else stream(track.id, preview.audio, preview.page)
            } catch (e: IOException) {
                fail(track.id, e.toString())
            }
        }
    }

    private fun stream(id: Long, url: String, page: String?) {
        val player = MediaPlayer().also { this.player = it }
        player.setAudioAttributes(attributes)
        player.setOnPreparedListener {
            // Refused during a call, for example.
            if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return@setOnPreparedListener stop()
            ContextCompat.registerReceiver(
                context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            it.start()
            listening = Listening(id, Listening.Phase.PLAYING, page)
            work = scope.launch {
                while (isActive) {
                    progress = it.currentPosition.toFloat() / it.duration.coerceAtLeast(1)
                    delay(100)
                }
            }
        }
        player.setOnCompletionListener { stop() }
        player.setOnErrorListener { _, what, extra -> fail(id, "error $what $extra"); true }
        player.setDataSource(url)
        player.prepareAsync()
    }

    private fun fail(id: Long, why: String) {
        Log.w("Solco", "No preview: $why")
        stop()
        listening = Listening(id, Listening.Phase.FAILED)
    }

    fun stop() {
        work?.cancel()
        work = null
        if (listening?.phase == Listening.Phase.PLAYING) {
            context.unregisterReceiver(unplugged)
            audio.abandonAudioFocusRequest(focus)
        }
        player?.release()
        player = null
        listening = null
        progress = 0f
    }
}

/** A player that falls silent when its page, or the whole app, goes away. */
@Composable
fun rememberPreviewPlayer(): PreviewPlayer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { PreviewPlayer(context.applicationContext, context.solco.previews, scope) }
    LifecycleStartEffect(player) { onStopOrDispose { player.stop() } }
    return player
}
