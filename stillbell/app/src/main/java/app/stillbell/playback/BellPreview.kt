package app.stillbell.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.stillbell.core.Bell
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets the user hear a bell while choosing. A bell that is still ringing fades out instead of being cut. */
class BellPreview(private val context: Context) {
    // Outlives the screen that owns it by the length of a fade.
    private val scope = MainScope()
    private var player: Player? = null
    private var job: Job? = null

    fun play(bell: Bell) {
        val previous = job
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            fadeOut()
            val player = player ?: previewPlayer(context).also { player = it }
            player.setMediaItem(MediaItem.fromUri(bell.uri(context)))
            player.volume = 1f
            player.prepare()
            player.play()
        }
    }

    fun stop() {
        val previous = job
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            fadeOut()
            player?.release()
            player = null
        }
    }

    private suspend fun fadeOut() = withContext(NonCancellable) {
        val player = player?.takeIf { it.isPlaying } ?: return@withContext
        repeat(FADE_STEPS) { step ->
            player.volume = 1f - (step + 1f) / FADE_STEPS
            delay(FADE_STEP_MS)
        }
        player.stop()
    }

    private companion object {
        const val FADE_STEPS = 20
        const val FADE_STEP_MS = 12L
    }
}
