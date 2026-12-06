package su.voicecaptions.ui.components

import kotlin.math.roundToInt
import net.minecraft.client.input.KeyEvent
import net.minecraft.util.ARGB
import org.lwjgl.glfw.GLFW
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.Theme

class Input(box: Box, hint: String, val value: TextValue, private val search: Boolean) : Control(box, { hint }, { true }, {}) {
    override fun narration() = if (value.secret || value.text.isEmpty()) label() else "${label()} ${value.text}"

    fun handle(event: KeyEvent, clipboard: () -> String, copy: (String) -> Unit): Boolean {
        when {
            event.isSelectAll -> value.selected = true
            event.isPaste -> value.insert(clipboard().filter { it >= ' ' && it != '§' })
            event.isCopy -> if (!value.secret && value.selected) copy(value.text)
            event.isCut -> if (!value.secret && value.selected) {
                copy(value.text)
                value.insert("")
            }
            event.key() == GLFW.GLFW_KEY_BACKSPACE || event.key() == GLFW.GLFW_KEY_DELETE -> value.backspace()
            else -> return false
        }
        return true
    }

    override fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long) {
        val radius = if (search) 7 else 5
        box.fill(rectangles, ARGB.srgbLerp(feedback, Theme.plateContainer, Theme.plateContainerHigh), radius)
        Theme.outline(rectangles, box, radius, feedback, if (focused) Theme.primary else Theme.outlineVariant)
        val displayed = if (value.secret) "•".repeat(value.text.codePointCount(0, value.text.length)) else value.text
        val floatLabel = !search && (focused || displayed.isNotEmpty())
        val hint = displayed.isEmpty() && !floatLabel
        var visible = if (hint) label() else displayed
        val maxWidth = box.width - 14f
        while (visible.isNotEmpty() && VoiceFont.REGULAR.width(visible) > maxWidth) {
            visible = visible.substring(visible.offsetByCodePoints(0, 1))
        }
        val pen = box.x + 8 + VoiceFont.REGULAR.width(visible)
        val lineY = box.y + if (floatLabel) (box.height - 10f) * 0.5f + 2f else (box.height - 12f) * 0.5f
        if (floatLabel) {
            val caption = VoiceFont.REGULAR.trim(label(), box.width - 22f, 8f)
            val labelWidth = VoiceFont.REGULAR.width(caption, 8f).roundToInt()
            rectangles.add(box.x + 6, box.y - 2, labelWidth + 5, 6, Theme.plate, radius = 0)
            text.add(caption, box.x + 8f, box.y - 5f, if (focused) Theme.primary else Theme.plateMuted, size = 8f)
        }
        if (focused && value.selected && displayed.isNotEmpty()) {
            rectangles.add(box.x + 7, lineY.toInt(), (pen - box.x - 6).roundToInt(), 12, Theme.primaryContainer, radius = 2)
        } else if (focused && now / 500_000_000 % 2 == 0L) {
            rectangles.add(pen.roundToInt(), lineY.toInt(), 1, 11, Theme.primary, radius = 0)
        }
        text.add(visible, box.x + 8f, lineY, if (hint) Theme.plateMuted else Theme.text)
    }
}
