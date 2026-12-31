package odyssey.play.mixin;

import odyssey.game.Sky;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Sky.class, remap = false)
abstract class SkyMixin {
    @Inject(method = {"frame", "words", "tick"}, at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) {
        Probe.at = info.getId();
        Probe.begin(Probe.SKY);
    }

    @Inject(method = {"frame", "words", "tick"}, at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.SKY); }

    @Inject(method = {"compile", "rehearse", "practise"}, at = @At("HEAD"))
    private static void play$compile(CallbackInfo info) {
        Probe.compiles();
        Probe.begin(Probe.COMPILE);
    }

    @Inject(method = {"compile", "rehearse", "practise"}, at = @At("RETURN"))
    private static void play$compiled(CallbackInfo info) { Probe.end(Probe.COMPILE); }
}
