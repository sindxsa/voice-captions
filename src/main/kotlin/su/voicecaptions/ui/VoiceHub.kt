package su.voicecaptions.ui

import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.client.KeyEvents
import de.maxhenkel.voicechat.voice.client.MicrophoneActivationType
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.util.ARGB
import su.voicecaptions.animation.Animation
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.Box

class VoiceHub(parent: Screen? = null) : VoicePanel(captionText("ui.hub"), parent, 280, 112) {
    private val states get() = ClientManager.getPlayerStateManager()
    private var showRecording = canRecord()
    private val connection = Animation(if (states.isDisconnected) 0f else 1f, 240)

    override fun widgets() {
        val navigation = columns(30, 3, 21)
        action(navigation[0], { label("settings") }, style = ButtonStyle.FILLED, icon = VoiceIcon.CAPTIONS) {
            minecraft.gui.setScreen(CaptionSettingsScreen(this))
        }
        action(navigation[1], { label("hub.settings") }, icon = VoiceIcon.TUNE) {
            minecraft.gui.setScreen(VoiceAudioScreen(this))
        }
        action(navigation[2], { label("groups.title") }, { groupsAvailable() }, icon = VoiceIcon.GROUP) {
            minecraft.gui.setScreen(VoiceGroupScreen(this))
        }

        val sound = columns(57, 2, 20)
        switch(sound[0], label("hub.mic"), { !states.isMuted }, { config.microphoneActivationType.get() == MicrophoneActivationType.VOICE }) {
            states.isMuted = !states.isMuted
        }

        switch(sound[1], label("hub.sound"), { !states.isDisabled }, { !states.isDisconnected && states.canEnable() }) {
            states.isDisabled = !states.isDisabled
        }

        val secondary = row(83, 19)
        action(secondary.copy(width = 76), { label("volumes.title") }, style = ButtonStyle.TEXT, icon = VoiceIcon.SOUND) {
            minecraft.gui.setScreen(VoiceVolumesScreen(this))
        }

        checkbox(secondary.copy(x = secondary.x + 82, width = 78), label("hub.icons"), { !config.hideIcons.get() }) {
            config.hideIcons.write(!config.hideIcons.get())
        }

        if (showRecording) {
            action(secondary.copy(x = secondary.right - 82, width = 82), {
                val duration = ClientManager.getClient()?.recorder?.duration
                if (duration == null) label("audio.record") else label("audio.record_stop", duration)
            }, { canRecord() }, style = ButtonStyle.RECORD, liveIcon = {
                if (ClientManager.getClient()?.recorder != null) VoiceIcon.STOP else null
            }) {
                ClientManager.getClient()?.toggleRecording()
            }
        }
    }

    override fun updatePanel() {
        val recording = canRecord()
        if (recording != showRecording) {
            showRecording = recording
            refreshLayout()
        }
    }

    private fun canRecord() = ClientManager.getClient()?.connection?.data?.allowRecording() == true

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        val connected = !states.isDisconnected
        val name = label(if (connected) "hub.connected" else "hub.disconnected")
        val labelWidth = VoiceFont.REGULAR.width(name, 8f)
        val x = panel.right - 13f - labelWidth
        val color = ARGB.srgbLerp(connection.animateTo(if (connected) 1f else 0f), Theme.plateMuted, Theme.tertiary)
        Box(x.roundToInt() - 8, panel.y + 14, 3, 3).fill(rectangles, color, 2)
        text.add(name, x, panel.y + 10f, color, size = 8f)
        row(57, 20).fill(rectangles, Theme.plateContainer, 7)
    }

    override fun captureKey(event: KeyEvent): Boolean {
        if (KeyEvents.KEY_VOICE_CHAT?.matches(event) != true) return false
        onClose()
        return true
    }
}
