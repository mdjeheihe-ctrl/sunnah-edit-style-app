package com.example

import com.example.media.BuiltInSfx
import com.example.media.FadeAndGainAudioProcessor
import com.example.media.MotionCardKind
import com.example.media.MotionGraphicsRenderer
import com.example.media.SfxLibrary
import com.example.media.SrtHelper
import com.example.model.SubtitleCue
import com.example.model.VideoFormat
import com.example.model.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioPipelineUnitTest {

    @Test
    fun srtExportAndImportRoundTrip() {
        val original = listOf(
            SubtitleCue(id = "s1", projectId = "p1", startMs = 0L, endMs = 2_450L, text = "Welcome to AI Video Studio."),
            SubtitleCue(id = "s2", projectId = "p1", startMs = 2_600L, endMs = 6_125L, text = "Let us plan every scene.")
        )
        val srt = SrtHelper.exportToSrt(original)
        assertTrue(srt.contains("00:00:00,000 --> 00:00:02,450"))
        assertTrue(srt.contains("00:00:02,600 --> 00:00:06,125"))

        val parsed = SrtHelper.parseFromSrt(srt, projectId = "p1")
        assertEquals(2, parsed.size)
        assertEquals("Welcome to AI Video Studio.", parsed[0].text)
        assertEquals(2_600L, parsed[1].startMs)
        assertEquals(6_125L, parsed[1].endMs)
    }

    @Test
    fun videoFormatDimensionsMatchExpectedRatios() {
        assertEquals(1280, VideoFormat.LANDSCAPE_16_9.widthFor(VideoQuality.HD_720P))
        assertEquals(720, VideoFormat.LANDSCAPE_16_9.heightFor(VideoQuality.HD_720P))
        assertEquals(1080, VideoFormat.PORTRAIT_9_16.widthFor(VideoQuality.FHD_1080P))
        assertEquals(1920, VideoFormat.PORTRAIT_9_16.heightFor(VideoQuality.FHD_1080P))
        assertEquals(1080, VideoFormat.SQUARE_1_1.widthFor(VideoQuality.FHD_1080P))
        assertEquals(1080, VideoFormat.SQUARE_1_1.heightFor(VideoQuality.FHD_1080P))
    }

    @Test
    fun motionGraphicsCardsFormatAndParseAllFourKinds() {
        val lowerFormatted = MotionGraphicsRenderer.formatTemplate(MotionCardKind.LOWER_THIRD, "Maya Lin", "Lead Architect")
        val lower = MotionGraphicsRenderer.parseCard(lowerFormatted)!!
        assertEquals(MotionCardKind.LOWER_THIRD, lower.kind)
        assertEquals("Maya Lin", lower.primary)
        assertEquals("Lead Architect", lower.secondary)

        val statFormatted = MotionGraphicsRenderer.formatTemplate(MotionCardKind.STAT_CALLOUT, "94%", "Retention")
        val stat = MotionGraphicsRenderer.parseCard(statFormatted)!!
        assertEquals(MotionCardKind.STAT_CALLOUT, stat.kind)
        assertEquals("94%", stat.primary)
        assertEquals("Retention", stat.secondary)

        val bulletFormatted = MotionGraphicsRenderer.formatTemplate(MotionCardKind.BULLET_CARD, "", "Fast; Reliable; Mobile-first")
        val bullets = MotionGraphicsRenderer.parseCard(bulletFormatted)!!
        assertEquals(MotionCardKind.BULLET_CARD, bullets.kind)
        assertEquals(listOf("Fast", "Reliable", "Mobile-first"), bullets.bullets)

        val titleFormatted = MotionGraphicsRenderer.formatTemplate(MotionCardKind.TITLE_CARD, "Chapter One", "Origins")
        val title = MotionGraphicsRenderer.parseCard(titleFormatted)!!
        assertEquals(MotionCardKind.TITLE_CARD, title.kind)
        assertEquals("Chapter One", title.primary)
        assertEquals("Origins", title.secondary)

        val plain = MotionGraphicsRenderer.parseCard("Simple caption")!!
        assertEquals(MotionCardKind.LOWER_THIRD, plain.kind)
        assertEquals("Simple caption", plain.primary)
        assertNull(MotionGraphicsRenderer.parseCard("   "))
    }

    @Test
    fun fadeEnvelopeRampsLinearlyAtStartAndEnd() {
        val total = 10_000L
        val fadeIn = 2_000L
        val fadeOut = 2_000L
        assertEquals(0.0f, FadeAndGainAudioProcessor.computeFadeEnvelope(0L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(0.5f, FadeAndGainAudioProcessor.computeFadeEnvelope(1_000L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(1.0f, FadeAndGainAudioProcessor.computeFadeEnvelope(2_000L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(1.0f, FadeAndGainAudioProcessor.computeFadeEnvelope(5_000L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(1.0f, FadeAndGainAudioProcessor.computeFadeEnvelope(8_000L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(0.5f, FadeAndGainAudioProcessor.computeFadeEnvelope(9_000L, total, fadeIn, fadeOut), 0.001f)
        assertEquals(0.0f, FadeAndGainAudioProcessor.computeFadeEnvelope(10_000L, total, fadeIn, fadeOut), 0.001f)
    }

    @Test
    fun sfxLibraryUriRoundTrip() {
        BuiltInSfx.entries.forEach { sfx ->
            val uri = SfxLibrary.sfxUriFor(sfx)
            assertEquals(sfx, SfxLibrary.parseBuiltInSfx(uri))
        }
        assertNull(SfxLibrary.parseBuiltInSfx("https://example.com/sound.mp3"))
        assertNull(SfxLibrary.parseBuiltInSfx(null))
    }
}
