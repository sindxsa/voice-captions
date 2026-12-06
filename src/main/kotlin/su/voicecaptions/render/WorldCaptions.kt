package su.voicecaptions.render

import net.minecraft.client.DeltaTracker
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.util.ARGB
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import org.joml.Matrix4f
import org.joml.Vector4f
import su.voicecaptions.CaptionSettings
import su.voicecaptions.animation.Easings
import su.voicecaptions.mc
import su.voicecaptions.ui.Theme
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class WorldCaptions {
    private val bubbles = ArrayDeque<SpeakerBubble>(16)
    private var lastFrameNanos = 0L

    fun add(level: ClientLevel, speaker: UUID, generation: Long, name: String, message: String, seconds: Int) {
        val text = message.trim()
        if (text.isEmpty()) return
        val now = now()
        prune(level, now)

        val existing = bubbles.firstOrNull { it.level === level && it.speaker == speaker }
        val bubble = if (existing != null) {
            bubbles.remove(existing)
            existing
        } else {
            if (bubbles.size == 16) bubbles.removeFirst()
            SpeakerBubble(level, speaker, now)
        }
        bubble.append(Utterance(generation, text, now, readingTime(text, seconds)))
        bubbles.addLast(bubble)
    }

    fun clear() = bubbles.clear()

    fun removeExpiredGenerations(isCurrent: (Long) -> Boolean) {
        val iterator = bubbles.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().removeExpiredGenerations(isCurrent)) iterator.remove()
        }
    }

    fun render(graphics: GuiGraphicsExtractor, delta: DeltaTracker, settings: CaptionSettings, viewer: LocalPlayer) {
        if (bubbles.isEmpty()) return
        val level = viewer.level() as ClientLevel
        val nowNanos = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f else ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastFrameNanos = nowNanos

        val now = TimeUnit.NANOSECONDS.toMillis(nowNanos)
        prune(level, now)
        if (bubbles.isEmpty()) return

        val maxCardWidth = minOf(136, graphics.guiWidth() - 8)
        if (maxCardWidth < 48) return

        val cameraState = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState
        if (!cameraState.initialized) return

        val projection = worldViewProjection() ?: return
        val cameraPosition = cameraState.pos
        val zoom = (cameraState.projectionMatrix.m11() / 1.43f).coerceAtLeast(0.5f)
        val smoothMove = 1f - exp(-dt * 18f)
        val smoothFade = 1f - exp(-dt * 14f)

        val candidates = ArrayList<Candidate>(bubbles.size)
        for (bubble in bubbles) {
            val player = level.getPlayerByUUID(bubble.speaker)
            if (player == null || player.isInvisibleTo(viewer) || player.isSpectator) {
                bubble.resetPlacement()
                continue
            }

            val partialTick = if (level.tickRateManager().isEntityFrozen(player)) 1f else delta.getGameTimeDeltaPartialTick(true)
            if (bubble.eyeHeight < 0f) bubble.eyeHeight = player.eyeHeight
            else bubble.eyeHeight += (player.eyeHeight - bubble.eyeHeight) * smoothMove

            val eyes = player.getPosition(partialTick).add(0.0, bubble.eyeHeight.toDouble(), 0.0)
            val distSq = eyes.distanceToSqr(cameraPosition)

            if (distSq > settings.distance.toDouble() * settings.distance) {
                bubble.visibility = 0f
                bubble.resetPlacement()
                continue
            }

            val dist = sqrt(distSq).toFloat()

            val losClear = level.clip(ClipContext(cameraPosition, eyes, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).type == HitResult.Type.MISS ||
                    level.clip(ClipContext(cameraPosition, eyes.add(0.0, 0.35, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).type == HitResult.Type.MISS

            bubble.visibility += ((if (losClear) 1f else 0f) - bubble.visibility) * smoothFade
            if (bubble.visibility <= 0.01f) {
                bubble.resetPlacement()
                continue
            }

            val anchorY = 0.66 + (dist * 0.005).coerceAtMost(0.16)
            val point = eyes.add(0.0, anchorY, 0.0).subtract(cameraPosition)
            val clip = projection.transform(Vector4f(point.x.toFloat(), point.y.toFloat(), point.z.toFloat(), 1f))
            if (clip.w <= 0f || !clip.isFinite) {
                bubble.resetPlacement()
                continue
            }
            val nx = clip.x / clip.w
            val ny = clip.y / clip.w
            if (nx !in -1.2f..1.2f || ny !in -1.25f..1.2f) {
                bubble.resetPlacement()
                continue
            }

            val entrance = Easings.OUT_CUBIC(((now - bubble.appearedAt) / 180f).coerceIn(0f, 1f))
            val fadeOut = Easings.IN_OUT_CUBIC(((bubble.maxExpires() - now) / 280f).coerceIn(0f, 1f))
            val distanceFade = ((settings.distance - dist) / (settings.distance * 0.18f).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val opacity = entrance * fadeOut * distanceFade * bubble.visibility
            if (opacity <= 0.01f) continue

            val distFactor = (5.0f / maxOf(dist / zoom, 5.0f)).pow(0.28f).coerceIn(0.65f, 1.0f)
            val scale = (settings.scale / 100f) * 0.84f * distFactor
            val card = bubble.card(maxCardWidth, 8f, mc.window.guiScale.coerceAtLeast(1))
            val centerX = (nx + 1f) * 0.5f * graphics.guiWidth()
            val bottomY = (1f - ny) * 0.5f * graphics.guiHeight() + (1f - entrance) * 3f
            candidates.add(Candidate(bubble, card, centerX, bottomY, scale, opacity, dist))
        }

        if (candidates.isEmpty()) return
        candidates.sortBy { it.dist }

        val occupied = ArrayList<FloatRect>(candidates.size)
        val placements = ArrayList<Placement>(candidates.size)
        val smoothLift = 1f - exp(-dt * 16f)

        for ((bubble, card, centerX, bottomY, scale, opacity) in candidates) {
            val scaledWidth = card.width * scale
            val scaledHeight = card.height * scale
            val left = (centerX - scaledWidth * 0.5f).coerceIn(4f, maxOf(4f, graphics.guiWidth() - 4f - scaledWidth))
            val targetBounds = findSpace(left, bottomY, scaledWidth, scaledHeight, occupied)
            if (targetBounds == null) {
                bubble.resetPlacement()
                continue
            }
            occupied.add(targetBounds)

            val targetLift = (bottomY - targetBounds.bottom).coerceAtLeast(0f)
            if (!bubble.hasPlacement) {
                bubble.liftY = targetLift
                bubble.hasPlacement = true
            } else {
                bubble.liftY += (targetLift - bubble.liftY) * smoothLift
            }

            val y = maxOf(4f, bottomY - bubble.liftY - scaledHeight)
            placements.add(Placement(card, left, y, scale, opacity))
        }

        val text = TextRenderer(graphics)
        for ((card, x, y, scale, opacity) in placements.asReversed()) {
            val pose = graphics.pose()
            pose.pushMatrix()
            pose.translate(x, y)
            pose.scale(scale, scale)
            try {
                val rectangles = RectangleRenderer()
                card.background(rectangles, 0, 0, opacity)
                rectangles.submit(graphics)
                card.text(text, 0, 0, opacity)
            } finally {
                pose.popMatrix()
            }
        }
        text.submit()
    }

    private fun worldViewProjection(): Matrix4f? {
        val renderState = mc.gameRenderer.gameRenderState()
        val camera = renderState.levelRenderState.cameraRenderState
        if (!camera.initialized) return null
        val options = renderState.optionsRenderState
        val entity = camera.entityRenderState
        val matrix = Matrix4f(camera.projectionMatrix)

        if (entity.isLiving) {
            if (entity.isDeadOrDying) {
                matrix.rotateZ(Math.toRadians((40f - 8000f / (minOf(entity.deathTime, 20f) + 200f)).toDouble()).toFloat())
            }
            if (entity.hurtTime >= 0f && entity.hurtDuration > 0) {
                var hurt = entity.hurtTime / entity.hurtDuration
                hurt = sin(hurt * hurt * hurt * hurt * PI).toFloat()
                matrix.rotateY(Math.toRadians(((-entity.hurtDir).toDouble())).toFloat())
                matrix.rotateZ(Math.toRadians((-hurt * 14f * options.damageTiltStrength)).toFloat())
                matrix.rotateY(Math.toRadians(entity.hurtDir.toDouble()).toFloat())
            }
        }

        if (options.bobView && entity.isPlayer) {
            val angle = entity.backwardsInterpolatedWalkDistance * PI
            matrix.translate((sin(angle) * entity.bob * 0.5).toFloat(), (-abs(cos(angle) * entity.bob)).toFloat(), 0f)
            matrix.rotateZ(Math.toRadians(sin(angle) * entity.bob * 3.0).toFloat())
            matrix.rotateX(Math.toRadians(abs(cos(angle - 0.2) * entity.bob) * 5.0).toFloat())
        }

        return matrix.mul(camera.viewRotationMatrix)
    }

    private fun prune(level: ClientLevel, now: Long) {
        val iterator = bubbles.iterator()
        while (iterator.hasNext()) {
            val bubble = iterator.next()
            if (bubble.level !== level || bubble.pruneExpired(now)) iterator.remove()
        }
    }

    private fun findSpace(left: Float, bottom: Float, width: Float, height: Float, occupied: List<FloatRect>): FloatRect? {
        var lower = bottom
        val right = left + width
        val byBottom = occupied.sortedByDescending { it.bottom }
        for ((left1, top, right1, bottom1) in byBottom) {
            if (left >= right1 + 3f || right <= left1 - 3f) continue
            if (lower > top - 3f && lower - height < bottom1 + 3f) lower = top - 3f
        }
        if (lower - height < 4f) return null
        return FloatRect(left, lower - height, right, lower)
    }

    private class Utterance(val generation: Long, val text: String, val created: Long, val duration: Long) {
        val expires get() = created + duration
    }

    private class SpeakerBubble(val level: ClientLevel, val speaker: UUID, val appearedAt: Long) {
        private val utterances = ArrayDeque<Utterance>(4)
        private var layout: CaptionCard? = null
        private var wrapWidth = 0
        private var fontSize = 0f
        private var density = 0

        var eyeHeight = -1f
        var visibility = 0f
        var liftY = 0f
        var hasPlacement = false

        fun resetPlacement() {
            hasPlacement = false
            liftY = 0f
        }

        fun append(utterance: Utterance) {
            utterances.addLast(utterance)
            while (utterances.size > 3) utterances.removeFirst()
            invalidate()
        }

        fun pruneExpired(now: Long): Boolean {
            if (utterances.removeAll { now >= it.expires }) invalidate()
            return utterances.isEmpty()
        }

        fun removeExpiredGenerations(isCurrent: (Long) -> Boolean): Boolean {
            if (utterances.removeAll { !isCurrent(it.generation) }) invalidate()
            return utterances.isEmpty()
        }

        fun maxExpires(): Long = utterances.maxOfOrNull { it.expires } ?: 0L

        fun card(width: Int, size: Float, density: Int): CaptionCard {
            layout?.takeIf { wrapWidth == width && fontSize == size && this.density == density }?.let { return it }
            val paddingX = (size * 0.78f).roundToInt()
            val textWidth = (width - 2 * paddingX).toFloat()
            val selected = ArrayList<List<String>>(utterances.size)
            var usedLines = 0
            for (i in utterances.indices.reversed()) {
                val wrapped = VoiceFont.REGULAR.wrap(utterances[i].text, textWidth, size, limit = 3)
                if (selected.isEmpty()) {
                    selected.add(wrapped)
                    usedLines = wrapped.size
                } else if (usedLines + wrapped.size <= 3) {
                    selected.add(wrapped)
                    usedLines += wrapped.size
                } else break
            }
            val lines = selected.asReversed().flatten()
            return CaptionCard.create(null, lines, width, size).also {
                layout = it
                wrapWidth = width
                fontSize = size
                this.density = density
            }
        }

        private fun invalidate() {
            layout = null
        }
    }

    private data class FloatRect(val left: Float, val top: Float, val right: Float, val bottom: Float)
    private data class Candidate(val bubble: SpeakerBubble, val card: CaptionCard, val centerX: Float, val bottomY: Float, val scale: Float, val opacity: Float, val dist: Float)
    private data class Placement(val card: CaptionCard, val x: Float, val y: Float, val scale: Float, val opacity: Float)

    private companion object {
        fun now() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
        fun readingTime(text: String, seconds: Int): Long {
            val baseline = seconds * 1000L
            return (1500 + text.length * 65L).coerceIn(baseline, maxOf(baseline, 18000))
        }
    }
}

class CaptionCard private constructor(
    private val speaker: String?,
    private val lines: List<String>,
    private val size: Float,
    private val paddingX: Int,
    private val paddingY: Int,
    private val lineHeight: Int,
    val width: Int,
    val height: Int
) {
    fun background(batch: RectangleRenderer, x: Int, y: Int, opacity: Float) {
        val radius = (size * 0.85f).roundToInt()
        batch.add(x, y, width, height, ARGB.multiplyAlpha(Theme.captionBackground, opacity), radius = radius)
        batch.add(x, y, width, height, ARGB.multiplyAlpha(Theme.outlineVariant, opacity * 0.4f), radius = radius, stroke = 1f)
    }

    fun text(batch: TextRenderer, x: Int, y: Int, opacity: Float) {
        val left = (x + paddingX).toFloat()
        var top = (y + paddingY).toFloat()
        if (speaker != null) {
            batch.add(speaker, left, top, ARGB.multiplyAlpha(Theme.primary, opacity), VoiceFont.BOLD, size)
            top += lineHeight
        }
        val color = ARGB.multiplyAlpha(Theme.text, opacity)
        lines.forEachIndexed { index, line ->
            batch.add(line, left, top + lineHeight * index, color, size = size)
        }
    }

    companion object {
        fun create(speaker: String?, text: String, maxWidth: Int, size: Float): CaptionCard {
            val x = (size * 0.78f).roundToInt()
            val width = (maxWidth - 2 * x).toFloat()
            val lines = VoiceFont.REGULAR.wrap(text, width, size, limit = 3)
            return create(speaker, lines, maxWidth, size)
        }

        fun create(speaker: String?, lines: List<String>, maxWidth: Int, size: Float): CaptionCard {
            val x = (size * 0.78f).roundToInt()
            val y = (size * 0.52f).roundToInt()
            val lineHeight = ceil(size * 1.18f).toInt()
            val textWidth = (maxWidth - 2 * x).toFloat()
            val header = speaker?.let { VoiceFont.BOLD.trim(it, textWidth, size) }
            val headerWidth = if (header != null) VoiceFont.BOLD.width(header, size) else 0f
            val bodyWidth = lines.maxOfOrNull { VoiceFont.REGULAR.width(it, size) } ?: 0f
            val totalLines = lines.size + if (header != null) 1 else 0
            val width = ceil(maxOf(headerWidth, bodyWidth)).toInt() + 2 * x
            val height = maxOf(1, totalLines) * lineHeight - 1 + 2 * y
            return CaptionCard(header, lines, size, x, y, lineHeight, width, height)
        }
    }
}