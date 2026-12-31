package odyssey.play.mixin;

import odyssey.play.Probe;
import odyssey.ui.Ui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Ui.class, remap = false)
abstract class UiMixin {
    @Shadow
    private boolean dirty;
    @Shadow
    private Ui.View view;

    @Inject(method = "frame", at = @At("HEAD"))
    private void play$why(CallbackInfoReturnable<Boolean> info) {
        if (Probe.why != null) Probe.why.merge(dirty ? "marked" : view.stale() ? "the view is stale" : "nothing", 1, Integer::sum);
    }

    @Inject(method = {"point", "invalidate", "reset", "blur"}, at = @At("RETURN"))
    private void play$who(CallbackInfo info) {
        if (Probe.why != null && dirty) Probe.why.merge(StackWalker.getInstance().walk(all -> all.skip(1).limit(4).map(one -> one.getMethodName() + ":" + one.getLineNumber()).toList()).toString(), 1, Integer::sum);
    }
}
