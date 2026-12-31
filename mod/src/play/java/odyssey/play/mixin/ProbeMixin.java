package odyssey.play.mixin;

import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Probe.class, remap = false)
abstract class ProbeMixin {
    @Inject(method = "blank", at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) { Probe.begin(Probe.BLANK); }

    @Inject(method = "blank", at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.BLANK); }
}
