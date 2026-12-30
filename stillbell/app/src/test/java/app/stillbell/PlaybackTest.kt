package app.stillbell

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeClock
import androidx.media3.test.utils.robolectric.CapturingRenderersFactory
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import app.stillbell.core.Bell
import app.stillbell.core.SessionPlan
import app.stillbell.playback.SitMediaSourceFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Plays whole sits on the real player against a simulated clock. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class PlaybackTest {
    @get:Rule
    val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    @Test
    fun `a sit plays through as one item of exactly the planned length`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val clock = FakeClock.Builder().setIsAutoAdvancing(true).build()
        val player = ExoPlayer.Builder(context, CapturingRenderersFactory(context, clock), SitMediaSourceFactory(context))
            .setClock(clock)
            .build()
        val plan = SessionPlan(
            sitMs = 5 * 60_000, warmUpMs = 10_000, intervalMs = 120_000,
            startBell = Bell.LargeBowl, intervalBell = Bell.Chime, endBell = Bell.DeepGong,
        )
        player.setMediaItem(MediaItem.Builder().setMediaId(plan.encode()).build())
        player.prepare()
        TestPlayerRunHelper.runUntilPlaybackState(player, Player.STATE_READY)

        assertEquals(1, player.currentTimeline.windowCount)
        assertEquals(plan.segments.size, player.currentTimeline.periodCount)

        player.play()
        // This is five minutes of audio, and the default limit of ten seconds is tight on a busy computer.
        TestPlayerRunHelper.advance(player).withTimeoutMs(60_000).untilState(Player.STATE_ENDED)
        assertNull(player.playerError)
        assertEquals(plan.totalMs, player.duration)
        // It played to the end. The position is an estimate between two clock readings, unlike the duration.
        // This sink takes audio as fast as it comes, so it says nothing about real time. Check that on a device.
        assertEquals(plan.totalMs.toDouble(), player.currentPosition.toDouble(), 50.0)
        player.release()
    }
}
