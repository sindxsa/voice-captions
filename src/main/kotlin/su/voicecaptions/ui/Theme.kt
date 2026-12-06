package su.voicecaptions.ui

import net.minecraft.util.ARGB
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.Box
import java.awt.Color

/**
 * https://material-foundation.github.io/material-theme-builder/
 * https://m3.material.io/
 */

object Theme {
    val primary = Color(222, 193, 241, 255).rgb
    val primaryOn = Color(65, 38, 79, 255).rgb
    val primaryContainer = Color(89, 64, 103, 255).rgb
    val secondContainer = Color(73, 60, 80, 255).rgb
    val secondaryContainer = Color(234, 221, 249, 255).rgb
    val plate = Color(28, 24, 29, 255).rgb
    val plateContainer = Color(39, 34, 40, 255).rgb
    val plateContainerHigh = Color(49, 42, 50, 255).rgb
    val plateVariant = Color(80, 68, 79, 255).rgb
    val text = Color(244, 234, 240, 255).rgb
    val plateMuted = Color(209, 194, 203, 255).rgb
    val outline = Color(162, 148, 159, 255).rgb
    val outlineVariant = Color(85, 71, 80, 255).rgb
    val tertiary = Color(181, 214, 195, 255).rgb
    val warm = Color(241, 199, 181, 255).rgb
    val micCard = Color(43, 35, 39, 255).rgb
    val outputCard = Color(37, 36, 42, 255).rgb
    val warning = Color(255, 180, 171, 255).rgb
    val screenOverlay = Color(13, 11, 18, 102).rgb
    val captionBackground = Color(22, 19, 26, 204).rgb

    fun panel(batch: RectangleRenderer, box: Box) {
        box.copy(x = box.x - 3, y = box.y + 1, width = box.width + 6, height = box.height + 4).fill(batch, Color(0, 0, 0, 41).rgb, 18)
        box.fill(batch, plate, 16)
        box.fill(batch, outlineVariant, 16, stroke = 1f)
    }

    fun outline(batch: RectangleRenderer, box: Box, radius: Int, feedback: Float, resting: Int = 0, width: Float = 1f) {
        if (feedback <= 0f && resting == 0) return
        val base = if (resting == 0) ARGB.transparent(primary) else resting
        val target = if (resting == 0) ARGB.multiplyAlpha(primary, 0.55f) else primary
        val color = ARGB.srgbLerp(feedback, base, target)
        box.fill(batch, color, radius, stroke = width)
    }

    fun focus(batch: RectangleRenderer, box: Box, radius: Int) {
        Box(box.x - 2, box.y - 2, box.width + 4, box.height + 4).fill(batch, primary, radius + 2, stroke = 1f)
    }

    fun divider(batch: RectangleRenderer, x: Int, y: Int, width: Int) {
        batch.add(x, y, width, 1, outlineVariant, radius = 0)
    }

    fun section(text: TextRenderer, label: String, x: Int, y: Int, color: Int = primary) {
        text.add(label, x.toFloat(), y.toFloat(), color, VoiceFont.BOLD, 9f)
    }

    fun disabled(color: Int) = ARGB.srgbLerp(0.60f, color, plateContainer)
}

enum class ButtonStyle(val fill: Int, val text: Int) {
    FILLED(Theme.primary, Theme.primaryOn),
    TONAL(Theme.secondContainer, Theme.secondaryContainer),
    OUTLINED(0, Theme.primary),
    TEXT(0, Theme.primary),
    LIST(Theme.plateContainer, Theme.text),
    DEVICE(Theme.plateContainerHigh, Theme.text),
    RECORD(Theme.micCard, Theme.warm),
}
