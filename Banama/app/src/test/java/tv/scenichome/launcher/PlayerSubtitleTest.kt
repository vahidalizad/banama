package tv.scenichome.launcher

import androidx.media3.common.C
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.SampleStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerSubtitleTest {
    @Test
    fun pickerPinsTheFourCommonChoicesAndSortsOtherTracksByLanguage() {
        val options = listOf(SubtitleOption("es", "Spanish · Castilian"), SubtitleOption("fa", "Persian"),
            SubtitleOption(BILINGUAL_SUBTITLES, "English + Persian"), SubtitleOption("en", "English"),
            SubtitleOption("de", "German"), SubtitleOption(null, "Off"))
        assertEquals(listOf("Off", "English", "Persian", "English + Persian", "German", "Spanish · Castilian"),
            options.sortedWith(subtitleOptionOrder).map(SubtitleOption::label))
        assertEquals(listOf("Off"), subtitleOptions(emptyList()).map(SubtitleOption::label))
    }

    @Test
    fun subtitleOffsetsAdvanceOrDelaySamplesWithoutDelayingEndOfStream() {
        val source = object : SampleStream {
            override fun isReady() = true
            override fun maybeThrowError() = Unit
            override fun readData(holder: FormatHolder, buffer: DecoderInputBuffer, flags: Int): Int {
                buffer.timeUs = 2_000_000
                return C.RESULT_BUFFER_READ
            }
            override fun skipData(positionUs: Long) = 0
        }
        val buffer = DecoderInputBuffer.newNoDataInstance()
        val holder = FormatHolder()
        fun timestamp(delay: Long, flags: Int): Long {
            ShiftedSubtitleStream(source, delay).readData(holder, buffer, flags)
            return buffer.timeUs
        }
        assertEquals(2_500_000L, timestamp(500_000, 0))
        assertEquals(2_000_000L, timestamp(500_000, SampleStream.FLAG_PEEK))
        assertEquals(1_500_000L, timestamp(-500_000, SampleStream.FLAG_PEEK))
        assertEquals(1_500_000L, timestamp(-500_000, 0))
        buffer.addFlag(C.BUFFER_FLAG_END_OF_STREAM)
        assertEquals(2_000_000L, timestamp(500_000, 0))
    }

    @Test
    fun eachMissingLanguageFallsBackIndependently() {
        val fa = Caption("fas", "https://example.com/fa.vtt")
        val en = Caption("eng", "https://example.com/en.vtt")
        val episode = MediaEpisode(1, 1, 1, "", "https://example.com/master.m3u8", listOf(fa, en))
        assertEquals(null, episode.subtitleFallback(listOf("fa", "en"), emptySet()))
        assertEquals(StreamingFallback(listOf(en), false), episode.subtitleFallback(listOf("fa"), emptySet()))
        assertEquals(StreamingFallback(listOf(fa), false), episode.subtitleFallback(listOf("en"), emptySet()))
        assertEquals(StreamingFallback(listOf(fa, en), false), episode.subtitleFallback(emptyList(), emptySet()))
        assertNull(episode.copy(hls = null).subtitleFallback(emptyList(), setOf("fa", "en")))
    }

    @Test
    fun usesNativeHlsRenditionsForLanguagesMissingFromBothTheFileAndSidecars() {
        val fa = Caption("fa", "https://example.com/fa.vtt")
        val episode = MediaEpisode(1, 1, 1, "", "https://example.com/master.m3u8", listOf(fa))
        assertEquals(StreamingFallback(listOf(fa), true), episode.subtitleFallback(emptyList(), setOf("en", "fa")))
        assertEquals(StreamingFallback(emptyList(), true), episode.subtitleFallback(listOf("fa"), setOf("en")))
        assertEquals(StreamingFallback(listOf(fa), false), episode.subtitleFallback(listOf("en"), setOf("fa", "en")))
        assertNull(episode.subtitleFallback(listOf("fa"), setOf("de")))
    }

    @Test
    fun omitsPlaceholderCaptionsWhileKeepingNamedAndLanguageTaggedTracks() {
        assertNull(subtitleDisplayName(null, null))
        assertNull(subtitleDisplayName("und", "Subtitle 1"))
        assertNull(subtitleDisplayName("1", null))
        assertEquals("Persian CC", subtitleDisplayName("und", "Persian CC"))
        assertNotNull(subtitleDisplayName("fa", "Subtitle 1"))
    }

    @Test
    fun languagePreferenceMatchesBothEnglishAndPersianAcrossSources() {
        assertEquals("en", subtitlePreferenceKey("eng", "Track 1"))
        assertEquals("en", subtitlePreferenceKey("en-US", "English CC"))
        assertEquals("en", subtitlePreferenceKey("und", "English (SDH)"))
        assertEquals("fa", subtitlePreferenceKey("per", "Track 2"))
        assertEquals("fa", subtitlePreferenceKey("fas", "Persian"))
        assertEquals("fa", subtitlePreferenceKey("fa_IR", "Farsi"))
        assertEquals("fa", subtitlePreferenceKey(null, "فارسی"))
    }

    @Test
    fun mediumAndDefaultMarginPreserveThePreviousSubtitleLayout() {
        val style = SubtitleStyle()
        assertEquals(SubtitleSize.MEDIUM, style.size)
        assertEquals(.045f, style.size.fraction, 0f)
        assertEquals(SubtitleColor.WHITE, style.color)
        assertEquals(SubtitleBackground.NONE, style.background)
        assertEquals(SubtitleMargin.DEFAULT, style.margin)
        val low = subtitleBottomInsets(1000, 1000, 0, 40, SubtitleMargin.LOW)
        val high = subtitleBottomInsets(1000, 1000, 0, 40, SubtitleMargin.HIGH)
        assertEquals(85f, low.first + (1000 - low.first) * low.second, .1f)
        assertEquals(185f, high.first + (1000 - high.first) * high.second, .1f)
    }

    @Test
    fun positionedCuesGetASmallInsetAndDefaultCuesStayNearTheBottom() {
        val (inset, extra) = subtitleBottomInsets(1080, 1080, 0, 40)
        assertEquals(43, inset)
        assertEquals(129.6f, inset + (1080 - inset) * extra, .1f)
    }

    @Test
    fun controlsOnlyReserveTheSpaceTheyCoverAboveLetterboxing() {
        assertEquals(220 to 0f, subtitleBottomInsets(1080, 800, 320, 40))
        assertEquals(440 to 0f, subtitleBottomInsets(1080, 800, 700, 40))
    }
}
