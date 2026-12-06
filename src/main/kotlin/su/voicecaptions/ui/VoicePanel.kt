package su.voicecaptions.ui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import su.voicecaptions.animation.Animation
import su.voicecaptions.animation.Easings
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont.BOLD
import su.voicecaptions.render.VoiceFont.REGULAR
import su.voicecaptions.render.VoiceFont.SYMBOLS
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.TextValue
import su.voicecaptions.ui.components.Box
import su.voicecaptions.ui.components.Button
import su.voicecaptions.ui.components.Choice
import su.voicecaptions.ui.components.Control
import su.voicecaptions.ui.components.Input
import su.voicecaptions.ui.components.Selection
import su.voicecaptions.ui.components.Slider

abstract class VoicePanel(title: Component, protected val parent: Screen?, private val preferredWidth: Int, private val preferredHeight: Int) : Screen(title) {
    protected lateinit var panel: Box
        private set
    private val controls = mutableListOf<Control>()
    private var focus: Control? = null
    private var keyboardFocus = false
    private var drag: Slider? = null
    private val transition = Animation(durationMillis = 245, easing = Easings.OUT_CUBIC)
    private var closing = false
    private var entering = true
    private var renderedMotion = PanelMotion(0f)
    private var revealStartedAt = 0L

    override fun added() {
        super.added()
        closing = false
        entering = true
        keyboardFocus = false
        renderedMotion = PanelMotion(0f)
        transition.snapTo(0f)
    }

    final override fun init() {
        val w = minOf(preferredWidth, width - 12).coerceAtLeast(100)
        val h = minOf(preferredHeight, height - 12).coerceAtLeast(100)
        panel = Box((width - w) / 2, (height - h) / 2, w, h)
        refreshLayout()
    }

    protected fun refreshLayout(reveal: Boolean = false) {
        val previousFocus = controls.indexOf(focus)
        finishDrag()
        controls.clear()
        widgets()
        focus = controls.getOrNull(previousFocus)?.takeIf { it.enabled() }
        if (focus == null) keyboardFocus = false
        if (reveal) revealStartedAt = System.nanoTime()
    }

    protected abstract fun widgets()

    protected fun row(y: Int, height: Int = 20) = Box(panel.x + 12, panel.y + y, panel.width - 24, height)

    protected fun columns(y: Int, count: Int, height: Int = 20): List<Box> {
        val row = row(y, height)
        val usable = row.width - (count - 1) * 6
        return List(count) { i ->
            val from = usable * i / count
            val to = usable * (i + 1) / count
            Box(row.x + from + i * 6, row.y, to - from, height)
        }
    }

    protected fun action(
        box: Box, label: () -> String, enabled: () -> Boolean = { true },
        style: ButtonStyle = ButtonStyle.TONAL, icon: VoiceIcon? = null, liveIcon: (() -> VoiceIcon?)? = null, pressed: () -> Unit,
    ) {
        controls += Button(box, label, enabled, style, { liveIcon?.invoke() ?: icon }, pressed)
    }

    protected fun switch(box: Box, label: String, checked: () -> Boolean, enabled: () -> Boolean = { true }, toggle: () -> Unit) {
        controls += Selection(box, label, checked, enabled, false, toggle)
    }

    protected fun checkbox(box: Box, label: String, checked: () -> Boolean, enabled: () -> Boolean = { true }, toggle: () -> Unit) {
        controls += Selection(box, label, checked, enabled, true, toggle)
    }

    protected fun choice(box: Box, label: String, selected: () -> Boolean, choose: () -> Unit) {
        controls += Choice(box, label, selected, choose)
    }

    protected fun slider(
        box: Box, label: () -> String, range: ClosedFloatingPointRange<Double>,
        get: () -> Double, enabled: () -> Boolean = { true }, changed: (Double) -> Unit, saved: () -> Unit = {},
        reading: (() -> String)? = null, keyboardStep: Double? = null, inlineReading: Boolean = false,
    ) {
        controls += Slider(box, label, enabled, range, get, changed, saved, reading, keyboardStep, inlineReading)
    }

    protected fun input(box: Box, label: String, value: TextValue, search: Boolean = false) {
        controls += Input(box, label, value, search)
    }

    protected fun focusInput(value: TextValue) {
        focus = controls.filterIsInstance<Input>().first { it.value === value }
        keyboardFocus = false
        triggerImmediateNarration(true)
    }

    protected fun back(box: Box = row(panel.height - 32)) {
        action(box, { captionText("ui.back").string }, style = ButtonStyle.TEXT, icon = VoiceIcon.BACK, pressed = ::onClose)
    }

    override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        val background = RectangleRenderer(if (parent is VoicePanel) 1f else transition.valueAt())
        background.add(0, 0, width, height, Theme.screenOverlay, radius = 0)
        background.submit(graphics)
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        if (entering && !closing) {
            for (size in listOf(8f, 8.5f, 9f, 10f, 13f)) {
                REGULAR.raster(size).atlas.texture
                BOLD.raster(size).atlas.texture
            }
            SYMBOLS.raster(12f).atlas.texture
            SYMBOLS.raster(13f).atlas.texture
            revealStartedAt = System.nanoTime()
            transition.animateTo(1f, revealStartedAt)
            entering = false
        }
        val now = System.nanoTime()
        val motion = PanelMotion(transition.valueAt(now))
        renderedMotion = motion
        val rectangles = RectangleRenderer(motion.visibility)
        val text = TextRenderer(graphics, motion.visibility)
        val pose = graphics.pose().pushMatrix()
        pose.translate(0f, motion.offset)
        try {
            Theme.panel(rectangles, panel)
            val header = BOLD.trim(title.string, panel.width - 28f, 13f)
            text.add(header, panel.x + 13f, panel.y + 7f, Theme.text, BOLD, 13f)
            content(graphics, rectangles, text)
            val x = mouseX.toDouble()
            val y = logicalY(mouseY.toDouble())
            for ((index, control) in controls.withIndex()) {
                val delay = minOf(index, 6) * 15000000
                val progress = if (closing) 1f else Easings.OUT_CUBIC(((now - revealStartedAt - delay) / 165000000f).coerceIn(0f, 1f))
                control.offsetY = 5f * (1f - progress)
                val enabled = control.enabled()
                val hovered = !closing && enabled && control.contains(x, y)
                val showFocused = control === focus && (keyboardFocus || control is Input)
                rectangles.onLayer(progress, control.offsetY) {
                    text.onLayer(progress, control.offsetY) {
                        control.render(rectangles, text, showFocused, enabled, control === drag, control.feedback(hovered, now), now)
                    }
                }
            }
            rectangles.submit(graphics)
            text.submit()
            foreground(graphics, motion.visibility)
        } finally {
            pose.popMatrix()
        }
    }

    protected open fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {}
    protected open fun foreground(graphics: GuiGraphicsExtractor, opacity: Float) {}

    private fun logicalY(y: Double) = y - renderedMotion.offset
    protected fun isOverPanel(x: Double, y: Double) = !closing && panel.contains(x, logicalY(y))

    final override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (closing || captureMouse(event)) return true
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false
        val x = event.x()
        val y = logicalY(event.y())
        val hit = controls.lastOrNull { it.enabled() && it.contains(x, y) }
        focus = hit
        keyboardFocus = false
        when (hit) {
            null, is Input -> Unit
            is Slider -> {
                drag = hit
                hit.move(x)
            }
            else -> hit.activate()
        }
        if (hit != null) triggerImmediateNarration(true)
        return hit != null
    }

    protected open fun captureMouse(event: MouseButtonEvent) = false
    protected open fun captureKey(event: KeyEvent) = false

    override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val slider = drag ?: return false
        slider.move(event.x())
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (drag == null) return false
        finishDrag()
        return true
    }

    final override fun keyPressed(event: KeyEvent): Boolean {
        if (closing || captureKey(event)) return true
        if (event.isEscape) {
            onClose()
            return true
        }
        if (event.isCycleFocus) {
            val selectable = controls.filter { it.enabled() }
            if (selectable.isEmpty()) return true
            val index = selectable.indexOf(focus)
            val next = if (event.hasShiftDown()) {
                if (index <= 0) selectable.lastIndex else index - 1
            } else {
                (index + 1) % selectable.size
            }
            focus = selectable[next]
            keyboardFocus = true
            triggerImmediateNarration(true)
            return true
        }

        return when (val control = focus?.takeIf { it.enabled() }) {
            is Input -> control.handle(event, { minecraft.keyboardHandler.clipboard }, { minecraft.keyboardHandler.clipboard = it })
            is Slider -> {
                val handled = when {
                    event.isLeft -> control.step(-1)
                    event.isRight -> control.step(1)
                    event.key() == GLFW.GLFW_KEY_HOME -> control.edge(false)
                    event.key() == GLFW.GLFW_KEY_END -> control.edge(true)
                    else -> false
                }
                if (handled) keyboardFocus = true
                handled
            }
            null -> false
            else -> if (event.isConfirmation || event.key() == GLFW.GLFW_KEY_SPACE) {
                control.activate()
                true
            } else false
        }
    }

    final override fun charTyped(event: CharacterEvent): Boolean {
        if (closing) return true
        val input = focus as? Input ?: return false
        if (!event.isAllowedChatCharacter) return false
        input.value.insert(event.codepointAsString())
        return true
    }

    override fun updateNarrationState(output: NarrationElementOutput) {
        super.updateNarrationState(output)
        focus?.let { output.add(NarratedElementType.POSITION, Component.literal(it.narration())) }
    }

    final override fun onClose() {
        if (closing) return
        finishDrag()
        closing = true
        transition.animateTo(0f, durationMillis = 150, easing = Easings.IN_QUAD)
    }

    final override fun tick() {
        if (closing) {
            if (!transition.isRunningAt()) minecraft.gui.setScreen(parent)
        } else updatePanel()
    }

    protected open fun updatePanel() {}
    override fun isPauseScreen() = false
    override fun removed() = finishDrag()

    private fun finishDrag() {
        val active = drag ?: return
        drag = null
        active.saved()
    }

    private data class PanelMotion(val visibility: Float) {
        val offset get() = 9f * (1f - visibility)
    }
}
