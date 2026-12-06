package su.voicecaptions.ui

import de.maxhenkel.voicechat.Voicechat
import de.maxhenkel.voicechat.gui.GroupType
import de.maxhenkel.voicechat.net.ClientServerNetManager
import de.maxhenkel.voicechat.net.CreateGroupPacket
import de.maxhenkel.voicechat.net.JoinGroupPacket
import de.maxhenkel.voicechat.net.Packet
import de.maxhenkel.voicechat.voice.client.ClientManager
import de.maxhenkel.voicechat.voice.common.ClientGroup
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import su.voicecaptions.captionText
import su.voicecaptions.render.RectangleRenderer
import su.voicecaptions.render.TextRenderer
import su.voicecaptions.ui.components.TextValue

class VoiceGroupForm(parent: Screen, private val group: ClientGroup?) :
    VoicePanel(captionText(if (group == null) "groups.create" else "groups.enter_password"), parent, 280, if (group == null) 147 else 106) {
    private val name = TextValue(Voicechat.MAX_GROUP_NAME_LENGTH)
    private val password = TextValue(64, secret = true)
    private var type = GroupType.NORMAL
    private var submitted = 0L

    override fun widgets() {
        if (group == null) {
            input(row(31, 23), label("groups.name"), name)
            input(row(63, 23), label("groups.optional_password"), password)
            val choices = columns(93, GroupType.entries.size, 19)
            GroupType.entries.forEachIndexed { index, mode ->
                choice(choices[index], mode.translation.string, { type == mode }) { type = mode }
            }
        } else input(row(44, 22), label("groups.password"), password)
        val actions = columns(panel.height - 26, 2, 19)
        back(actions[0])
        action(actions[1], {
            if (submitted != 0L) label("groups.waiting")
            else label(if (group == null) "groups.create" else "groups.join")
        }, {
            submitted == 0L && groupsAvailable() &&
                if (group == null) Voicechat.GROUP_REGEX.matcher(name.text.trim()).matches() && name.text.isNotBlank()
                else password.text.isNotEmpty()
        }, style = ButtonStyle.FILLED) {
            val packet: Packet<*> = if (group == null) {
                CreateGroupPacket(name.text.trim(), password.text.ifEmpty { null }, type.type)
            } else JoinGroupPacket(group.id, password.text)
            ClientServerNetManager.sendToServer(packet)
            submitted = System.nanoTime()
        }
    }

    override fun updatePanel() {
        if (submitted == 0L) return
        val active = ClientManager.getPlayerStateManager().group
        if (active != null) minecraft.gui.setScreen(VoiceGroupScreen(VoiceHub(), active))
        else if (System.nanoTime() - submitted >= 5_000_000_000L) submitted = 0L
    }

    override fun content(graphics: GuiGraphicsExtractor, rectangles: RectangleRenderer, text: TextRenderer) {
        group?.let { text.add(it.name, panel.x + 13f, panel.y + 27f, Theme.plateMuted, size = 9f) }
    }
}
