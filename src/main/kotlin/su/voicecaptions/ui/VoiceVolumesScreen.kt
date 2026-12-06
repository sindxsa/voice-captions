package su.voicecaptions.ui

import de.maxhenkel.voicechat.VoicechatClient
import de.maxhenkel.voicechat.config.CategoryVolumeConfig
import de.maxhenkel.voicechat.voice.client.ClientManager
import java.util.Locale
import java.util.UUID
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import org.lwjgl.glfw.GLFW
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.TextValue
import su.voicecaptions.ui.components.Box

class VoiceVolumesScreen(parent: Screen) : VoiceListPanel(captionText("volumes.title"), parent, 332, 192) {
    private var entries = emptyList<Volume>()
    private var matches = emptyList<Volume>()
    private var categories = false
    private var loaded = false
    private val search = TextValue(128, changed = ::filter)
    override val rowStart = 55
    override val rowHeight = 20

    override fun rows() = matches.size

    override fun emptyMessage() = label(if (search.text.isBlank()) "ui.empty" else "volumes.no_matches")

    override fun toolbar() {
        val bar = row(29, 19)
        val tabs = tabBar(bar)
        val half = tabs.width / 2
        input(bar.copy(width = tabs.x - bar.x - 25), label("volumes.search"), search, search = true)
        action(Box(tabs.x - 22, bar.y, 18, bar.height), { "×" }, { search.text.isNotEmpty() }, ButtonStyle.TEXT) {
            search.clear()
            focusInput(search)
        }
        choice(tabs.copy(width = half), label("volumes.players"), { !categories }) {
            if (!categories) return@choice
            categories = false
            reload()
        }
        choice(tabs.copy(x = tabs.x + half, width = tabs.width - half), label("volumes.categories"), { categories }) {
            if (categories) return@choice
            categories = true
            reload()
        }
    }

    override fun captureKey(event: KeyEvent): Boolean {
        if (event.key() != GLFW.GLFW_KEY_F || !event.hasControlDown()) return false
        focusInput(search)
        return true
    }

    override fun updatePanel() {
        if (!loaded) reload()
    }

    override fun addRow(index: Int, box: Box) {
        val level = matches[index]
        val split = nameWidth(box)
        val control = Box(box.x + split, box.y + 1, box.width - split - 3, box.height - 2)
        slider(control, { level.name }, VOLUME_RANGE, level.get, changed = level.set, saved = level.save,
            reading = level::percentage, inlineReading = true)
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        super.content(graphics, rectangles, text)
        tabBar(row(29, 19)).fill(rectangles, Theme.plateContainer, 9)
        for ((index, row) in visibleRows()) {
            row.fill(rectangles, Theme.plateContainer, 7)
            val name = VoiceFont.REGULAR.trim(matches[index].name, nameWidth(row) - 16f, 9f)
            text.add(name, row.x + 9f, row.y + 4f, Theme.text, size = 9f)
        }
    }

    private fun nameWidth(box: Box) = box.width * 43 / 100

    private fun tabBar(box: Box): Box {
        val width = box.width / 2
        return box.copy(x = box.right - width, width = width)
    }

    private fun filter() {
        val query = search.text.trim()
        matches = entries.filter { it.name.contains(query, ignoreCase = true) }
        resetPage()
    }

    private fun reload() {
        loaded = true
        entries = if (categories) {
            val target = VoicechatClient.CATEGORY_VOLUME_CONFIG
            val other = volume(target, CategoryVolumeConfig.OTHER_CATEGORY, label("volumes.other"))
            listOf(other) + ClientManager.getCategoryManager().categories.sortedBy { it.displayName.string }.map {
                volume(target, it.id, it.displayName.string)
            }
        } else {
            val state = ClientManager.getPlayerStateManager()
            val names = mutableMapOf<UUID, String>()
            minecraft.connection?.onlinePlayers?.forEach { names[it.profile.id()] = it.profile.name() }
            state.getPlayerStates(false).forEach { names[it.uuid] = it.name }
            if (config.offlinePlayerVolumeAdjustment.get()) {
                VoicechatClient.PLAYER_VOLUME_CONFIG.volumes.keys.forEach {
                    VoicechatClient.USERNAME_CACHE.getUsername(it)?.let { name -> names.putIfAbsent(it, name) }
                }
            }
            names.remove(state.ownID)
            names.entries.sortedBy { it.value.lowercase(Locale.ROOT) }.map { playerVolume(it.key, it.value) }
        }
        filter()
    }
}
