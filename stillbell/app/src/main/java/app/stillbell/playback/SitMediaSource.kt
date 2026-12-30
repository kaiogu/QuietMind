package app.stillbell.playback

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ConcatenatingMediaSource2
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.flac.FlacExtractor
import app.stillbell.core.Bell
import app.stillbell.core.Segment
import app.stillbell.core.SessionPlan

val BELL_AUDIO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION)
    .build()

fun Bell.uri(context: Context): Uri = Uri.Builder()
    .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
    .authority(context.packageName)
    .path(audio.toString())
    .build()

/** Turns a media item whose id is an encoded [SessionPlan] into one gapless stream of silence and bells. */
@OptIn(UnstableApi::class)
class SitMediaSourceFactory(private val context: Context) : MediaSource.Factory {

    private val bells = flacSources(context)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val plan = requireNotNull(SessionPlan.decode(mediaItem.mediaId)) { "Not a session plan" }
        return ConcatenatingMediaSource2.Builder()
            .setMediaItem(mediaItem)
            .apply { plan.segments.forEach { add(source(it), it.durationMs) } }
            .build()
    }

    private fun source(segment: Segment): MediaSource = when (segment) {
        is Segment.Silence -> SilenceMediaSource(segment.durationMs * 1000)
        is Segment.Ring -> bells.createMediaSource(MediaItem.fromUri(segment.bell.uri(context)))
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER)
    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = this
    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = this
}

/** Bells are audio only, so the players carry no video, text or metadata renderers. */
@OptIn(UnstableApi::class)
private fun audioOnly(context: Context) = RenderersFactory { handler, _, audioListener, _, _ ->
    arrayOf<Renderer>(
        MediaCodecAudioRenderer(
            context, MediaCodecSelector.DEFAULT, handler, audioListener, DefaultAudioSink.Builder(context).build(),
        ),
    )
}

@OptIn(UnstableApi::class)
private fun flacSources(context: Context) =
    ProgressiveMediaSource.Factory(
        DefaultDataSource.Factory(context),
        ExtractorsFactory { arrayOf(FlacExtractor()) },
    )

@OptIn(UnstableApi::class)
fun previewPlayer(context: Context): ExoPlayer =
    ExoPlayer.Builder(context, audioOnly(context), flacSources(context))
        .setAudioAttributes(BELL_AUDIO, /* handleAudioFocus = */ false)
        .build()

@OptIn(UnstableApi::class)
fun sitPlayer(context: Context): ExoPlayer =
    ExoPlayer.Builder(context, audioOnly(context), SitMediaSourceFactory(context))
        // Focus is requested per bell instead (see SitService): silence has no business pausing someone's music.
        .setAudioAttributes(BELL_AUDIO, /* handleAudioFocus = */ false)
        // Left at its default of not pausing when headphones disconnect. A flat headphone battery would
        // otherwise stop the timer without a sound, and the end bell would never come.
        .setHandleAudioBecomingNoisy(false)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
