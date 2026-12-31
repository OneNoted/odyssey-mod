package odyssey.play.mixin;

import odyssey.platform.SkyGpu;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SkyGpu.class, remap = false)
abstract class SkyGpuMixin {
    @Inject(method = {"copy()V", "write", "pass", "open"}, at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) {
        Probe.part = info.getId();
        Probe.begin(Probe.GAME);
    }

    @Inject(method = {"copy()V", "write", "pass", "open"}, at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.GAME); }
}
