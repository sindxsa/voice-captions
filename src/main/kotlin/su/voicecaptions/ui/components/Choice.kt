package su.voicecaptions.ui.components

import net.minecraft.util.ARGB
import su.voicecaptions.animation.Animation
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.Theme

class Choice(box: Box, label: String, private val selected: () -> Boolean, choose: () -> Unit) :
    Control(box, { label }, { true }, choose) {
    private val selection = Animation(if (selected()) 1f else 0f, 150)

    override fun narration() = "${label()} ${captionText(if (selected()) "ui.on" else "ui.off").string}"

    override fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long) {
        val active = selection.animateTo(if (selected()) 1f else 0f, now)
        val color = ARGB.srgbLerp(active, Theme.plateMuted, Theme.secondaryContainer)
        val fill = ARGB.srgbLerp(active, Theme.plateContainerHigh, Theme.secondContainer)
        if (active > 0f || feedback > 0f) box.fill(rectangles, ARGB.multiplyAlpha(fill, maxOf(active, feedback)), box.height / 2)
        focusRing(rectangles, focused && enabled, box.height / 2, now)
        val label = VoiceFont.BOLD.trim(label(), box.width - 14f, 9f)
        text.centered(label, box.center, box.y + (box.height - 11f) * 0.5f, color, VoiceFont.BOLD, 9f)
    }
}
