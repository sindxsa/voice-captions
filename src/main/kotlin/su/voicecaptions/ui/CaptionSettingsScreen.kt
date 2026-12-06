package su.voicecaptions.ui

import java.io.IOException
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import su.voicecaptions.CaptionSettings
import su.voicecaptions.VoiceCaptionsClient
import su.voicecaptions.animation.Animation
import su.voicecaptions.captionText
import su.voicecaptions.mc
import su.voicecaptions.render.CaptionCard
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.Box

class CaptionSettingsScreen(parent: Screen) : VoicePanel(captionText("settings"), parent, 304, 168) {
    private var draft = VoiceCaptionsClient.settings
    private var saveFailed = false
    private val sample = Animation(1f, 180)
    private var inWorld = draft.bubbles
    private var previewKey: Pair<Int, Int>? = null
    private var preview: CaptionCard? = null

    override fun widgets() {
        switch(row(26, 20), label("options.recognize"), { draft.enabled }) {
            draft = draft.copy(enabled = !draft.enabled)
        }
        val outputs = columns(48, 2, 19)
        checkbox(outputs[0], label("options.chat"), { draft.chat }) {
            draft = draft.copy(chat = !draft.chat)
        }
        checkbox(outputs[1], label("options.bubbles"), { draft.bubbles }) {
            draft = draft.copy(bubbles = !draft.bubbles)
        }

        val sliders = columns(76, 3, 21)
        slider(sliders[0], "options.duration", CaptionSettings.sec, { draft.seconds }, { label("value.seconds", draft.seconds) }) {
            draft = draft.copy(seconds = it)
        }
        slider(sliders[1], "options.distance", CaptionSettings.dst, { draft.distance },
            { label("value.blocks", draft.distance) }) { draft = draft.copy(distance = it) }
        slider(sliders[2], "options.scale", CaptionSettings.scale_, { draft.scale }, { "${draft.scale}%" }) {
            draft = draft.copy(scale = it)
        }

        val footer = row(panel.height - 27, 19)
        back(footer.copy(width = 64))
        action(footer.copy(x = footer.right - 73, width = 73), { label("ui.done") }, style = ButtonStyle.FILLED, pressed = ::save)
    }

    private fun slider(box: Box, title: String, range: IntRange, value: () -> Int, reading: () -> String, changed: (Int) -> Unit) {
        slider(box, { label(title) }, range.first.toDouble()..range.last.toDouble(), { value().toDouble() },
            enabled = { draft.bubbles }, changed = { changed(it.roundToInt()) }, reading = reading, keyboardStep = 1.0)
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        row(26, 20).fill(rectangles, Theme.plateContainer, 7)
        val divider = row(70)
        Theme.divider(rectangles, divider.x, divider.y, divider.width)

        if (draft.bubbles != inWorld) {
            inWorld = draft.bubbles
            sample.snapTo(0f)
            sample.animateTo(1f)
        }
        val appearance = sample.valueAt()

        val status = when {
            saveFailed -> "status.save_failed"
            !draft.hasOutput -> "status.no_output"
            draft.enabled && VoiceCaptionsClient.status == VoiceCaptionsClient.Status.FAILED -> "status.retry"
            draft.enabled && VoiceCaptionsClient.status == VoiceCaptionsClient.Status.LOADING -> "status.loading_short"
            else -> null
        }
        if (status != null) {
            val color = if (saveFailed || status == "status.retry") Theme.warning else Theme.plateMuted
            val message = VoiceFont.REGULAR.trim(label(status), panel.width - 28f, 9f)
            text.centered(message, panel.center, panel.y + 115f, color, size = 9f)
        } else if (draft.bubbles) {
            val area = row(102, 38)
            val density = mc.window.guiScale.coerceAtLeast(1)
            val pixels = (draft.scale * 0.065f * density).roundToInt()
            val key = pixels to density
            val card = preview?.takeIf { previewKey == key }
                ?: CaptionCard.create(null, label("preview.line"), 140, pixels.toFloat() / density).also {
                    previewKey = key
                    preview = it
                }
            val x = (area.center - card.width / 2f).roundToInt()
            val y = area.y + (area.height - card.height) / 2 + ((1f - appearance) * 4f).roundToInt()
            card.background(rectangles, x, y, appearance)
            card.text(text, x, y, appearance)
        } else {
            val line = label("chat", label("preview.player"), label("preview.line"))
            val sample = VoiceFont.REGULAR.trim(line, panel.width - 28f, 8f)
            text.onLayer(appearance, (1f - appearance) * 4f) {
                text.centered(sample, panel.center, panel.y + 115f, Theme.plateMuted, size = 8f)
            }
        }
    }

    private fun save() {
        try {
            VoiceCaptionsClient.apply(draft)
            onClose()
        } catch (failure: IOException) {
            VoiceCaptionsClient.logger.warn("Could not save caption settings", failure)
            saveFailed = true
        }
    }
}
