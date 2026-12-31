package odyssey.play.mixin;

import java.net.http.WebSocket;
import odyssey.game.GuardRun;
import odyssey.net.Server;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Server.class, remap = false)
abstract class ServerProbeMixin {
    @Inject(method = "connect", at = @At("HEAD"))
    private void play$signIn(CallbackInfoReturnable<WebSocket> info) { GuardRun.attempts++; }
}
