package odyssey.play.mixin;

import odyssey.game.Mod;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Mod.class, remap = false)
abstract class ModMixin {
    @Inject(method = {"onInitializeClient"}, at = @At("HEAD"))
    private void play$begin(CallbackInfo info) {
        Probe.loadKeys();
        Probe.begin(Probe.START);
    }

    @Inject(method = {"onInitializeClient"}, at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.end(Probe.START); }
}
