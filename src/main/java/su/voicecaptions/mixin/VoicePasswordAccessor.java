package su.voicecaptions.mixin;

import de.maxhenkel.voicechat.gui.EnterPasswordScreen;
import de.maxhenkel.voicechat.voice.common.ClientGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EnterPasswordScreen.class)
public interface VoicePasswordAccessor {
    @Accessor("group")
    ClientGroup voiceCaptions$getGroup();
}
