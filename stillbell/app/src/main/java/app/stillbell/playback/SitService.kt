package app.stillbell.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.getSystemService
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSessionService
import app.stillbell.MainActivity
import app.stillbell.R
import app.stillbell.core.SessionPlan
import app.stillbell.data.SitRecorder
import app.stillbell.graph
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Plays a sit in the foreground, so it keeps time with the screen off, and records it when it ends. */
@OptIn(UnstableApi::class)
class SitService : MediaSessionService() {

    private val scope = MainScope()
    private val recorder: SitRecorder get() = graph.recorder
    private val doNotDisturb: DoNotDisturb get() = graph.doNotDisturb
    private lateinit var player: ExoPlayer
    private lateinit var focus: BellFocus
    private var session: MediaSession? = null
    private var clockJob: Job? = null

    /** The sit on the player, and how much of its timeline has been dealt with. */
    private var plan: SessionPlan? = null
    private var handledMs = -1L

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(SitNotification(this).apply { setSmallIcon(R.drawable.ic_bowl) })
        player = sitPlayer(this).apply { addListener(PlayerEvents()) }
        focus = BellFocus(checkNotNull(getSystemService<AudioManager>()))
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        // No intent: the app died during a sit and the system brought the service back. The sit is gone, and leaving
        // now takes its notification along.
        if (intent == null && player.mediaItemCount == 0) stopSelf()
        return result
    }

    override fun onDestroy() {
        rest()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // After a jump within a sit the player can report that the item "repeats". That is not a new sit.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            rest()
            plan = mediaItem?.let { SessionPlan.decode(it.mediaId) }
            handledMs = -1
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Also turns false when the audio stutters. The sit goes on through that; only a pause stops it.
            if (isPlaying && clockJob?.isActive != true) clockJob = scope.launch { sit() }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) return
            rest()
            plan?.let { sitting ->
                val sat = sitting.satMs(player.currentPosition)
                scope.launch { recorder.progress(sat) }
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) finish()
        }

        override fun onPlayerError(error: PlaybackException) {
            // Whatever went wrong with the audio, the time already sat still counts.
            val sat = plan?.satMs(player.currentPosition) ?: return
            plan = null
            scope.launch {
                recorder.keep(sat)
                shutDown()
            }
        }
    }

    private suspend fun sit() = coroutineScope {
        graph.reminder.dismiss()
        launch { plan?.let { doNotDisturb.begin(it.totalMs - player.currentPosition) } }
        followTimeline()
    }

    /** The sit is paused or over. Whoever walks away from a paused sit can be reached again. */
    private fun rest() {
        clockJob?.cancel()
        focus.release()
        doNotDisturb.end()
    }

    /** Runs from play to pause. Wakes up shortly before each bell and at the start and end of the sit. */
    private suspend fun followTimeline() {
        val startedAt = SystemClock.elapsedRealtime()
        val startedFrom = player.currentPosition
        while (scope.isActive) {
            val plan = plan ?: return
            if (player.isPlaying) {
                // An overloaded phone can starve the audio, which then falls behind. A minute is still a minute.
                val clockMs = startedFrom + SystemClock.elapsedRealtime() - startedAt
                plan.catchUp(player.currentPosition, clockMs)?.let(player::seekTo)
            }
            val now = player.currentPosition
            holdFocusForBells(plan, now)
            if (plan.sitStartMs in (handledMs + 1)..now) recorder.begin(plan)
            if (plan.sitEndMs in (handledMs + 1)..now) recorder.complete(plan.sitMs)
            handledMs = now
            recorder.progress(plan.satMs(now))
            if (!player.isPlaying) {
                // Stuttering right now, so the position says little about when the next bell is due.
                delay(STALL_RECHECK_MS)
                continue
            }
            val next = momentsOf(plan).filter { it > now }.minOrNull() ?: (now + CHECKPOINT_MS)
            delay((next - now).coerceIn(20, CHECKPOINT_MS))
        }
    }

    private fun holdFocusForBells(plan: SessionPlan, now: Long) {
        // Slightly early, so that music from another app has ducked by the time the bell rings.
        if (plan.ringing(now) != null || plan.ringing(now + DUCK_AHEAD_MS) != null) {
            // Refused means a phone call is in progress: stay silent, keep time.
            player.volume = if (focus.acquire()) 1f else 0f
        } else {
            focus.release()
        }
    }

    private fun momentsOf(plan: SessionPlan): List<Long> =
        plan.strikes.flatMap { listOf(it.atMs - DUCK_AHEAD_MS, it.atMs + it.bell.durationMs) } +
            plan.sitStartMs + plan.sitEndMs

    private fun finish() {
        val finished = plan ?: return
        plan = null
        scope.launch {
            recorder.complete(finished.sitMs)
            shutDown()
        }
    }

    private fun shutDown() {
        rest()
        player.stop()
        player.clearMediaItems()
        stopSelf()
    }

    private object SessionCallback : MediaSession.Callback {
        private val commands = ConnectionResult.DEFAULT_PLAYER_COMMANDS.withoutSkipping()

        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<ConnectionResult> {
            val result = ConnectionResult.AcceptedResultBuilder(session, controller)
            if (controller.isTrusted) result.setAvailablePlayerCommands(commands)
            return Futures.immediateFuture(result.build())
        }

        // The items carry everything in their id, so there is nothing to look up.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(mediaItems)
    }

    private companion object {
        const val DUCK_AHEAD_MS = 300L
        const val CHECKPOINT_MS = 15_000L
        const val STALL_RECHECK_MS = 250L
    }
}

/** A sit can be paused from the lock screen or a headset, but not scrubbed or skipped by accident. */
@OptIn(UnstableApi::class)
private fun Player.Commands.withoutSkipping(): Player.Commands = buildUpon()
    .removeAll(
        Player.COMMAND_SEEK_BACK,
        Player.COMMAND_SEEK_FORWARD,
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
        Player.COMMAND_SEEK_TO_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        Player.COMMAND_SET_SPEED_AND_PITCH,
    )
    .build()

/** Up to Android 12 the buttons come from here, and by default they ignore the commands of [MediaSession.Callback]. */
@OptIn(UnstableApi::class)
private class SitNotification(context: Context) : DefaultMediaNotificationProvider(context) {
    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPauseButton: Boolean,
    ): ImmutableList<CommandButton> =
        super.getMediaButtons(session, playerCommands.withoutSkipping(), mediaButtonPreferences, showPauseButton)
}

/** Holds audio focus only while a bell rings. Other apps lower their volume for it and then carry on. */
private class BellFocus(private val audio: AudioManager) {
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setOnAudioFocusChangeListener { }
        .build()
    private var held = false

    fun acquire(): Boolean {
        if (!held) held = audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_FAILED
        return held
    }

    fun release() {
        if (held) audio.abandonAudioFocusRequest(request)
        held = false
    }
}
