package su.voicecaptions.ui

import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.client.MicThread
import kotlin.math.abs
import su.voicecaptions.VoiceCaptionsClient
import su.voicecaptions.audio.LoopbackSpeaker

class MicrophoneTest(private val backend: Backend = Backend(::monitorLocally)) {
    private var capture: Capture? = null
    var active = false
        private set
    var failed = false
        private set
    var level = 0f
        private set

    val canStart get() = capture?.worker?.isAlive != true

    fun start() {
        if (active || !canStart) return
        failed = false
        active = true
        val next = Capture(backend)
        capture = next
        next.worker.start()
    }

    fun update() {
        val test = capture ?: return
        if (!active) return
        if (!test.worker.isAlive) {
            stop()
            return
        }
        level = maxOf(level * 0.7f, test.level)
    }

    fun stop() {
        capture?.let {
            it.stop()
            failed = it.failed
        }
        active = false
        level = 0f
    }

    fun interface Backend {
        fun open(onError: (Exception) -> Unit, monitor: (Monitor) -> Unit)
    }

    interface Monitor {
        val open: Boolean
        fun read(): ShortArray?
        fun play(frame: ShortArray)
        fun stopPlayback()
    }

    private class Capture(private val backend: Backend) {
        private val playback = Any()

        @Volatile
        private var running = true
        private var output: Monitor? = null

        @Volatile
        var level = 0f
            private set

        @Volatile
        var failed = false
            private set

        val worker = Thread(::run, "VoiceCaptions-MicrophoneTest").apply { isDaemon = true }

        fun stop() {
            synchronized(playback) {
                running = false
                try {
                    output?.stopPlayback()
                } catch (failure: Exception) {
                    failed = true
                    VoiceCaptionsClient.logger.warn("Could not stop microphone monitoring", failure)
                }
            }
        }

        private fun run() {
            try {
                backend.open(::report) { audio ->
                    synchronized(playback) {
                        if (!running) return@open
                        output = audio
                    }
                    try {
                        while (running && !failed && audio.open) {
                            val frame = audio.read()
                            if (frame == null) {
                                Thread.sleep(2)
                                continue
                            }
                            synchronized(playback) {
                                if (running && !failed) {
                                    level = (frame.maxOfOrNull { abs(it.toInt()) } ?: 0) / 32768f
                                    audio.play(frame)
                                }
                            }
                        }
                    } finally {
                        synchronized(playback) {
                            try {
                                audio.stopPlayback()
                            } finally {
                                output = null
                            }
                        }
                    }
                }
            } catch (failure: Exception) {
                report(failure)
            } finally {
                stop()
            }
        }

        private fun report(failure: Exception) {
            if (!running) return
            failed = true
            VoiceCaptionsClient.logger.warn("Microphone test failed", failure)
        }
    }

    companion object {
        val shared = MicrophoneTest()
    }
}

private fun monitorLocally(onError: (Exception) -> Unit, monitor: (MicrophoneTest.Monitor) -> Unit) {
    val client = ClientManager.getClient()
    val sharedMic = client?.micThread
    val mic = sharedMic ?: MicThread(client, null, onError)

    mic.setMicrophoneLocked(true)
    try {
        LoopbackSpeaker.open().use { speaker -> monitor(micMonitor(mic, speaker)) }
    } finally {
        if (sharedMic == null) mic.close() else mic.setMicrophoneLocked(false)
    }
}

private fun micMonitor(mic: MicThread, speaker: LoopbackSpeaker) = object : MicrophoneTest.Monitor {
    override val open get() = !mic.isClosed
    override fun read(): ShortArray? = mic.pollProcessedAudio(true)
    override fun play(frame: ShortArray) = speaker.play(frame, config.voiceChatVolume.get().toFloat())
    override fun stopPlayback() = speaker.close()
}