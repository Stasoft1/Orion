package app.golos.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrionSpeechPipelineTest {

    private fun vad() = VadController(frameMillis = 20, initialNoiseFloor = 300)

    private fun frames(count: Int, rms: Int): List<Int> = List(count) { rms }

    @Test fun quietRoomKeepsSilence() {
        val detector = vad()
        repeat(200) {
            assertEquals(VadController.Decision.SILENCE, detector.onFrame(50))
        }
        assertFalse(detector.speechActive)
    }

    @Test fun speechOnsetAfterConsecutiveLoudFrames() {
        val detector = vad()
        frames(10, 40).forEach { assertEquals(VadController.Decision.SILENCE, detector.onFrame(it)) }
        val onsetFrames = VadController.ONSET_MILLIS / VadController.FRAME_MILLIS
        val decisions = frames(onsetFrames - 1, 9_000).map { detector.onFrame(it) }
        assertTrue(decisions.none { it == VadController.Decision.ONSET })
        assertEquals(VadController.Decision.ONSET, detector.onFrame(9_000))
        assertTrue(detector.speechActive)
    }

    @Test fun singleLoudClickDoesNotTriggerOnset() {
        val detector = vad()
        frames(50, 60).forEach { detector.onFrame(it) }
        assertEquals(VadController.Decision.CONTINUE, detector.onFrame(9_000))
        assertFalse(detector.speechActive)
        frames(5, 60).forEach { detector.onFrame(it) }
        assertFalse(detector.speechActive)
    }

    @Test fun speechEndsAfterSilence() {
        val detector = vad()
        frames(6, 9_000).forEach { detector.onFrame(it) }
        assertTrue(detector.speechActive)
        val endFrames = VadController.END_SILENCE_MILLIS / VadController.FRAME_MILLIS
        val decisions = frames(endFrames, 30).map { detector.onFrame(it) }
        assertEquals(VadController.Decision.END, decisions.last())
        assertFalse(detector.speechActive)
    }

    @Test fun shortPauseInsideSentenceDoesNotEndSpeech() {
        val detector = vad()
        frames(6, 9_000).forEach { detector.onFrame(it) }
        // A brief mid-sentence pause must not close the utterance.
        frames((VadController.END_SILENCE_MILLIS / VadController.FRAME_MILLIS) - 2, 40)
            .forEach { assertEquals(VadController.Decision.SILENCE, detector.onFrame(it)) }
        assertTrue(detector.speechActive)
        assertEquals(VadController.Decision.CONTINUE, detector.onFrame(9_000))
    }

    @Test fun noiseFloorRisesInLoudRoom() {
        val detector = VadController(frameMillis = 20, initialNoiseFloor = 200)
        repeat(400) { detector.onFrame(600) }
        assertTrue("floor must adapt upward in a loud room", detector.noiseFloor > 200)
        assertTrue(detector.threshold() >= VadController.MIN_THRESHOLD)
    }

    @Test fun minThresholdProtectsAgainstTooSensitiveDetection() {
        val detector = VadController(frameMillis = 20, initialNoiseFloor = 5)
        repeat(500) { detector.onFrame(30) }
        assertTrue(detector.threshold() >= VadController.MIN_THRESHOLD)
        // A frame below the floor of MIN_THRESHOLD is still silence, not speech.
        assertEquals(VadController.Decision.SILENCE, detector.onFrame(VadController.MIN_THRESHOLD - 1))
        // A loud frame below the floor still triggers detection once it is sustained.
        val onsetFrames = VadController.ONSET_MILLIS / VadController.FRAME_MILLIS
        val decisions = frames(onsetFrames, VadController.MIN_THRESHOLD + 500).map { detector.onFrame(it) }
        assertEquals(VadController.Decision.ONSET, decisions.last())
    }

    @Test fun speechDoesNotDragTheFloorUp() {
        val detector = vad()
        frames(400, 9_000).forEach { detector.onFrame(it) }
        assertTrue(detector.noiseFloor < 9_000)
    }

    @Test fun resetClearsRuns() {
        val detector = vad()
        frames(3, 9_000).forEach { detector.onFrame(it) }
        detector.reset()
        assertFalse(detector.speechActive)
        assertEquals(VadController.Decision.CONTINUE, detector.onFrame(9_000))
    }

    @Test fun ringBufferPreservesOrder() {
        val ring = RingAudioBuffer(16)
        ring.append(byteArrayOf(1, 2, 3, 4))
        ring.append(byteArrayOf(5, 6, 7, 8))
        val out = ByteArray(16)
        val read = ring.drain(out)
        assertEquals(8, read)
        assertEquals(1, out[0].toInt())
        assertEquals(8, out[7].toInt())
    }

    @Test fun ringBufferDropsOldestWhenFull() {
        val ring = RingAudioBuffer(8)
        ring.append(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        ring.append(byteArrayOf(9, 10, 11, 12))
        val out = ByteArray(16)
        val read = ring.drain(out)
        assertEquals(8, read)
        assertEquals(5, out[0].toInt())
        assertEquals(12, out[7].toInt())
    }

    @Test fun ringBufferOversizedChunkKeepsTail() {
        val ring = RingAudioBuffer(8)
        ring.append(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val out = ByteArray(16)
        assertEquals(8, ring.drain(out))
        assertEquals(3, out[0].toInt())
        assertEquals(10, out[7].toInt())
    }

    @Test fun rmsOfSilenceIsZero() {
        assertEquals(0, AudioFormatSpec.frameRms(ByteArray(640), 640))
    }

    @Test fun rmsGrowsWithAmplitude() {
        val loud = ByteArray(640)
        val quiet = ByteArray(640)
        var index = 0
        while (index + 1 < 640) {
            loud[index] = 0x00
            loud[index + 1] = 0x40
            quiet[index] = 0x00
            quiet[index + 1] = 0x08
            index += 2
        }
        val loudRms = AudioFormatSpec.frameRms(loud, 640)
        val quietRms = AudioFormatSpec.frameRms(quiet, 640)
        assertTrue(loudRms > quietRms)
        assertTrue(loudRms > VadController.MIN_THRESHOLD)
    }

    @Test fun ringSizeMatchesConfiguredMillis() {
        assertEquals(3_000, AudioFormatSpec.RING_MILLIS)
        assertEquals(96_000, AudioFormatSpec.RING_BYTES)
    }
}
