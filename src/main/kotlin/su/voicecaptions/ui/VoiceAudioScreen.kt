package su.voicecaptions.ui

import com.mojang.blaze3d.platform.InputConstants
import de.maxhenkel.voicechat.natives.RNNoiseManager
import de.maxhenkel.voicechat.natives.SpeexManager
import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.client.KeyEvents
import de.maxhenkel.voicechat.voice.client.MicrophoneActivationType
import de.maxhenkel.voicechat.voice.client.speaker.AudioType
import kotlin.math.roundToInt
import net.minecraft.client.KeyMapping
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.MicrophoneMeter
import su.voicecaptions.ui.components.Box

class VoiceAudioScreen(parent: Screen?) : VoicePanel(captionText("audio.title"), parent, 338, 192) {
    private var binding = false
    private val microphoneTest = MicrophoneTest.shared
    private val meter = MicrophoneMeter({ microphoneTest.active }, { microphoneTest.level }, { microphoneTest.failed })
    private var thresholdVisible = voiceActivation()

    override fun widgets() {
        val (mic, output) = deviceCards()
        micWidgets(mic)
        outputWidgets(output)
        activationWidgets(activationCard().field(16, 17))
        footerWidgets()
    }

    private val sliderHeight get() = if (compact) 17 else 19

    private fun micWidgets(card: Box) {
        val gain = config.microphoneGain
        val agc = config.agc
        val denoiser = config.denoiser

        action(card.field(16, if (compact) 16 else 17), { label("audio.select_mic") }, style = ButtonStyle.DEVICE, icon = VoiceIcon.MIC) {
            minecraft.gui.setScreen(VoiceDeviceScreen(this, true))
        }
        slider(
            card.field(if (compact) 33 else 36, sliderHeight), { label("audio.gain_title") }, -40.0..24.0,
            { gain.get() }, { !agc.get() || !SpeexManager.canUseAgc() },
            { gain.set(it) }, { gain.save() },
            { label("value.db", gain.get().roundToInt()) }, 1.0
        )
        switch(card.field(if (compact) 52 else 57, if (compact) 14 else 15), label("audio.agc_title"), { agc.get() }, { SpeexManager.canUseAgc() }) {
            agc.write(!agc.get())
        }
        switch(card.field(if (compact) 67 else 74, if (compact) 14 else 15), label("audio.denoise_title"), { denoiser.get() }, { RNNoiseManager.canUseDenoiser() }) {
            denoiser.write(!denoiser.get())
        }
    }

    private fun outputWidgets(card: Box) {
        val volume = config.voiceChatVolume
        val audioType = config.audioType

        action(card.field(16, if (compact) 16 else 17), { label("audio.select_speaker") }, style = ButtonStyle.DEVICE, icon = VoiceIcon.SOUND) {
            minecraft.gui.setScreen(VoiceDeviceScreen(this, false))
        }
        slider(
            card.field(if (compact) 33 else 36, sliderHeight), { label("audio.level") }, volume.min..volume.max, { volume.get() },
            changed = { volume.set(it) }, saved = { volume.save() }, reading = { "${(volume.get() * 100).roundToInt()}%" }
        )
        action(card.field(if (compact) 57 else 64, 18), { label("audio.spatial", audioType.get().text) }, style = ButtonStyle.OUTLINED) {
            val types = AudioType.entries
            audioType.write(types[(audioType.get().ordinal + 1) % types.size])
            ClientManager.getClient()?.reloadAudio()
        }
    }

    private fun activationWidgets(area: Box) {
        val mode = area.copy(width = area.width * 39 / 100)
        val details = area.copy(x = mode.right + 5, width = area.right - mode.right - 5)

        action(mode, { config.microphoneActivationType.get().text.string }, style = ButtonStyle.TONAL) {
            config.microphoneActivationType.write(if (voiceActivation()) MicrophoneActivationType.PTT else MicrophoneActivationType.VOICE)
            refreshActivation()
        }
        if (thresholdVisible) voiceActivationWidgets(details) else pushToTalkWidget(details)
    }

    private fun voiceActivationWidgets(area: Box) {
        val threshold = config.voiceActivationThreshold
        val vad = config.vad
        val slider = area.copy(width = area.width / 2)
        val toggle = area.copy(x = slider.right + 4, width = area.right - slider.right - 4)

        slider(
            slider, { label("audio.threshold_title") }, -127.0..0.0,
            { threshold.get() }, { !vad.get() },
            { threshold.set(it) }, { threshold.save() },
            { label("value.db", threshold.get().roundToInt()) }, 1.0
        )
        switch(toggle, label("audio.vad_title"), { vad.get() }) { vad.write(!vad.get()) }
    }

    private fun pushToTalkWidget(area: Box) {
        action(area, {
            when {
                binding -> label("audio.binding")
                KeyEvents.KEY_PTT.isUnbound -> label("audio.assign_key")
                else -> label("audio.ptt", KeyEvents.KEY_PTT.translatedKeyMessage)
            }
        }, style = ButtonStyle.TEXT) { binding = true }
    }

    private fun footerWidgets() {
        val footer = footer
        val testWidth = minOf(105, footer.width / 2)

        back(footer.copy(width = 60))
        action(
            footer.copy(x = footer.right - testWidth, width = testWidth),
            { label(if (microphoneTest.active) "audio.stop_test" else "audio.start_test") },
            { microphoneTest.active || microphoneTest.canStart },
            style = ButtonStyle.TONAL,
            liveIcon = { if (microphoneTest.active) VoiceIcon.STOP else VoiceIcon.WAVE }
        ) {
            if (microphoneTest.active) microphoneTest.stop() else microphoneTest.start()
        }
    }

    override fun updatePanel() {
        refreshActivation()
        microphoneTest.update()
    }

    private fun refreshActivation() {
        val voice = voiceActivation()
        if (thresholdVisible == voice) return
        thresholdVisible = voice
        refreshLayout()
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        val (mic, output) = deviceCards()
        mic.fill(rectangles, Theme.micCard, 9)
        output.fill(rectangles, Theme.outputCard, 9)
        Theme.section(text, label("hub.mic"), mic.x + 10, mic.y + 4, Theme.warm)
        Theme.section(text, label("audio.output"), output.x + 10, output.y + 4, Theme.tertiary)
        val activation = activationCard()
        activation.fill(rectangles, Theme.plateContainer, 8)
        Theme.section(text, label("audio.activation_title"), activation.x + 10, activation.y + 3)
        meter.draw(rectangles, text, footer.copy(x = footer.x + 67, width = footer.width - 179))
    }

    private val compact get() = panel.height < 181

    private fun deviceCards() = columns(24, 2, if (compact) 81 else 92)
    private fun activationCard() = row(if (compact) 108 else 120, 36)

    private val footer get() = row(panel.height - 23, 17)

    private fun Box.field(top: Int, height: Int) = Box(x + 5, y + top, width - 10, height)

    override fun captureMouse(event: MouseButtonEvent): Boolean {
        if (!binding) return false
        bind(InputConstants.Type.MOUSE.getOrCreate(event.button()))
        return true
    }

    override fun captureKey(event: KeyEvent): Boolean {
        if (!binding) return false
        bind(if (event.isEscape) InputConstants.UNKNOWN else InputConstants.getKey(event))
        return true
    }

    override fun removed() {
        super.removed()
        binding = false
        microphoneTest.stop()
    }

    private fun bind(key: InputConstants.Key) {
        KeyEvents.KEY_PTT.setKey(key)
        KeyMapping.resetMapping()
        minecraft.options.save()
        binding = false
    }

    private fun voiceActivation() = config.microphoneActivationType.get() == MicrophoneActivationType.VOICE
}
