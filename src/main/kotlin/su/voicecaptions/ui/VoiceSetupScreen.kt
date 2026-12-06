package su.voicecaptions.ui

import de.maxhenkel.voicechat.voice.client.ClientManager
import net.minecraft.client.gui.screens.Screen
import su.voicecaptions.captionText

class VoiceSetupScreen(parent: Screen? = null) : VoicePanel(captionText("setup.title"), parent, 248, 100) {
    override fun widgets() {
        action(row(32, 21), { label("audio.title") }, icon = VoiceIcon.TUNE) { minecraft.gui.setScreen(VoiceAudioScreen(this)) }
        action(row(62, 21), { label("ui.done") }, style = ButtonStyle.FILLED) {
            config.onboardingFinished.write(true)
            ClientManager.getPlayerStateManager().onFinishOnboarding()
            minecraft.gui.setScreen(VoiceHub(parent))
        }
    }
}
