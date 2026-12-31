package odyssey.play.mixin;

import odyssey.game.Overhead;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Overhead.class, remap = false)
abstract class OverheadMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void play$begin(CallbackInfo info) { Probe.begin(Probe.HUD); }

    @Inject(method = "draw", at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.end(Probe.HUD); }
}
