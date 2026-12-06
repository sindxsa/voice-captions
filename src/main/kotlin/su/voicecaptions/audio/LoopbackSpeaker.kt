package su.voicecaptions.audio

import de.maxhenkel.voicechat.voice.client.SoundManager
import org.lwjgl.openal.AL
import org.lwjgl.openal.AL10
import org.lwjgl.openal.EXTThreadLocalContext
import java.util.ArrayDeque

class LoopbackSpeaker private constructor(private val sound: SoundManager, private val source: Int, private val buffers: IntArray) : AutoCloseable {
    private val free = ArrayDeque(buffers.toList())
    private var closed = false

    @Synchronized
    fun play(frame: ShortArray, gain: Float) {
        if (closed || frame.isEmpty()) return
        sound.withContext {
            repeat(AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED)) {
                free.addLast(AL10.alSourceUnqueueBuffers(source))
            }
            val buffer = free.pollFirst() ?: return@withContext
            // frequency = sample rate "48000"
            AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, frame, 48000)
            AL10.alSourcef(source, AL10.AL_GAIN, gain.coerceIn(0f, sound.maxGain))
            AL10.alSourceQueueBuffers(source, buffer)
            if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(source)
            checkAudio("queue monitor audio")
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try {
            sound.withContext {
                AL10.alSourceStop(source)
                AL10.alSourcei(source, AL10.AL_BUFFER, 0)
                val silent = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING && AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED) == 0
                AL10.alDeleteSources(source)
                AL10.alDeleteBuffers(buffers)
                checkAudio("release the microphone monitor")
                check(silent) {
                    "Microphone monitor source did not stop and clear its queue"
                }
            }
        } finally {
            sound.close()
        }
    }

    companion object {
        fun open(sound: SoundManager = SoundManager.create()): LoopbackSpeaker {
            try {
                return sound.withContext {
                    val buffers = IntArray(3)
                    AL10.alGenBuffers(buffers)
                    val source = AL10.alGenSources()
                    AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE)
                    AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f)
                    checkAudio("create the microphone monitor")
                    LoopbackSpeaker(sound, source, buffers)
                }
            } catch (failure: Throwable) {
                sound.close()
                throw failure
            }
        }
    }
}

private inline fun <T> SoundManager.withContext(action: () -> T): T {
    val previousContext = EXTThreadLocalContext.alcGetThreadContext()
    val previousCapabilities = if (previousContext == 0L) null else AL.getCapabilities()
    check(openContext()) {
        "Could not bind the microphone monitor's playback context"
    }
    try {
        return action()
    } finally {
        closeContext()
        if (previousContext != 0L && EXTThreadLocalContext.alcSetThreadContext(previousContext)) {
            AL.setCurrentThread(previousCapabilities)
        }
    }
}

private fun checkAudio(operation: String) {
    val error = AL10.alGetError()
    check(error == AL10.AL_NO_ERROR) {
        "Failed to $operation: ${SoundManager.getAlError(error)}"
    }
}
