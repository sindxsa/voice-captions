package su.voicecaptions

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory
import su.voicecaptions.audio.VoiceModel
import su.voicecaptions.audio.VoiceCaptionSession
import su.voicecaptions.render.WorldCaptions
import su.voicecaptions.ui.Theme
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Future

val mc get() = Minecraft.getInstance()

class VoiceCaptionsEntrypoint : ClientModInitializer {
    override fun onInitializeClient() = VoiceCaptionsClient.initialize()
}

object VoiceCaptionsClient {
    val logger = LoggerFactory.getLogger("VoiceCaptions")
    private val worldCaptions = WorldCaptions()
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "VoiceCaptions-Recognizer").apply { isDaemon = true }
    }

    var settings = CaptionSettings()
        private set
    var status = Status.OFF
        private set

    @Volatile
    private var session: VoiceCaptionSession? = null
    private var task: Future<*>? = null

    val isListening get() = session?.isReady == true

    fun initialize() {
        ClientLifecycleEvents.CLIENT_STARTED.register {
            settings = SettingsFile.load()
            refreshRecognizer()
        }

        ClientLifecycleEvents.CLIENT_STOPPING.register {
            stopRecognizer()
            worker.shutdownNow()
        }

        ClientPlayConnectionEvents.DISCONNECT.register {
            _, _ -> clearAudio()
        }

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("world_captions")) { graphics, delta ->
            if (settings.bubbles && mc.gui.screen() == null) {
                mc.player?.let { worldCaptions.render(graphics, delta, settings, it) }
            }
        }
    }

    @Throws(IOException::class)
    fun apply(settings: CaptionSettings) {
        val normalized = settings.normalized()
        if (normalized != this.settings) {
            SettingsFile.save(normalized)
            this.settings = normalized
        }
        if (!normalized.bubbles) worldCaptions.clear()
        refreshRecognizer()
    }

    fun receive(speaker: UUID, samples: ShortArray) {
        session?.offer(speaker, samples)
    }

    fun clearAudio() {
        val active = session ?: return
        active.clearAudio()
        mc.execute {
            if (session === active) worldCaptions.removeExpiredGenerations(active::isCurrent)
        }
    }

    private fun refreshRecognizer() {
        if (!settings.enabled || !settings.hasOutput) {
            stopRecognizer()
            return
        }
        if (session != null) return

        val active = VoiceCaptionSession()
        session = active
        status = Status.LOADING
        task = worker.submit {
            try {
                val model = VoiceModel(SettingsFile.directory).install()
                active.run(model, onReady = {
                    mc.execute { if (session === active) status = Status.READY }
                }) { speaker, generation, text ->
                    mc.execute {
                        if (session === active && active.isCurrent(generation)) {
                            mc.player?.let { show(it, speaker, generation, text) }
                        }
                    }
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (failure: Exception) {
                fail(active, failure)
            } catch (failure: LinkageError) {
                fail(active, failure)
            }
        }
    }

    private fun stopRecognizer() {
        val active = session
        session = null
        active?.clearAudio()
        task?.cancel(true)
        task = null
        status = Status.OFF
        worldCaptions.clear()
    }

    private fun fail(active: VoiceCaptionSession, failure: Throwable) {
        logger.warn("Voice caption recognition failed", failure)
        mc.execute {
            if (session !== active) return@execute
            stopRecognizer()
            status = Status.FAILED
        }
    }

    private fun show(player: LocalPlayer, speaker: UUID, generation: Long, text: String) {
        if (speaker == player.uuid) return

        val level = player.level() as ClientLevel
        val entity = level.getPlayerByUUID(speaker)
        val name = player.connection.getPlayerInfo(speaker)?.profile?.name() ?: entity?.gameProfile?.name() ?: return
        if (settings.chat) {
            val message = Component.translatable(
                "voicecaptions.chat",
                Component.literal(name).withColor(Theme.primary),
                Component.literal(text).withColor(Theme.text),
            ).withColor(Theme.plateMuted)

            mc.gui.hud.chat.addClientSystemMessage(message)
        }
        if (settings.bubbles && entity != null) worldCaptions.add(level, speaker, generation, name, text, settings.seconds)
    }

    enum class Status {
        OFF, LOADING, READY, FAILED
    }
}

fun id(path: String): Identifier = Identifier.fromNamespaceAndPath("voicecaptions", path)
fun captionText(key: String, vararg arguments: Any): Component =
    Component.translatable("voicecaptions.$key", *arguments)
