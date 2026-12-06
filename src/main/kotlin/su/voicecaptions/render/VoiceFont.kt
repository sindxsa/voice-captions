package su.voicecaptions.render

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.textures.FilterMode
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.util.ARGB
import org.joml.Matrix3x2f
import su.voicecaptions.id
import su.voicecaptions.mc
import su.voicecaptions.render.GlyphAtlas.Glyph
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

val empty = Glyph(0, 0, 0, 0, 0, 0, 0f)

enum class VoiceFont(private val file: String, private val fallbackFile: String? = null) {
    REGULAR("sf_regular.ttf", "Inter-Regular.ttf"),
    BOLD("sf_bold.ttf", "Inter-Bold.ttf"),
    SYMBOLS("material-rounded.ttf");

    private val regex = Regex("\\s+")

    private val faces by lazy {
        listOfNotNull(file, fallbackFile).map { name ->
            checkNotNull(VoiceFont::class.java.getResourceAsStream("/assets/voicecaptions/fonts/$name")).use {
                Font.createFont(Font.TRUETYPE_FONT, it)
            }
        }
    }

    private val atlases = mutableMapOf<Int, GlyphAtlas>()

    fun raster(size: Float): FontRaster {
        val density = mc.window.guiScale.coerceAtLeast(1)
        val pixels = (size * density).roundToInt().coerceAtLeast(1)
        val atlas = atlases.getOrPut(pixels) {
            val characters = if (this == SYMBOLS) {
                listOf(0xe5c4, 0xe5ca, 0xe5cc, 0xe01c, 0xe1b8, 0xf233, 0xe029, 0xe047, 0xe429, 0xe050)
            } else {
                listOf(0x20..0x17f, 0x400..0x52f, 0x2000..0x206f).flatten()
            }
            GlyphAtlas(file.substringBefore('.'), pixels, faces, characters)
        }
        return FontRaster(atlas, 1f / density)
    }

    fun width(text: String, size: Float = 10f): Float = raster(size).width(text)

    fun trim(text: String, width: Float, size: Float = 10f): String {
        if (width <= 0f) return ""
        val raster = raster(size)
        if (raster.width(text) <= width) return text
        val ellipsis = "…"
        val available = width - raster.width(ellipsis)
        if (available < 0f) return ""
        var used = 0f
        var end = 0
        while (end < text.length) {
            val codePoint = text.codePointAt(end)
            used += raster.atlas.glyph(codePoint).advance * raster.pixel
            if (used > available) break
            end += Character.charCount(codePoint)
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }

    fun wrap(text: String, width: Float, size: Float = 10f, limit: Int = 5): List<String> {
        val words = text.trim().split(regex).filter(String::isNotEmpty)
        val lines = ArrayList<String>(limit)
        val raster = raster(size)
        var line = ""
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (raster.width(candidate) <= width) {
                line = candidate
            } else {
                if (lines.size == limit - 1) {
                    lines += trim("$candidate …", width, size)
                    return lines
                }
                if (line.isNotEmpty()) lines += line
                line = trim(word, width, size)
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }
}

data class FontRaster(val atlas: GlyphAtlas, val pixel: Float) {
    fun width(text: String): Float {
        var advance = 0f
        text.codePoints().forEach { advance += atlas.glyph(it).advance }
        return advance * pixel
    }
}

class TextRenderer(private val graphics: GuiGraphicsExtractor, private val opacity: Float = 1f) {
    private val batches = mutableMapOf<GlyphAtlas, MutableList<TextRun>>()
    private var layerOpacity = 1f
    private var layerY = 0f

    fun onLayer(alpha: Float, offsetY: Float, draw: () -> Unit) {
        val previousOpacity = layerOpacity
        val previousY = layerY
        layerOpacity *= alpha
        layerY += offsetY
        try {
            draw()
        } finally {
            layerOpacity = previousOpacity
            layerY = previousY
        }
    }

    fun add(text: String, x: Float, y: Float, color: Int, font: VoiceFont = VoiceFont.REGULAR, size: Float = 10f) {
        if (text.isEmpty()) return
        add(text, x, y, color, font.raster(size))
    }

    fun centered(text: String, center: Float, y: Float, color: Int, font: VoiceFont = VoiceFont.REGULAR, size: Float = 10f) {
        if (text.isEmpty()) return
        val raster = font.raster(size)
        add(text, center - raster.width(text) * 0.5f, y, color, raster)
    }

    fun symbol(codePoint: Int, centerX: Float, centerY: Float, color: Int, size: Float) {
        val raster = VoiceFont.SYMBOLS.raster(size)
        val glyph = raster.atlas.glyph(codePoint)
        val x = centerX - (glyph.offsetX + glyph.width * 0.5f) * raster.pixel
        val y = centerY - (raster.atlas.ascent + glyph.offsetY + glyph.height * 0.5f) * raster.pixel
        add(Character.toString(codePoint), x, y, color, raster)
    }

    private fun add(text: String, x: Float, y: Float, color: Int, raster: FontRaster) {
        val alpha = opacity * layerOpacity
        if (alpha <= 0f) return
        val pixel = raster.pixel
        val alignedX = (x / pixel).roundToInt() * pixel
        val alignedY = (y / pixel).roundToInt() * pixel + layerY
        batches.getOrPut(raster.atlas, ::mutableListOf).add(
            TextRun(text, alignedX, alignedY, ARGB.multiplyAlpha(color, alpha), pixel, Matrix3x2f(graphics.pose()))
        )
    }

    fun submit() {
        val scissor = graphics.scissorStack.peek()
        for ((atlas, runs) in batches) {
            val bounds = runs.map { it.bounds(atlas) }
            val left = bounds.minOf(ScreenRectangle::left)
            val top = bounds.minOf(ScreenRectangle::top)
            val right = bounds.maxOf(ScreenRectangle::right)
            val bottom = bounds.maxOf(ScreenRectangle::bottom)
            val area = ScreenRectangle(left, top, right - left, bottom - top)
            val visible = if (scissor == null) area else scissor.intersection(area)
            if (visible != null) {
                graphics.guiRenderState.addGuiElement(Batch(atlas, atlas.texture, runs.toList(), visible, scissor))
            }
        }
        batches.clear()
    }

    private data class TextRun(val text: String, val x: Float, val y: Float, val color: Int, val pixel: Float, val transform: Matrix3x2f, ) {
        fun bounds(atlas: GlyphAtlas): ScreenRectangle {
            val width = FontRaster(atlas, pixel).width(text)
            return ScreenRectangle(floor(x).toInt() - 2, floor(y).toInt() - 2, ceil(width).toInt() + 5, ceil(atlas.lineHeight * pixel).toInt() + 5).transformMaxBounds(transform)
        }
    }

    private class Batch(private val atlas: GlyphAtlas, private val texture: TextureSetup, private val runs: List<TextRun>, private val bounds: ScreenRectangle, private val scissor: ScreenRectangle?) : GuiElementRenderState {
        override fun bounds() = bounds
        override fun scissorArea() = scissor
        override fun pipeline() = RenderPipelines.GUI_TEXTURED
        override fun textureSetup() = texture

        override fun buildVertices(consumer: VertexConsumer) {
            for ((text, x, y, color, pixel, pose) in runs) {
                var pen = x
                text.codePoints().forEach { codePoint ->
                    val glyph = atlas.glyph(codePoint)
                    if (glyph.width > 0 && glyph.height > 0) {
                        val left = pen + glyph.offsetX * pixel
                        val top = y + (atlas.ascent + glyph.offsetY) * pixel
                        val right = left + glyph.width * pixel
                        val bottom = top + glyph.height * pixel
                        val u0 = glyph.x / atlas.width.toFloat()
                        val v0 = glyph.y / atlas.height.toFloat()
                        val u1 = (glyph.x + glyph.width) / atlas.width.toFloat()
                        val v1 = (glyph.y + glyph.height) / atlas.height.toFloat()
                        consumer.addVertexWith2DPose(pose, left, top).setUv(u0, v0).setColor(color)
                        consumer.addVertexWith2DPose(pose, left, bottom).setUv(u0, v1).setColor(color)
                        consumer.addVertexWith2DPose(pose, right, bottom).setUv(u1, v1).setColor(color)
                        consumer.addVertexWith2DPose(pose, right, top).setUv(u1, v0).setColor(color)
                    }
                    pen += glyph.advance * pixel
                }
            }
        }
    }
}

@Suppress("CanBeVal")
class GlyphAtlas(name: String, pixelSize: Int, faces: List<Font>, characters: List<Int>) {
    private val context = FontRenderContext(AffineTransform(), true, true)
    private val fonts = faces.map { it.deriveFont(pixelSize.toFloat()) }
    private val metrics = fonts.first().getLineMetrics("Ag", context)
    val ascent = metrics.ascent
    val lineHeight = metrics.height
    val width = if (characters.size <= 16) maxOf(64, pixelSize * 4) else (pixelSize * 22).coerceIn(256, 2048)
    val height: Int
    private val glyphs: Map<Int, Glyph>

    init {
        var x = 2
        var y = 2
        var rowHeight = 0
        glyphs = buildMap {
            for (code in characters) {
                val font = fonts.firstOrNull { it.canDisplay(code) } ?: continue
                val vector = font.createGlyphVector(context, Character.toString(code))
                val bounds = vector.getGlyphPixelBounds(0, context, 0f, 0f)
                if (x + bounds.width + 2 > width) {
                    x = 2
                    y += rowHeight + 2
                    rowHeight = 0
                }
                put(code, Glyph(x, y, bounds.width, bounds.height, bounds.x, bounds.y, vector.getGlyphMetrics(0).advance))
                x += bounds.width + 2
                rowHeight = maxOf(rowHeight, bounds.height)
            }
        }
        height = y + rowHeight + 2
    }

    val texture: TextureSetup by lazy {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            graphics.color = Color.WHITE
            for ((code, glyph) in glyphs) {
                val font = fonts.first { it.canDisplay(code) }
                val vector = font.createGlyphVector(context, Character.toString(code))
                graphics.drawGlyphVector(vector, (glyph.x - glyph.offsetX).toFloat(), (glyph.y - glyph.offsetY).toFloat())
            }
        } finally {
            graphics.dispose()
        }
        val pixels = NativeImage(width, height, false)
        for (row in 0 until height) {
            for (column in 0 until width) {
                val alpha = ARGB.alpha(image.getRGB(column, row))
                pixels.setPixel(column, row, ARGB.white(alpha))
            }
        }
        val atlasId = id("font/${name.lowercase()}/$pixelSize")
        val texture = DynamicTexture({ atlasId.toString() }, pixels)
        mc.textureManager.register(atlasId, texture)
        TextureSetup.singleTexture(texture.textureView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
    }

    fun glyph(codePoint: Int) = glyphs[codePoint] ?: glyphs['?'.code] ?: empty

    data class Glyph(val x: Int, val y: Int, val width: Int, val height: Int, val offsetX: Int, val offsetY: Int, val advance: Float)
}
