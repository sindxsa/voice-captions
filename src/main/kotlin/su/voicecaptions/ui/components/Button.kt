package su.voicecaptions.ui.components

import net.minecraft.util.ARGB
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.ButtonStyle
import su.voicecaptions.ui.VoiceIcon
import su.voicecaptions.ui.Theme

class Button(box: Box, label: () -> String, enabled: () -> Boolean, private val style: ButtonStyle, private val getIcon: () -> VoiceIcon?, pressed: () -> Unit) : Control(box, label, enabled, pressed) {
    override fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long) {
        val list = style == ButtonStyle.LIST
        val device = style == ButtonStyle.DEVICE
        val record = style == ButtonStyle.RECORD

        val radius = if (list || device || record) 6 else box.height / 2
        if (style.fill != 0 || feedback > 0f && enabled) {
            val base = if (style.fill == 0) Theme.plateContainer else style.fill
            val fill = when {
                !enabled -> Theme.plateContainer
                style.fill == 0 -> ARGB.multiplyAlpha(ARGB.srgbLerp(0.12f, base, style.text), feedback)
                feedback > 0f -> ARGB.srgbLerp(feedback * 0.18f, base, style.text)
                else -> base
            }
            box.fill(rectangles, fill, radius)
        }
        val showFocus = focused && enabled
        if (style == ButtonStyle.OUTLINED && !showFocus) {
            Theme.outline(rectangles, box, radius, if (enabled) feedback else 0f, if (enabled) Theme.outline else Theme.outlineVariant)
        }
        focusRing(rectangles, showFocus, radius, now)
        val color = if (enabled) style.text else Theme.disabled(Theme.text)

        val icon = getIcon()

        val titleWidth = box.width - when {
            device -> 39f
            record -> 24f
            icon != null -> 25f
            else -> 12f
        }

        val title = VoiceFont.BOLD.trim(label(), titleWidth, 9f)
        val y = box.y + (box.height - 11f) * 0.5f
        val iconY = box.y + box.height * 0.5f
        if (record) {
            val marker = box.copy(x = box.x + 8, y = box.y + (box.height - 6) / 2, width = 6, height = 6)
            if (icon == null) marker.fill(rectangles, color, 3)
            else icon.draw(text, marker.center, iconY, color, 12f)
            text.add(title, box.x + 19f, y, color, VoiceFont.BOLD, 9f)
        } else if (device) {
            icon?.draw(text, box.x + 12f, iconY, Theme.primary)
            text.add(title, box.x + 23f, y, color, size = 9f)
            VoiceIcon.CHEVRON.draw(text, box.right - 10f + feedback * 2f, iconY, Theme.plateMuted, 12f)
        } else if (list) {
            text.add(title, box.x + 10f, y, color, size = 9f)
            icon?.draw(text, box.right - 13f + feedback * 2f, iconY, color)
        } else if (icon != null) {
            val left = box.center - (VoiceFont.BOLD.width(title, 9f) + 17) * 0.5f
            val shift = if (icon == VoiceIcon.BACK) -feedback * 1.5f else 0f
            icon.draw(text, left + 6f + shift, iconY, color)
            text.add(title, left + 17f, y, color, VoiceFont.BOLD, 9f)
        } else text.centered(title, box.center, y, color, VoiceFont.BOLD, 9f)
    }
}
