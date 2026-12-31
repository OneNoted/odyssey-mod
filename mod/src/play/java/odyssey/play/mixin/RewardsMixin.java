package odyssey.play.mixin;

import odyssey.game.Rewards;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Rewards.class, remap = false)
abstract class RewardsMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) {
        Probe.at = "rewards";
        Probe.begin(Probe.SKY);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.SKY); }
}
