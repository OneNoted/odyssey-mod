package odyssey.play.mixin;

import odyssey.game.GuardRun;
import odyssey.net.Bridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Bridge.class, remap = false)
abstract class BridgeProbeMixin {
    @Inject(method = "<init>(Lodyssey/net/Server;Lodyssey/net/Server$Player;Ljava/lang/String;Ljava/util/function/Consumer;)V", at = @At("RETURN"))
    private void play$open(CallbackInfo info) { GuardRun.opens++; }

    @Inject(method = "line", at = @At("HEAD"))
    private void play$relay(CallbackInfo info) { GuardRun.relays++; }

    @Inject(method = "close", at = @At("HEAD"))
    private void play$close(CallbackInfo info) { GuardRun.closes++; }
}
