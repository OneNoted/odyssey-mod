package odyssey.play.mixin;

import odyssey.game.ChatBar;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChatBar.class, remap = false)
abstract class BarProbeMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void play$begin(CallbackInfo info) { Probe.begin(Probe.BLANK); }

    @Inject(method = "draw", at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.end(Probe.BLANK); }
}
