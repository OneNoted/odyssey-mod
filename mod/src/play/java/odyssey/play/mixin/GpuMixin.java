package odyssey.play.mixin;

import odyssey.platform.Gpu;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Gpu.class, remap = false)
abstract class GpuMixin {
    @Inject(method = "items", at = @At("HEAD"))
    private static void play$refuse(CallbackInfoReturnable<Object> info) { Probe.refuse("drawing"); }

    @Inject(method = "count", at = @At("HEAD"), cancellable = true)
    private static void play$hookless(CallbackInfoReturnable<Integer> info) { if (Probe.hookless) info.setReturnValue(-1); }
}
