package odyssey.play.mixin;

import odyssey.game.GuardRun;
import odyssey.map.Claims;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Claims.class, remap = false)
abstract class ClaimsMixin {
    @Inject(method = "fetch", at = @At("HEAD"))
    private static void play$request(CallbackInfoReturnable<Claims.Answer> info) { GuardRun.requests++; }
}
