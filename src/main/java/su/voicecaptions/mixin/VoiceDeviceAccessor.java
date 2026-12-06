package su.voicecaptions.mixin;

import de.maxhenkel.voicechat.gui.audiodevice.SelectDeviceScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SelectDeviceScreen.class)
public interface VoiceDeviceAccessor {
    @Accessor("parent")
    Screen voiceCaptions$getParent();
}
