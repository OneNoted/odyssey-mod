package odyssey.play.mixin;

import net.minecraft.network.chat.Component;
import odyssey.game.ReleaseRun;
import odyssey.platform.Client;
import odyssey.play.Run.ChatFault;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Client.class, remap = false)
abstract class ChatLineMixin {
    @Inject(method = "line", at = @At("HEAD"))
    private static void play$line(Component text, CallbackInfo info) {
        if (ChatFault.watching) ChatFault.lines++;
        if (ReleaseRun.port > 0) ReleaseRun.last = text;
    }
}
