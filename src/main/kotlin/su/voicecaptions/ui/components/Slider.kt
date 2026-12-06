package su.voicecaptions.ui.components

import kotlin.math.roundToInt
import net.minecraft.util.ARGB
import su.voicecaptions.animation.Animation
import su.voicecaptions.animation.Easings
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.Theme

class Slider(
    box: Box, label: () -> String, enabled: () -> Boolean,
    private val range: ClosedFloatingPointRange<Double>, private val get: () -> Double,
    private val changed: (Double) -> Unit, val saved: () -> Unit, private val reading: (() -> String)?,
    private val keyboardStep: Double?, private val inlineReading: Boolean,
) : Control(box, label, enabled, {}) {
    private val span get() = range.endInclusive - range.start
    private val start get() = box.x + 8
    private val end get() = maxOf(start + 1, box.right - if (inlineReading) 45 else 8)
    private val position = Animation(fraction(), 125, Easings.OUT_QUINT)
    private val highlight = Animation(durationMillis = 110)

    private fun fraction() = if (span > 0) ((get() - range.start) / span).toFloat().coerceIn(0f, 1f) else 0f

    override fun narration() = listOfNotNull(label(), reading?.invoke()).joinToString(" ")

    fun move(x: Double) {
        val fraction = ((x - start) / (end - start)).coerceIn(0.0, 1.0)
        changed(range.start + fraction * span)
    }

    fun step(direction: Int): Boolean {
        val step = keyboardStep ?: (span / 20.0).coerceAtLeast(0.01)
        changed((get() + direction * step).coerceIn(range))
        saved()
        return true
    }

    fun edge(maximum: Boolean): Boolean {
        changed(if (maximum) range.endInclusive else range.start)
        saved()
        return true
    }

    override fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long) {
        if (enabled && feedback > 0f) {
            box.fill(rectangles, ARGB.multiplyAlpha(Theme.plateContainerHigh, feedback * 0.6f), 7)
        }
        val active = if (enabled) Theme.primary else Theme.disabled(Theme.primary)
        val inactive = if (enabled) Theme.secondContainer else Theme.plateContainerHigh
        val fraction = fraction()
        val visual = if (dragging) position.snapTo(fraction) else position.animateTo(fraction, now)
        val handle = start + ((end - start) * visual).roundToInt()
        val labelY = if (box.height >= 20) box.y + 1f else box.y.toFloat()
        val center = if (inlineReading) box.y + box.height / 2 else box.bottom - 5
        val emphasis = highlight.animateTo(if (enabled && (dragging || focused)) 1f else feedback, now)
        val color = if (enabled) Theme.text else Theme.disabled(Theme.text)
        val value = reading?.invoke()
        val valueWidth = if (value == null) 0 else VoiceFont.BOLD.width(value, 8f).roundToInt() + 12
        if (!inlineReading) {
            val label = VoiceFont.REGULAR.trim(label(), box.width - 12f - valueWidth, 8.5f)
            text.add(label, start.toFloat(), labelY, color, size = 8.5f)
        }
        if (value != null) {
            val chip = if (inlineReading) Box(box.right - 39, center - 6, 34, 12)
            else Box(box.right - valueWidth - 5, labelY.toInt(), valueWidth, 11)
            if (inlineReading) chip.fill(rectangles, Theme.plateContainerHigh, 5)
            text.centered(value, chip.center, if (inlineReading) chip.y + 1f else labelY, active, VoiceFont.BOLD, 8f)
        }
        val gap = 5
        rectangles.add(start, center - 2, handle - gap - start, 4, active, radius = 2)
        rectangles.add(handle + gap, center - 2, end - handle - gap, 4, inactive, radius = 2)
        if (end - handle > 8) rectangles.add(end - 3, center - 1, 2, 2, active, radius = 1)
        val handleWidth = if (dragging) 2 else 3
        val handleHeight = if (inlineReading || box.height >= 20) 8 else 7
        if (emphasis > 0f && enabled) {
            rectangles.add(handle - 7, center - 7, 14, 14, ARGB.multiplyAlpha(active, 0.18f * emphasis), radius = 7)
        }
        rectangles.add(handle - handleWidth / 2, center - handleHeight / 2, handleWidth, handleHeight, active, radius = 2)
        focusRing(rectangles, focused && enabled, 7, now)
    }
}
