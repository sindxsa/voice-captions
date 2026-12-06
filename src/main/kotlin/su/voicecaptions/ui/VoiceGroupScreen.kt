package su.voicecaptions.ui

import de.maxhenkel.voicechat.gui.GameProfileUtils
import de.maxhenkel.voicechat.net.ClientServerNetManager
import de.maxhenkel.voicechat.net.JoinGroupPacket
import de.maxhenkel.voicechat.net.LeaveGroupPacket
import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.client.MicrophoneActivationType
import de.maxhenkel.voicechat.voice.common.ClientGroup
import java.util.Locale
import java.util.UUID
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.util.ARGB
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.VoiceFont
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.Box

class VoiceGroupScreen(private val returnTo: Screen, private val group: ClientGroup? = ClientManager.getPlayerStateManager().group) :
    VoiceListPanel(group?.name?.let(Component::literal) ?: captionText("groups.title"), returnTo) {
    private val state get() = ClientManager.getPlayerStateManager()
    private var members = members()
    private var groups = groups()
    private var joining = false
    override val rowStart = 53

    override fun rows() = if (group == null) groups.size else members.size

    override fun toolbar() {
        val group = group
        if (group == null) {
            action(row(28, 19), { if (joining) label("groups.waiting") else label("groups.create") }, { !joining && groupsAvailable() },
                style = ButtonStyle.FILLED, icon = VoiceIcon.GROUP) {
                minecraft.gui.setScreen(VoiceGroupForm(this, null))
            }
            return
        }
        val buttons = columns(28, 4, 20)
        switch(buttons[0], label("hub.mic_short"), { !state.isMuted }, {
            config.microphoneActivationType.get() == MicrophoneActivationType.VOICE
        }) { state.setMuted(!state.isMuted) }
        switch(buttons[1], label("hub.sound"), { !state.isDisabled }, { !state.isDisconnected && state.canEnable() }) {
            state.setDisabled(!state.isDisabled)
        }
        checkbox(buttons[2], label("groups.overlay"), { config.showGroupHud.get() }) {
            config.showGroupHud.write(!config.showGroupHud.get())
        }
        action(buttons[3], { label("groups.leave") }, { groupsAvailable() }, style = ButtonStyle.OUTLINED) {
            ClientServerNetManager.sendToServer(LeaveGroupPacket())
        }
    }

    override fun addRow(index: Int, box: Box) {
        if (group == null) {
            val candidate = groups[index]
            action(box, { if (candidate.hasPassword()) label("groups.locked", candidate.name) else candidate.name }, {
                !joining && groupsAvailable()
            }, style = ButtonStyle.LIST, icon = VoiceIcon.CHEVRON) {
                if (candidate.hasPassword()) minecraft.gui.setScreen(VoiceGroupForm(this, candidate))
                else {
                    joining = true
                    joinStarted = System.nanoTime()
                    ClientServerNetManager.sendToServer(JoinGroupPacket(candidate.id, null))
                }
            }
        } else {
            val member = members[index]
            if (member.id != state.ownID) {
                val volume = playerVolume(member.id, member.name)
                val split = box.width * 56 / 100
                val control = Box(box.x + split, box.y + 2, box.width - split - 6, box.height - 2)
                slider(control, { label("audio.level") }, VOLUME_RANGE, volume.get, changed = volume.set, saved = volume.save, reading = volume::percentage)
            }
        }
    }

    private var joinStarted = 0L

    override fun updatePanel() {
        if (joining && System.nanoTime() - joinStarted >= 5_000_000_000L) joining = false
        val nextGroup = state.group
        if (groupsAvailable() && nextGroup?.id != group?.id) {
            minecraft.gui.setScreen(VoiceGroupScreen(returnTo, nextGroup))
            return
        }
        val nextMembers = members()
        val nextGroups = groups()
        if (nextMembers != members || nextGroups != groups) {
            members = nextMembers
            groups = nextGroups
            refreshLayout()
        }
    }

    override fun foreground(graphics: GuiGraphicsExtractor, opacity: Float) {
        if (group == null) return
        for ((index, row) in visibleRows()) {
            val skin = GameProfileUtils.getSkin(members[index].id).body().texturePath()
            val tint = ARGB.white(opacity)
            graphics.blit(RenderPipelines.GUI_TEXTURED, skin, row.x + 8, row.y + 5, 8f, 8f, 12, 12, 8, 8, 64, 64, tint)
            graphics.blit(RenderPipelines.GUI_TEXTURED, skin, row.x + 8, row.y + 5, 40f, 8f, 12, 12, 8, 8, 64, 64, tint)
        }
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        super.content(graphics, rectangles, text)
        if (group == null) return
        for ((index, row) in visibleRows()) {
            row.fill(rectangles, Theme.plateContainer, 8)
            val member = members[index]
            val name = VoiceFont.BOLD.trim(member.name, row.width * 0.52f - 32, 9.5f)
            text.add(name, row.x + 27f, row.y + 5f, Theme.text, VoiceFont.BOLD, 9f)
        }
    }

    private fun members(): List<Member> {
        val groupId = group?.id ?: return emptyList()
        return state.getPlayerStates(true)
            .filter { it.group == groupId }
            .map { Member(it.uuid, it.name) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    private fun groups() = if (group == null) ClientManager.getGroupManager().groups
        .filterNot(ClientGroup::isHidden).sortedBy { it.name.lowercase(Locale.ROOT) } else emptyList()

    private data class Member(val id: UUID, val name: String)
}
