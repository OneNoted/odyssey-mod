package odyssey.play.mixin;

import odyssey.platform.Gpu;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Gpu.class, remap = false)
abstract class GpuMixin {
    @Inject(method = {"pass", "write", "tile", "prepare"}, at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) { Probe.begin(Probe.GAME); }

    @Inject(method = {"pass", "write", "tile", "prepare"}, at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.GAME); }

    @Inject(method = "items", at = @At("HEAD"))
    private static void play$refuse(CallbackInfoReturnable<Object> info) { Probe.refuse("drawing"); }

    @Inject(method = "count", at = @At("HEAD"), cancellable = true)
    private static void play$hookless(CallbackInfoReturnable<Integer> info) { if (Probe.hookless) info.setReturnValue(-1); }

    @Inject(method = "compile", at = @At("HEAD"))
    private static void play$compile(CallbackInfoReturnable<Boolean> info) { Probe.begin(Probe.GAME); }

    @Inject(method = "compile", at = @At("RETURN"))
    private static void play$compiled(CallbackInfoReturnable<Boolean> info) { Probe.end(Probe.GAME); }
}
