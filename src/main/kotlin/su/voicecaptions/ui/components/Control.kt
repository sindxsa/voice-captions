package su.voicecaptions.ui.components

import su.voicecaptions.animation.Animation
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.Theme

abstract class Control(val box: Box, val label: () -> String, val enabled: () -> Boolean, private val pressed: () -> Unit) {
    private val hover = Animation(durationMillis = 135)
    private val click = Animation(durationMillis = 205)
    private val focus = Animation(durationMillis = 140)
    var offsetY = 0f

    fun contains(x: Double, y: Double) = box.contains(x, y - offsetY)

    fun feedback(hovered: Boolean, now: Long): Float {
        val intensity = hover.animateTo(if (hovered) 1f else 0f, now)
        return maxOf(intensity * 0.65f, click.valueAt(now))
    }

    fun activate() {
        click.snapTo(1f)
        click.animateTo(0f)
        pressed()
    }

    fun focusRing(rectangles: RectangleRenderer, focused: Boolean, radius: Int, now: Long) {
        val intensity = focus.animateTo(if (focused) 1f else 0f, now)
        if (intensity > 0f) rectangles.onLayer(intensity, 0f) { Theme.focus(rectangles, box, radius) }
    }

    open fun narration() = label()

    abstract fun render(rectangles: RectangleRenderer, text: TextRenderer, focused: Boolean, enabled: Boolean, dragging: Boolean, feedback: Float, now: Long)
}
