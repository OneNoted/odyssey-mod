package odyssey.play.mixin;

import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "odyssey.game.Sidebar", remap = false)
abstract class SidebarMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) { Probe.begin(Probe.GLUE); }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.GLUE); }
}
