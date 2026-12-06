package su.voicecaptions.audio

import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

val sampleRate = 48000
val maxFrame_samples = 4800
val initial = sampleRate * 3
val preRoll_samples = (sampleRate * 200) / 1000
val softMax_samples = sampleRate * 10
val hardMax_samples = sampleRate * 18
val minSample = sampleRate / 4
val trailingSilence_samples = (sampleRate * 300) / 1000

val pause = TimeUnit.MILLISECONDS.toNanos(750)
val silencePause = TimeUnit.MILLISECONDS.toNanos(850)

class VoiceCaptionSession {
    private val frames = ArrayBlockingQueue<Frame>(1024)
    private val jobs = ArrayBlockingQueue<TranscriptionJob>(24)
    private val generation = AtomicLong()

    @Volatile
    private var ready = false
    val isReady get() = ready

    fun offer(speaker: UUID, samples: ShortArray) {
        if (!ready || samples.size > maxFrame_samples) return
        frames.offer(Frame(speaker, generation.get(), System.nanoTime(), samples.copyOf()))
    }

    fun clearAudio() {
        generation.incrementAndGet()
        frames.clear()
        jobs.clear()
    }

    fun isCurrent(value: Long) = generation.get() == value

    fun run(modelPath: Path, onReady: () -> Unit, onCaption: (UUID, Long, String) -> Unit) {
        if (Thread.interrupted()) throw InterruptedException()
        GigaAmRecognizer(modelPath).use { recognizer ->
            ready = true
            val segmenter = Thread({ segmentLoop() }, "VoiceCaptions-Segmenter").apply {
                isDaemon = true
                start()
            }
            try {
                onReady()
                transcribeLoop(recognizer, onCaption)
            } finally {
                ready = false
                segmenter.interrupt()
                segmenter.join(1_000)
                frames.clear()
                jobs.clear()
            }
        }
    }

    private fun segmentLoop() {
        val phrases = mutableMapOf<UUID, Phrase>()
        var currentGeneration = generation.get()

        fun enqueue(speaker: UUID, phrase: Phrase) {
            if (!isCurrent(currentGeneration)) return
            if (phrase.speechFrames < 8 || phrase.size < minSample) return
            val trimmedSize = minOf(phrase.size, phrase.lastSpeechSampleEnd + trailingSilence_samples)
                .coerceAtLeast(minSample)
            val audio = phrase.samples.copyOf(trimmedSize)
            val job = TranscriptionJob(speaker, currentGeneration, audio)
            if (!jobs.offer(job)) {
                jobs.poll()
                jobs.offer(job)
            }
        }

        while (!Thread.currentThread().isInterrupted) {
            val frame = try {
                frames.poll(50, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }

            val latestGeneration = generation.get()
            if (currentGeneration != latestGeneration) {
                phrases.clear()
                currentGeneration = latestGeneration
            }
            if (frame != null && frame.generation != currentGeneration) continue

            val now = frame?.receivedAt ?: System.nanoTime()
            val activePhrases = phrases.iterator()
            while (activePhrases.hasNext()) {
                val (speaker, phrase) = activePhrases.next()
                val packetGapExpired = now - phrase.lastFrameAt >= pause
                val silenceExpired = phrase.speechFrames > 0 && now - phrase.lastSpeechAt >= silencePause
                if (!packetGapExpired && !silenceExpired) continue
                activePhrases.remove()
                enqueue(speaker, phrase)
            }

            if (frame == null) continue
            if (frame.samples.isEmpty()) continue

            val rms = computeRms(frame.samples)
            val isSpeech = rms >= 75

            val phrase = phrases[frame.speaker] ?: run {
                if (phrases.size >= 12) continue
                Phrase(frame.receivedAt).also { phrases[frame.speaker] = it }
            }

            phrase.append(frame.samples, frame.receivedAt, isSpeech)

            if (phrase.speechFrames == 0) continue

            val softSplit = phrase.size >= softMax_samples && phrase.trailingQuietFrames >= 10
            val hardSplit = phrase.size >= hardMax_samples
            if (softSplit || hardSplit) {
                phrases.remove(frame.speaker)
                enqueue(frame.speaker, phrase)
            }
        }
    }

    private fun transcribeLoop(recognizer: GigaAmRecognizer, onCaption: (UUID, Long, String) -> Unit) {
        while (!Thread.currentThread().isInterrupted) {
            val job = jobs.take()
            if (!isCurrent(job.generation)) continue
            val text = recognizer.transcribe(job.samples, job.samples.size, sampleRate)
            if (text.isNotEmpty() && isCurrent(job.generation)) {
                onCaption(job.speaker, job.generation, text)
            }
        }
    }

    fun computeRms(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sumSq = 0.0
        for (sample in samples) {
            val value = sample.toDouble()
            sumSq += value * value
        }
        return sqrt(sumSq / samples.size)
    }

    private class Phrase(var lastFrameAt: Long) {
        var samples = ShortArray(initial)
            private set
        var size = 0
            private set
        var speechFrames = 0
            private set
        var trailingQuietFrames = 0
            private set
        var lastSpeechAt = 0L
            private set
        var lastSpeechSampleEnd = 0
            private set

        fun append(frameSamples: ShortArray, timestamp: Long, isSpeech: Boolean) {
            if (speechFrames == 0 && !isSpeech) {
                val overflow = (size + frameSamples.size - preRoll_samples).coerceAtLeast(0)
                if (overflow > 0) {
                    samples.copyInto(samples, destinationOffset = 0, startIndex = overflow, endIndex = size)
                    size -= overflow
                }
                appendRaw(frameSamples, preRoll_samples)
                lastFrameAt = timestamp
                return
            }

            appendRaw(frameSamples, hardMax_samples)
            lastFrameAt = timestamp

            if (isSpeech) {
                speechFrames++
                trailingQuietFrames = 0
                lastSpeechAt = timestamp
                lastSpeechSampleEnd = size
            } else {
                trailingQuietFrames++
            }
        }

        private fun appendRaw(frameSamples: ShortArray, maxTotal: Int) {
            val copyCount = minOf(frameSamples.size, maxTotal - size)
            if (copyCount <= 0) return
            if (size + copyCount > samples.size) {
                samples = samples.copyOf(minOf(hardMax_samples, maxOf(samples.size * 2, size + copyCount)))
            }
            frameSamples.copyInto(samples, size, 0, copyCount)
            size += copyCount
        }
    }

    private class Frame(val speaker: UUID, val generation: Long, val receivedAt: Long, val samples: ShortArray)
    private class TranscriptionJob(val speaker: UUID, val generation: Long, val samples: ShortArray)
}
