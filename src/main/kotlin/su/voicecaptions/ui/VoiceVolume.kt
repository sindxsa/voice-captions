package su.voicecaptions.ui

import de.maxhenkel.voicechat.VoicechatClient
import de.maxhenkel.voicechat.config.VolumeConfigBase
import java.util.UUID
import kotlin.math.roundToInt

fun playerVolume(id: UUID, name: String) = volume(VoicechatClient.PLAYER_VOLUME_CONFIG, id, name)

val VOLUME_RANGE = 0.0..4.0

fun <T> volume(config: VolumeConfigBase<T>, id: T, name: String) =
    Volume(name, { config.getVolume(id) }, { config.setVolume(id, it) }, config::save)

data class Volume(val name: String, val get: () -> Double, val set: (Double) -> Unit, val save: () -> Unit) {
    fun percentage() = "${(get() * 100).roundToInt()}%"
}
