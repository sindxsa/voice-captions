package su.voicecaptions.ui

import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.client.SoundManager
import de.maxhenkel.voicechat.voice.client.microphone.MicrophoneManager
import net.minecraft.client.gui.screens.Screen
import su.voicecaptions.captionText
import su.voicecaptions.ui.components.Box

class VoiceDeviceScreen(parent: Screen, private val input: Boolean) : VoiceListPanel(captionText(if (input) "audio.select_mic" else "audio.select_speaker"), parent) {
    private val devices = runCatching {
        if (input) MicrophoneManager.deviceNames() else SoundManager.getAllSpeakers()
    }.getOrDefault(emptyList()).distinct().let { listOf("") + it }

    private val entry get() = if (input) config.microphone else config.speaker
    override fun rows() = devices.size

    override fun addRow(index: Int, box: Box) {
        val device = devices[index]
        action(box, {
            if (device.isEmpty()) label("audio.default_device") else SoundManager.cleanDeviceName(device)
        }, style = ButtonStyle.LIST, liveIcon = { if (device == entry.get()) VoiceIcon.CHECK else VoiceIcon.CHEVRON }) {
            entry.write(device)
            ClientManager.getClient()?.reloadAudio()
            onClose()
        }
    }
}
