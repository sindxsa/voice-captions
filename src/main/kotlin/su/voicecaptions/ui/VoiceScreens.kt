package su.voicecaptions.ui

import de.maxhenkel.voicechat.gui.CreateGroupScreen
import de.maxhenkel.voicechat.gui.EnterPasswordScreen
import de.maxhenkel.voicechat.gui.VoiceChatScreen
import de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen
import de.maxhenkel.voicechat.gui.audiodevice.SelectDeviceScreen
import de.maxhenkel.voicechat.gui.audiodevice.SelectMicrophoneScreen
import de.maxhenkel.voicechat.gui.group.GroupScreen
import de.maxhenkel.voicechat.gui.group.JoinGroupScreen
import de.maxhenkel.voicechat.gui.onboarding.OnboardingScreenBase
import de.maxhenkel.voicechat.gui.volume.AdjustVolumesScreen
import net.minecraft.client.gui.screens.Screen
import su.voicecaptions.mixin.VoiceDeviceAccessor
import su.voicecaptions.mixin.VoiceGroupAccessor
import su.voicecaptions.mixin.VoicePasswordAccessor
import su.voicecaptions.mixin.VoiceSettingsAccessor

object VoiceScreens {
    fun replace(screen: Screen?): Screen? = when (screen) {
        is VoiceChatScreen -> VoiceHub()
        is VoiceChatSettingsScreen -> VoiceAudioScreen((screen as VoiceSettingsAccessor).`voiceCaptions$getParent`())
        is GroupScreen -> VoiceGroupScreen(VoiceHub(), (screen as VoiceGroupAccessor).`voiceCaptions$getGroup`())
        is JoinGroupScreen -> VoiceGroupScreen(VoiceHub())
        is CreateGroupScreen -> VoiceGroupForm(VoiceGroupScreen(VoiceHub()), null)
        is EnterPasswordScreen -> VoiceGroupForm(
            VoiceGroupScreen(VoiceHub()),
            (screen as VoicePasswordAccessor).`voiceCaptions$getGroup`()
        )

        is SelectDeviceScreen -> VoiceDeviceScreen(
            replace((screen as VoiceDeviceAccessor).`voiceCaptions$getParent`()) ?: VoiceHub(),
            screen is SelectMicrophoneScreen,
        )

        is AdjustVolumesScreen -> VoiceVolumesScreen(VoiceHub())
        is OnboardingScreenBase -> VoiceSetupScreen()
        else -> screen
    }

    fun fromModMenu(parent: Screen): Screen = if (config.onboardingFinished.get()) VoiceHub(parent) else VoiceSetupScreen(parent)
}
