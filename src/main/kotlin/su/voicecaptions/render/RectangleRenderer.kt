package su.voicecaptions.render

import com.mojang.blaze3d.PrimitiveTopology
import com.mojang.blaze3d.GpuFormat
import com.mojang.blaze3d.pipeline.BlendFunction
import com.mojang.blaze3d.pipeline.ColorTargetState
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.util.ARGB
import org.joml.Matrix3x2f
import su.voicecaptions.id
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val format = VertexFormat.builder(0)
    .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
    .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
    .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
    .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
    .build()

private val pipeline = RenderPipeline.builder()
    .withLocation(id("pipeline/rectangle"))
    .withVertexShader(id("core/rectangle"))
    .withFragmentShader(id("core/rectangle"))
    .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
    .withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT))
    .withVertexBinding(0, format)
    .withPrimitiveTopology(PrimitiveTopology.QUADS)
    .withCull(false)
    .build()

class RectangleRenderer(private val opacity: Float = 1f) {
    private val plates = ArrayList<Plate>()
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

    fun add(x: Int, y: Int, width: Int, height: Int, top: Int, bottom: Int = top, radius: Int = 6, stroke: Float = 0f) {
        val alpha = opacity * layerOpacity
        if (width > 0 && height > 0 && alpha > 0f) plates += Plate(x.toFloat(), y + layerY, width.toFloat(), height.toFloat(),
            ARGB.multiplyAlpha(top, alpha), ARGB.multiplyAlpha(bottom, alpha), radius, stroke)
    }

    fun submit(graphics: GuiGraphicsExtractor) {
        if (plates.isEmpty()) return
        val transform = Matrix3x2f(graphics.pose())
        val clip = graphics.scissorStack.peek()
        val left = floor(plates.minOf { it.x } - 1).toInt()
        val top = floor(plates.minOf { it.y } - 1).toInt()
        val right = ceil(plates.maxOf { it.x + it.width } + 1).toInt()
        val bottom = ceil(plates.maxOf { it.y + it.height } + 1).toInt()
        val bounds = ScreenRectangle(left, top, right - left, bottom - top).transformMaxBounds(transform)
        val visible = if (clip == null) bounds else clip.intersection(bounds)
        if (visible != null) graphics.guiRenderState.addGuiElement(Batch(plates.toList(), transform, clip, visible))
        plates.clear()
    }

    private class Batch(private val plates: List<Plate>, private val transform: Matrix3x2f, private val clip: ScreenRectangle?, private val bounds: ScreenRectangle) : GuiElementRenderState {
        override fun bounds() = bounds
        override fun scissorArea() = clip
        override fun textureSetup(): TextureSetup = TextureSetup.noTexture()
        override fun pipeline() = pipeline

        override fun buildVertices(consumer: VertexConsumer) {
            for ((x, y, width, height, top, bottom, radius, stroke) in plates) {
                val halfWidth = width * 0.5f + 1
                val halfHeight = height * 0.5f + 1
                val left = x - 1
                val upper = y - 1
                val right = x + width + 1
                val lower = y + height + 1

                val units = (stroke * 16f).roundToInt()
                consumer.addVertexWith2DPose(transform, left, upper).setUv(-halfWidth, -halfHeight).setColor(top).setUv1(radius, units)
                consumer.addVertexWith2DPose(transform, left, lower).setUv(-halfWidth, halfHeight).setColor(bottom).setUv1(radius, units)
                consumer.addVertexWith2DPose(transform, right, lower).setUv(halfWidth, halfHeight).setColor(bottom).setUv1(radius, units)
                consumer.addVertexWith2DPose(transform, right, upper).setUv(halfWidth, -halfHeight).setColor(top).setUv1(radius, units)
            }
        }
    }

    private data class Plate(val x: Float, val y: Float, val width: Float, val height: Float, val top: Int, val bottom: Int, val radius: Int, val stroke: Float)
}
