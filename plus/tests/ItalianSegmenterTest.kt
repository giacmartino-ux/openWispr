package com.voicerewriter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianSegmenterTest {
    private val frame = 512 // mono audio, 32 ms per Silero frame at 16 kHz
    private val second = 16_000

    @Test fun halfSecondHesitationDoesNotSplitItalian() {
        val standard = PauseSegmenter()
        val italian = PauseSegmenter.italianPrecision()
        repeat(160) {
            assertEquals(-1, standard.offer(0.9f))
            assertEquals(-1, italian.offer(0.9f))
        }
        repeat(15) {
            assertEquals(-1, standard.offer(0.01f))
            assertEquals(-1, italian.offer(0.01f))
        }
        assertEquals(168 * frame, standard.offer(0.01f))
        assertEquals(-1, italian.offer(0.01f))
    }

    @Test fun italianCutsAtCenterOfLongPauseAfterMinimum() {
        val s = PauseSegmenter.italianPrecision()
        repeat(500) { assertEquals(-1, s.offer(0.9f)) }
        repeat(31) { assertEquals(-1, s.offer(0.01f)) }
        assertEquals(516 * frame, s.offer(0.01f))
        assertEquals(516 * frame, s.pieceStart)
    }

    @Test fun originalProfileStillBoundsContinuousSpeechAtTwentySeconds() {
        val standard = PauseSegmenter()
        repeat(624) { assertEquals(-1, standard.offer(0.8f)) }
        assertTrue(standard.offer(0.8f) > 0)
    }

    @Test fun italianPrefersMidGapOverIsolatedDipAndRetainsTail() {
        val s = PauseSegmenter.italianPrecision()
        repeat(1124) { i ->
            val probability = when (i) {
                820, 1110 -> 0.001f
                in 920..929 -> 0.1f
                else -> 0.95f
            }
            assertEquals(-1, s.offer(probability))
        }
        val cut = s.offer(0.95f)
        assertEquals(925 * frame, cut)
        assertTrue(36 * second - cut >= 2 * second)
    }

    @Test fun italianForcedCutsStayBoundedAndAlignedForLongDictation() {
        val s = PauseSegmenter.italianPrecision()
        var last = 0
        var cuts = 0
        repeat(6 * 1125) { i ->
            val cut = s.offer(if (i % 1125 == 1100) 0.02f else 0.95f)
            if (cut > 0) {
                assertTrue(cut - last in (26 * second)..(34 * second))
                assertEquals(0, cut % frame)
                assertTrue((i + 1) * frame - cut >= 2 * second)
                assertEquals(36 * second, (i + 1) * frame - last)
                last = cut
                cuts++
            }
        }
        assertTrue(cuts >= 6)
        s.reset()
        assertEquals(0, s.pieceStart)
        repeat(1124) { assertEquals(-1, s.offer(0.95f)) }
        assertTrue(s.offer(0.95f) > 0)
    }
}
