package app.stillbell.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.stillbell.R
import app.stillbell.core.SessionPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/** A sit in progress, as seen from the UI. */
data class RunningSit(val plan: SessionPlan, val positionMs: Long, val paused: Boolean)

/** What the UI needs from the playback service. An interface so that screens can be tested without it. */
interface SitControls {
    /** The sit in progress, or null. Connected to the service only while collected. */
    val running: Flow<RunningSit?>
    suspend fun start(plan: SessionPlan)
    suspend fun pause()
    suspend fun resume()
    suspend fun stop()
}

class SitClient(private val context: Context) : SitControls {

    private val connected = MutableStateFlow<MediaController?>(null)

    override val running: Flow<RunningSit?> = callbackFlow {
        val token = SessionToken(context, ComponentName(context, SitService::class.java))
        val controller = MediaController.Builder(context, token).buildAsync().await()
        fun publish() {
            trySend(controller.runningSit())
        }
        val playing = MutableStateFlow(controller.isPlaying)
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing.value = player.isPlaying
                publish()
            }
        }
        controller.addListener(listener)
        connected.value = controller
        publish()
        launch {
            playing.collect { isPlaying ->
                while (isPlaying && playing.value) {
                    publish()
                    delay(TICK_MS)
                }
            }
        }
        awaitClose {
            connected.value = null
            controller.release()
        }
    }.conflate().distinctUntilChanged().flowOn(Dispatchers.Main.immediate)

    override suspend fun start(plan: SessionPlan) = withController {
        val minutes = (plan.sitMs / 60_000).toInt()
        val metadata = MediaMetadata.Builder()
            .setTitle(context.resources.getQuantityString(R.plurals.notification_title, minutes, minutes))
            .setArtist(context.getString(R.string.app_name))
            .build()
        setMediaItem(MediaItem.Builder().setMediaId(plan.encode()).setMediaMetadata(metadata).build())
        prepare()
        play()
    }

    override suspend fun pause() = withController { pause() }

    override suspend fun resume() = withController { play() }

    override suspend fun stop() = withController {
        stop()
        clearMediaItems()
    }

    private suspend fun withController(block: MediaController.() -> Unit) =
        connected.filterNotNull().first().block()

    private fun MediaController.runningSit(): RunningSit? {
        val plan = currentMediaItem?.let { SessionPlan.decode(it.mediaId) } ?: return null
        if (playbackState == Player.STATE_ENDED) return null
        return RunningSit(plan, currentPosition, paused = !playWhenReady)
    }

    private companion object {
        const val TICK_MS = 200L
    }
}
