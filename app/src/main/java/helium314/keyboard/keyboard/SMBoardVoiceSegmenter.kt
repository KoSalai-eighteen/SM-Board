// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import kotlin.math.max
import kotlin.math.min

/**
 * Pure (no Android deps) voice-activity segmenter for offline voice typing.
 *
 * Feed it one RMS value per recorded chunk together with the chunk length in
 * samples and the absolute stream position after the chunk. It decides when a
 * speech segment is complete (pause after speech, or a forced cut for very
 * long continuous speech) so the controller can transcribe finished segments
 * while recording continues, instead of waiting for the whole utterance.
 *
 * Timing model (16 kHz):
 * - A segment is flushed after ~0.40 s of silence following at least
 *   ~0.30 s of speech, so interim text reaches the editor quickly. 0.40 s
 *   is well above intra-word gaps (plosive closures, checked-tone endings
 *   are tens of ms), and the 0.20 s tail pad keeps quiet word endings in
 *   the flushed audio; a hesitation longer than that splits the utterance
 *   into two segments, which the transcript join + Burmese spacing fix
 *   rejoins.
 * - Continuous speech is force-cut at [MAX_SEGMENT_SAMPLES] (~12 s), at the
 *   quietest recent chunk boundary when one is available.
 * - Recording should auto-stop after [AUTO_STOP_SILENCE_SAMPLES] (~2 s) of
 *   silence once speech was heard, or after [NO_SPEECH_TIMEOUT_SAMPLES]
 *   (~7 s) if nothing was heard at all. (TTKeyboard's 8 s quiet rule is for
 *   its continuous mode; here a pause flushes a segment and a longer silence
 *   ends the session, which feels faster for dictation.)
 */
class SMBoardVoiceSegmenter(private val sampleRate: Int = 16000) {

    /** A completed slice of the recording, [start, end) in stream samples. */
    data class Segment(val start: Int, val end: Int)

    /** Result of feeding one chunk. */
    data class Update(
        val flushed: List<Segment> = emptyList(),
        val shouldAutoStop: Boolean = false,
        val noSpeechTimeout: Boolean = false,
        val isSpeech: Boolean = false,
    )

    // Tunables, expressed in samples so tests can use a small fake rate.
    // 0.30 s min speech: short answers ("ဟုတ်ကဲ့") flush as their own
    // segment; the controller pads the audio back to the engine minimum.
    private val minSpeechSamples = (sampleRate * 0.30f).toInt()
    private val flushSilenceSamples = (sampleRate * 0.40f).toInt()
    private val autoStopSilenceSamples = (sampleRate * 2.0f).toInt()
    private val noSpeechTimeoutSamples = (sampleRate * 7.0f).toInt()
    private val maxSegmentSamples = sampleRate * 12
    private val tailPadSamples = (sampleRate * 0.20f).toInt()
    private val quietWindowSamples = (sampleRate * 1.5f).toInt()

    // Adaptive noise floor: quiet rooms keep the sensitive absolute floor,
    // noisy rooms raise the bar so background noise is not "speech".
    private var noiseFloor = 0.002f

    var heardSpeech: Boolean = false
        private set

    private var segmentStart = 0
    private var segmentSpeechSamples = 0
    private var lastSpeechEnd = 0
    private var silenceSamples = 0

    // Recent (endPosition, rms) pairs for picking a quiet force-cut point.
    private val recentChunks = ArrayDeque<Pair<Int, Float>>()

    private fun speechThreshold(): Float =
        max(ABSOLUTE_RMS_FLOOR, noiseFloor * NOISE_MULTIPLIER).coerceAtMost(MAX_THRESHOLD)

    fun onChunk(rms: Float, frames: Int, streamPosAfter: Int): Update {
        if (frames <= 0) return Update()
        val threshold = speechThreshold()
        val speech = rms > threshold
        if (rms <= threshold * 1.5f) {
            // Track the noise floor slowly from quiet / near-threshold chunks
            // (steady background noise just above the absolute floor must be
            // able to raise it), but never from clear speech.
            noiseFloor = noiseFloor * 0.95f + rms * 0.05f
        }
        recentChunks.addLast(streamPosAfter to rms)
        while (recentChunks.isNotEmpty() &&
            streamPosAfter - recentChunks.first().first > quietWindowSamples
        ) {
            recentChunks.removeFirst()
        }

        val flushed = mutableListOf<Segment>()
        if (speech) {
            heardSpeech = true
            segmentSpeechSamples += frames
            lastSpeechEnd = streamPosAfter
            silenceSamples = 0
            if (streamPosAfter - segmentStart >= maxSegmentSamples &&
                segmentSpeechSamples >= minSpeechSamples
            ) {
                val cut = quietestCutPoint(streamPosAfter)
                if (cut > segmentStart) {
                    flushed.add(Segment(segmentStart, cut))
                    segmentStart = cut
                    // Speech after the cut belongs to the next segment.
                    segmentSpeechSamples = max(0, streamPosAfter - cut)
                }
            }
        } else {
            silenceSamples += frames
            if (segmentSpeechSamples >= minSpeechSamples &&
                silenceSamples >= flushSilenceSamples
            ) {
                val end = min(streamPosAfter, lastSpeechEnd + tailPadSamples)
                if (end > segmentStart) {
                    flushed.add(Segment(segmentStart, end))
                    segmentStart = end
                    segmentSpeechSamples = 0
                }
            }
        }

        val autoStop = heardSpeech && silenceSamples >= autoStopSilenceSamples
        val noSpeech = !heardSpeech && streamPosAfter >= noSpeechTimeoutSamples
        return Update(flushed, autoStop, noSpeech, speech)
    }

    /**
     * The remaining tail segment when recording stops, or null if there is no
     * unflushed speech. Short tails are still returned; the caller pads them.
     */
    fun finish(streamPos: Int): Segment? {
        if (segmentSpeechSamples <= 0) return null
        val end = min(streamPos, lastSpeechEnd + tailPadSamples)
        if (end <= segmentStart) return null
        val seg = Segment(segmentStart, end)
        segmentStart = end
        segmentSpeechSamples = 0
        return seg
    }

    private fun quietestCutPoint(streamPosAfter: Int): Int {
        var bestPos = streamPosAfter
        var bestRms = Float.MAX_VALUE
        for ((pos, rms) in recentChunks) {
            if (pos - segmentStart < minSpeechSamples) continue
            if (rms < bestRms) {
                bestRms = rms
                bestPos = pos
            }
        }
        // Never cut inside the chunk we just received beyond its start if a
        // quieter earlier boundary exists; bestPos already reflects that.
        return min(bestPos, streamPosAfter).coerceAtLeast(segmentStart)
    }

    companion object {
        /** Absolute RMS floor for speech (matches the previous fixed gate). */
        const val ABSOLUTE_RMS_FLOOR = 0.008f
        private const val NOISE_MULTIPLIER = 3.0f
        private const val MAX_THRESHOLD = 0.035f
    }
}
