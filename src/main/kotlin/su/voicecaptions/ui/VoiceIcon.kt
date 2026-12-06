package su.voicecaptions.ui

import su.voicecaptions.render.TextRenderer

/**
 * url: https://fonts.google.com/icons
 */
enum class VoiceIcon(private val glyph: Int) {
    BACK(0xe5c4),
    CHECK(0xe5ca),
    CHEVRON(0xe5cc),
    CAPTIONS(0xe01c),
    WAVE(0xe1b8),
    GROUP(0xf233),
    MIC(0xe029),
    STOP(0xe047),
    TUNE(0xe429),
    SOUND(0xe050);

    fun draw(batch: TextRenderer, centerX: Float, centerY: Float, color: Int, size: Float = 13f) {
        batch.symbol(glyph, centerX, centerY, color, size)
    }
}