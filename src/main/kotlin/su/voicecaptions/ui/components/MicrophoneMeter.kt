package su.voicecaptions.ui.components

import kotlin.math.roundToInt
import su.voicecaptions.animation.Animation
import su.voicecaptions.animation.Easings
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.Theme
import su.voicecaptions.ui.label

class MicrophoneMeter(private val active: () -> Boolean, private val level: () -> Float, private val failed: () -> Boolean) {
    private val visibility = Animation(durationMillis = 210)
    private val position = Animation(durationMillis = 105, easing = Easings.OUT_CUBIC)

    fun draw(rectangles: RectangleRenderer, text: TextRenderer, box: Box) {
        if (box.width <= 0) return
        val opacity = visibility.animateTo(if (active()) 1f else 0f)
        val value = position.animateTo(level())
        if (opacity > 0f) {
            rectangles.onLayer(opacity, 2f * (1f - opacity)) {
                val track = box.copy(y = box.y + box.height / 2 - 2, height = 4)
                track.fill(rectangles, Theme.secondContainer, 2)
                track.copy(width = (track.width * value).roundToInt()).fill(rectangles, Theme.tertiary, 2)
            }
        }
        if (failed()) {
            val error = VoiceFont.REGULAR.trim(label("audio.test_failed"), box.width.toFloat(), 8f)
            text.centered(error, box.center, box.y + 3f, Theme.warning, size = 8f)
        }
    }
}
