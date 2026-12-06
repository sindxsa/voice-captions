package su.voicecaptions

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

data class CaptionSettings(val enabled: Boolean = false, val chat: Boolean = true, val bubbles: Boolean = true, val seconds: Int = 6, val distance: Int = 32, val scale: Int = 100) {
    val hasOutput get() = chat || bubbles

    fun normalized() = copy(
        seconds = seconds.coerceIn(sec),
        distance = distance.coerceIn(dst),
        scale = scale.coerceIn(scale_),
    )

    companion object {
        val sec = 2..15
        val dst = 8..64
        val scale_ = 70..150
    }
}

object SettingsFile {
    val directory: Path = FabricLoader.getInstance().configDir.resolve("voicecaptions")
    val file: Path = directory.resolve("captions.json")
    val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun load(): CaptionSettings = try {
        if (Files.exists(file)) {
            Files.newBufferedReader(file).use { gson.fromJson(it, CaptionSettings::class.java) }?.normalized()
                ?: CaptionSettings()
        } else {
            CaptionSettings()
        }
    } catch (failure: Exception) {
        VoiceCaptionsClient.logger.warn("Could not read caption settings", failure)
        CaptionSettings()
    }

    @Throws(IOException::class)
    fun save(settings: CaptionSettings) {
        val temporary = Files.createTempFile(Files.createDirectories(directory), "captions-", ".json")
        try {
            Files.newBufferedWriter(temporary).use { gson.toJson(settings, it) }
            try {
                Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
