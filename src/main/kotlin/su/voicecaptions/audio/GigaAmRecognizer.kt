package su.voicecaptions.audio

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GigaAmRecognizer(modelPath: Path) : AutoCloseable {
    private val recognizer = OfflineRecognizer(
        OfflineRecognizerConfig.builder()
            .setFeatureConfig(FeatureConfig.builder().setSampleRate(16000).setFeatureDim(64).build())
            .setOfflineModelConfig(
                OfflineModelConfig.builder()
                    .setTransducer(
                        OfflineTransducerModelConfig.builder()
                            .setEncoder(modelPath.resolve("encoder.int8.onnx").toString())
                            .setDecoder(modelPath.resolve("decoder.onnx").toString())
                            .setJoiner(modelPath.resolve("joiner.onnx").toString())
                            .build()
                    )
                    .setTokens(modelPath.resolve("tokens.txt").toString())
                    .setModelType("nemo_transducer")
                    .setNumThreads(2)
                    .setDebug(false)
                    .build()
            )
            .setDecodingMethod("greedy_search")
            .build()
    )

    fun transcribe(samples: ShortArray, size: Int, sampleRate: Int): String {
        if (size <= 0) return ""

        val (waveform, rate) = if (sampleRate == 48000) {
            downsample48kTo16kPadded(samples, size) to 16000
        } else {
            val lead = sampleRate * 50 / 1000
            val tail = sampleRate * 300 / 1000
            FloatArray(lead + size + tail).also { out ->
                for (i in 0 until size) out[lead + i] = samples[i] / 32768f
            } to sampleRate
        }
        if (waveform.isEmpty()) return ""

        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(waveform, rate)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.takeIf { it.any(Char::isLetterOrDigit) }.orEmpty()
        } finally {
            stream.release()
        }
    }

    override fun close() = recognizer.release()

    private companion object {
        val lead_pad_samples = 800
        val tail_pad_sampled = 4800

        fun downsample48kTo16kPadded(samples: ShortArray, size: Int): FloatArray {
            val outSize = size / 3
            if (outSize == 0) return FloatArray(0)

            val radius = 7
            val cutoff = 7200.0 / 48000.0
            val kernel = DoubleArray(2 * radius + 1) { i ->
                val k = i - radius
                val sinc = if (k == 0) 2 * cutoff else sin(2 * PI * cutoff * k) / (PI * k)
                sinc * (0.54 + 0.46 * cos(PI * k / radius))
            }.let { raw ->
                val norm = raw.sum() * 32768
                FloatArray(raw.size) { (raw[it] / norm).toFloat() }
            }

            return FloatArray(lead_pad_samples + outSize + tail_pad_sampled).also { out ->
                for (j in 0 until outSize) {
                    var acc = 0f
                    for (t in kernel.indices) {
                        acc += samples[(j * 3 + t - radius).coerceIn(0, size - 1)] * kernel[t]
                    }
                    out[lead_pad_samples + j] = acc
                }
            }
        }
    }
}