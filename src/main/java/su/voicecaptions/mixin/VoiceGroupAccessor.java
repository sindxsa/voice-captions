package su.voicecaptions.mixin;

import de.maxhenkel.voicechat.gui.group.GroupScreen;
import de.maxhenkel.voicechat.voice.common.ClientGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GroupScreen.class)
public interface VoiceGroupAccessor {
    @Accessor("group")
    ClientGroup voiceCaptions$getGroup();
}
