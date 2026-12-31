package odyssey.play.mixin;

import odyssey.platform.Canvas;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Canvas.class, remap = false)
abstract class CanvasMixin {
    @Inject(method = {"layer", "fill", "text"}, at = @At("HEAD"))
    private void play$begin(CallbackInfo info) {
        Probe.part = info.getId();
        Probe.begin(Probe.GAME);
    }

    @Inject(method = {"layer", "fill", "text"}, at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.end(Probe.GAME); }

    @Inject(method = "reaches", at = @At("HEAD"), cancellable = true)
    private void play$unhooked(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> info) { if (Probe.unhooked) info.setReturnValue(false); }

    @Inject(method = {"layer", "item"}, at = @At("HEAD"))
    private void play$cast(CallbackInfo info) { if (Probe.unhooked) throw new ClassCastException("the hook into the draw list is missing"); }
}
