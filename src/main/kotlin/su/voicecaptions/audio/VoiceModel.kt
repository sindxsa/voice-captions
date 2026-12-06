package su.voicecaptions.audio

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat

val model = "gigaam-v3-rnnt"
val assetName = "sherpa-onnx-nemo-transducer-punct-giga-am-v3-russian-2025-12-16"
val modelSha256 = "f9620a0099019c6afcee26525ef9ed3297fa50dd5691c1902af0c948fc1a470b"
val maxBytes = 170197019
val modelFiles = mapOf(
    "encoder.int8.onnx" to 224570820L,
    "decoder.onnx" to 4600132L,
    "joiner.onnx" to 2712896L,
    "tokens.txt" to 13354L,
)

class VoiceModel(private val directory: Path) {
    private val modelPath = directory.resolve(model)

    fun isInstalled() = isComplete(modelPath)

    fun install(): Path {
        if (isInstalled()) return modelPath

        val staging = Files.createTempDirectory(Files.createDirectories(directory), "install-")
        try {
            val archive = staging.resolve("model.tar.bz2")
            download(archive)
            val unpacked = Files.createDirectory(staging.resolve(model))
            Files.newInputStream(archive).buffered().use { input ->
                TarArchiveInputStream(BZip2CompressorInputStream(input)).use { tar ->
                    while (true) {
                        if (Thread.interrupted()) throw InterruptedException()
                        val entry = tar.nextEntry ?: break
                        if (!entry.name.startsWith("$assetName/")) continue
                        val name = entry.name.removePrefix("$assetName/")
                        if (name !in modelFiles && name != "LICENSE") continue
                        if (!entry.isFile || entry.isLink || entry.isSymbolicLink) {
                            throw IOException("Unexpected model archive entry: $name")
                        }
                        Files.copy(tar, unpacked.resolve(name))
                    }
                }
            }
            if (!isComplete(unpacked)) throw IOException("Incomplete GigaAM model archive")

            if (Files.exists(modelPath) && !isInstalled()) {
                deleteRecursively(modelPath)
            }
            try {
                Files.move(unpacked, modelPath)
            } catch (failure: FileAlreadyExistsException) {
                if (!isInstalled()) throw failure
            }
            return modelPath
        } finally {
            deleteRecursively(staging)
        }
    }

    private fun deleteRecursively(path: Path) {
        if (!Files.exists(path)) return
        Files.walk(path).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    private fun isComplete(path: Path) = modelFiles.all { (name, size) ->
        val file = path.resolve(name).toFile()
        file.isFile && file.length() == size
    }

    private fun download(archive: Path) {
        val connection = (URI.create("https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$assetName.tar.bz2")
            .toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IOException("Failed to download voice model: HTTP $status")
            }
            val sha256 = MessageDigest.getInstance("SHA-256")
            DigestInputStream(connection.inputStream.buffered(), sha256).use { input ->
                Files.newOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0L
                    while (true) {
                        if (Thread.interrupted()) throw InterruptedException()
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        if (received > maxBytes) throw IOException("Voice model archive is too large")
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (HexFormat.of().formatHex(sha256.digest()) != modelSha256) {
                throw IOException("Voice model archive checksum does not match")
            }
        } finally {
            connection.disconnect()
        }
    }
}