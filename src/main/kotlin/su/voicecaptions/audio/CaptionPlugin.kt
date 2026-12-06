package su.voicecaptions.audio

import de.maxhenkel.voicechat.api.VoicechatPlugin
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent
import de.maxhenkel.voicechat.api.events.EventRegistration
import su.voicecaptions.VoiceCaptionsClient
import java.util.UUID

class CaptionPlugin : VoicechatPlugin {
    override fun getPluginId() = "su-voice-captions"

    override fun registerEvents(registration: EventRegistration) {
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound::class.java) {
            receive(it, it.entityId)
        }

        registration.registerEvent(ClientReceiveSoundEvent.StaticSound::class.java) {
            if (it.voicechat.group != null) receive(it, it.id)
        }

        registration.registerEvent(ClientVoicechatConnectionEvent::class.java) {
            if (!it.isConnected) VoiceCaptionsClient.clearAudio()
        }
    }

    private fun receive(event: ClientReceiveSoundEvent, speaker: UUID) {
        if (!VoiceCaptionsClient.isListening || event.voicechat.isDisabled) return
        if (event.voicechat.volumeConfig.getVolume(speaker) <= 0.0) return
        val audio = event.rawAudio ?: return
        VoiceCaptionsClient.receive(speaker, audio)
    }
}
