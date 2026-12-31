package odyssey.play.mixin;

import odyssey.game.Chat;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Chat.class, remap = false)
abstract class ChatProbeMixin {
    @Inject(method = "packet", at = @At("HEAD"))
    private static void play$read(CallbackInfo info) { odyssey.play.Run.ChatFault.reads++; }

    @Inject(method = "tick", at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) { Probe.begin(Probe.CHAT); }

    @Inject(method = "tick", at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.CHAT); }
}
