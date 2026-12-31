package odyssey.play.mixin;

import odyssey.game.Chat;
import odyssey.play.Run.ChatFault;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Chat.class, remap = false)
abstract class ChatProbeMixin {
    @Inject(method = "packet", at = @At("HEAD"))
    private static void play$read(CallbackInfo info) { ChatFault.reads++; }
}
