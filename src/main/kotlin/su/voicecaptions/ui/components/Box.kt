package su.voicecaptions.ui.components

import su.voicecaptions.render.RectangleRenderer

data class Box(val x: Int, val y: Int, val width: Int, val height: Int) {
    val center get() = x + width / 2f
    val right get() = x + width
    val bottom get() = y + height

    fun contains(x: Double, y: Double) = x >= this.x && y >= this.y && x < this.x + width && y < this.y + height

    fun fill(batch: RectangleRenderer, color: Int, radius: Int, stroke: Float = 0f) =
        batch.add(x, y, width, height, color, radius = radius, stroke = stroke)
}
