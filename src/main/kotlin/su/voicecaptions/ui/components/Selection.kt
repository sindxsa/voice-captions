package su.voicecaptions.ui.components

import kotlin.math.roundToInt
import net.minecraft.util.ARGB
import su.voicecaptions.animation.Animation
import su.voicecaptions.animation.Easings
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.VoiceIcon
import su.voicecaptions.ui.Theme

class Selection(
    box: Box, label: String, private val checked: () -> Boolean, enabled: () -> Boolean,
    private val checkbox: Boolean, pressed: () -> Unit,
) : Control(box, { label }, enabled, pressed) {
    private val toggle = Animation(if (checked()) 1f else 0f, 200, Easings.IN_OUT_CUBIC)

    override fun narration() = "${label()} ${captionText(if (checked()) "ui.on" else "ui.off").string}"

    override fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long) {
        val position = toggle.animateTo(if (checked()) 1f else 0f, now)
        if (feedback > 0f && enabled) {
            box.fill(rectangles, ARGB.multiplyAlpha(Theme.plateContainerHigh, feedback * 0.65f), 7)
        }
        focusRing(rectangles, focused && enabled, 7, now)

        val color = if (enabled) Theme.text else Theme.disabled(Theme.text)
        val accent = if (enabled) Theme.primary else Theme.disabled(Theme.primary)
        val outline = if (enabled) Theme.outline else Theme.outlineVariant
        val centerY = box.y + box.height / 2
        val compactSwitch = box.height <= 16

        if (checkbox) {
            val mark = Box(box.x + 7, centerY - 6, 12, 12)
            if (position < 1f) mark.fill(rectangles, ARGB.multiplyAlpha(outline, 1f - position), 2, 1f)
            if (position > 0f) {
                mark.fill(rectangles, ARGB.multiplyAlpha(accent, position), 2)
                val markOpacity = ((position - 0.2f) / 0.8f).coerceIn(0f, 1f)
                VoiceIcon.CHECK.draw(text, mark.center, centerY + 2f * (1f - markOpacity),
                    ARGB.multiplyAlpha(Theme.primaryOn, markOpacity), 12f)
            }
        } else if (compactSwitch) {
            val track = Box(box.right - 29, centerY - 6, 23, 12)
            val trackFill = ARGB.srgbLerp(position, Theme.plateVariant, accent)
            track.fill(rectangles, if (enabled) ARGB.srgbLerp(feedback * 0.14f, trackFill, Theme.text) else trackFill, 6)
            if (position < 1f) {
                val border = if (enabled) ARGB.srgbLerp(feedback * 0.25f, outline, Theme.primary) else outline
                track.fill(rectangles, ARGB.multiplyAlpha(border, 1f - position), 6, 1f)
            }
            val size = (6 + 2 * position).roundToInt()
            val left = track.x + (6 + 11 * position).roundToInt() - size / 2
            val knobColor = ARGB.srgbLerp(position, outline, Theme.primaryOn)
            Box(left, centerY - size / 2, size, size).fill(rectangles, knobColor, 6)
        } else {
            val track = Box(box.right - 33, centerY - 7, 26, 14)
            val trackFill = ARGB.srgbLerp(position, Theme.plateVariant, accent)
            track.fill(rectangles, if (enabled) ARGB.srgbLerp(feedback * 0.14f, trackFill, Theme.text) else trackFill, 7)
            if (position < 1f) {
                val border = if (enabled) ARGB.srgbLerp(feedback * 0.25f, outline, Theme.primary) else outline
                track.fill(rectangles, ARGB.multiplyAlpha(border, 1f - position), 7, 1f)
            }
            val size = (8 + 2 * position).roundToInt()
            val left = track.x + (7 + 12 * position).roundToInt() - size / 2
            val knobColor = ARGB.srgbLerp(position, outline, Theme.primaryOn)
            Box(left, centerY - size / 2, size, size).fill(rectangles, knobColor, 7)
        }

        val left = box.x + if (checkbox) 25f else 9f
        val rightReserved = when {
            checkbox -> 28f
            compactSwitch -> 39f
            else -> 44f
        }
        val label = VoiceFont.REGULAR.trim(label(), box.width - rightReserved, 9f)
        text.add(label, left, box.y + (box.height - 11f) * 0.5f, color, size = 9f)
    }
}
