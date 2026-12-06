package su.voicecaptions.ui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.Box

abstract class VoiceListPanel(title: Component, parent: Screen?, width: Int = 318, height: Int = 182) : VoicePanel(title, parent, width, height) {
    private var page = 0
    private var totalPages = 1
    private var pageSize = 1
    protected open val rowStart = 30
    protected open val rowHeight = 21

    protected open fun emptyMessage() = label("ui.empty")

    protected abstract fun rows(): Int
    protected abstract fun addRow(index: Int, box: Box)
    protected open fun toolbar() {}

    final override fun widgets() {
        pageSize = ((panel.height - rowStart - 43) / (rowHeight + 3)).coerceAtLeast(1)
        totalPages = ((rows() + pageSize - 1) / pageSize).coerceAtLeast(1)
        page = page.coerceIn(0, totalPages - 1)
        toolbar()
        for ((index, row) in visibleRows()) addRow(index, row)
        val footer = row(panel.height - 26, 19)
        back(footer.copy(width = 68))
        if (totalPages > 1) {
            val previous = footer.copy(x = footer.right - 140, width = 65)
            val next = footer.copy(x = footer.right - 65, width = 65)
            action(previous, { label("ui.previous") }, { page > 0 }, style = ButtonStyle.OUTLINED) { changePage(-1) }
            action(next, { label("ui.next") }, { page + 1 < totalPages }, style = ButtonStyle.OUTLINED) { changePage(1) }
        }
    }

    protected fun visibleRows(): List<Pair<Int, Box>> {
        val start = page * pageSize
        return (start until minOf(start + pageSize, rows())).map {
            it to row(rowStart + (it - start) * (rowHeight + 3), rowHeight)
        }
    }

    protected fun resetPage() {
        page = 0
        refreshLayout()
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontal: Double, vertical: Double): Boolean {
        if (!isOverPanel(mouseX, mouseY) || vertical == 0.0 || totalPages <= 1) return false
        changePage(if (vertical < 0) 1 else -1)
        return true
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        val footer = row(panel.height - 34)
        Theme.divider(rectangles, footer.x, footer.y, footer.width)
        if (rows() == 0) text.centered(emptyMessage(), panel.center, (panel.y + rowStart + footer.y) / 2f - 5f,
            Theme.plateMuted, size = 9f)
        if (totalPages > 1) text.centered(label("ui.page", page + 1, totalPages), footer.right - 70f, footer.y - 11f,
            Theme.plateMuted, size = 8f)
    }

    private fun changePage(by: Int) {
        val next = (page + by).coerceIn(0, totalPages - 1)
        if (next == page) return
        page = next
        refreshLayout(reveal = true)
    }
}
