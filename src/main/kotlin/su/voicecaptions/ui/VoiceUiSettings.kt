package su.voicecaptions.ui

import de.maxhenkel.voicechat.VoicechatClient
import de.maxhenkel.voicechat.config.ClientConfig
import de.maxhenkel.voicechat.configbuilder.entry.ConfigEntry
import de.maxhenkel.voicechat.voice.client.ClientManager
import su.voicecaptions.captionText

val config: ClientConfig get() = VoicechatClient.CLIENT_CONFIG

fun <T> ConfigEntry<T>.write(value: T) {
    set(value).save()
}

fun label(key: String, vararg args: Any) = captionText(key, *args).string

fun groupsAvailable() = ClientManager.getClient()?.connection?.data?.groupsEnabled() == true
