package su.voicecaptions.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import su.voicecaptions.ui.VoiceScreens;

@Mixin(de.maxhenkel.voicechat.integration.ModMenu.class)
public abstract class VoiceModMenuMixin {

    @Inject(method = "lambda$getModConfigScreenFactory$0", at = @At("HEAD"), cancellable = true)
    private static void voiceCaptions$openSettings(Screen parent, CallbackInfoReturnable<Screen> callback) {
        callback.setReturnValue(VoiceScreens.INSTANCE.fromModMenu(parent));
    }

}
