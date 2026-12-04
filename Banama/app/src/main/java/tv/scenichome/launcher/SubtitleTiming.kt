package tv.scenichome.launcher

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator

@OptIn(UnstableApi::class)
internal class SubtitleTimingSource(source: MediaSource, private val delaysMs: () -> Map<String, Long>) :
    WrappingMediaSource(source) {
    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        Period(super.createPeriod(id, allocator, startPositionUs), delaysMs)

    override fun releasePeriod(mediaPeriod: MediaPeriod) = super.releasePeriod((mediaPeriod as Period).child)

    private class Period(val child: MediaPeriod, val delaysMs: () -> Map<String, Long>) : MediaPeriod by child {
        override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) = child.prepare(object : MediaPeriod.Callback {
            override fun onPrepared(mediaPeriod: MediaPeriod) = callback.onPrepared(this@Period)
            override fun onContinueLoadingRequested(source: MediaPeriod) = callback.onContinueLoadingRequested(this@Period)
        }, positionUs)

        override fun selectTracks(selections: Array<out ExoTrackSelection?>, mayRetainStreamFlags: BooleanArray,
            streams: Array<SampleStream?>, streamResetFlags: BooleanArray, positionUs: Long): Long {
            val children = Array(streams.size) { i -> (streams[i] as? ShiftedSubtitleStream)?.child ?: streams[i] }
            val delays = delaysMs()
            val offsetsUs = LongArray(selections.size) { i ->
                val selection = selections[i]
                if (selection?.trackGroup?.type == C.TRACK_TYPE_TEXT) {
                    val format = selection.selectedFormat
                    (delays[subtitlePreferenceKey(format.language, format.label.orEmpty())] ?: 0L) * 1000
                } else 0L
            }
            // A delayed cue can already be on screen when the text stream reopens, even while paused.
            val prerollUs = offsetsUs.indices.maxOf { i ->
                if (children[i] == null || !mayRetainStreamFlags[i]) offsetsUs[i] else 0L
            }.coerceAtLeast(0)
            val readFromUs = (positionUs - prerollUs).coerceAtLeast(0)
            val start = child.selectTracks(selections, mayRetainStreamFlags, children, streamResetFlags, readFromUs)
            for (i in streams.indices) {
                val stream = children[i]
                val previous = streams[i] as? ShiftedSubtitleStream
                streams[i] = when {
                    stream == null || offsetsUs[i] == 0L -> stream
                    previous?.child === stream && previous.delayUs == offsetsUs[i] -> previous
                    else -> ShiftedSubtitleStream(stream, offsetsUs[i])
                }
            }
            return if (start == readFromUs) positionUs else start
        }
    }
}

@OptIn(UnstableApi::class)
internal class ShiftedSubtitleStream(val child: SampleStream, val delayUs: Long) : SampleStream by child {
    override fun readData(holder: FormatHolder, buffer: DecoderInputBuffer, flags: Int): Int {
        val result = child.readData(holder, buffer, flags)
        // Let the renderer read delayed cues by their original time so subtitles cannot extend the movie.
        if (result == C.RESULT_BUFFER_READ && !buffer.isEndOfStream &&
            (delayUs < 0 || flags and SampleStream.FLAG_PEEK == 0)) buffer.timeUs += delayUs
        return result
    }

    override fun skipData(positionUs: Long) = child.skipData((positionUs - delayUs).coerceAtLeast(0))
}
