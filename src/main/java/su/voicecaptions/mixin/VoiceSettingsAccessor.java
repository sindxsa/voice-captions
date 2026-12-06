package su.voicecaptions.mixin;

import de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(VoiceChatSettingsScreen.class)
public interface VoiceSettingsAccessor {
    @Accessor("parent")
    Screen voiceCaptions$getParent();
}
