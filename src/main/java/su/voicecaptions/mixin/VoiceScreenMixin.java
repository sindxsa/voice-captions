package su.voicecaptions.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import su.voicecaptions.ui.VoiceScreens;

@Mixin(Gui.class)
public abstract class VoiceScreenMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, name = "screen")
    private Screen voiceCaptions$replaceScreen(Screen screen) {
        return VoiceScreens.INSTANCE.replace(screen);
    }

}
