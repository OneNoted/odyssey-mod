package odyssey.play.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.GameNarrator;
import odyssey.play.Run;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameNarrator.class)
abstract class GameNarratorMixin {
    @ModifyReturnValue(method = "isActive", at = @At("RETURN"))
    private boolean play$active(boolean active) { return true; }

    @Inject(method = "saySystemNow(Ljava/lang/String;)V", at = @At("HEAD"))
    private void play$heard(String text, CallbackInfo info) { Run.HEARD.add(text); }
}
