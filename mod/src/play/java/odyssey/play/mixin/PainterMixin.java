package odyssey.play.mixin;

import odyssey.game.GuardRun;
import odyssey.game.Painter;
import odyssey.play.Probe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Painter.class, remap = false)
abstract class PainterMixin {
    @Shadow private static ClientLevel level;
    @Shadow private static boolean on;

    @Inject(method = "tick", at = @At("HEAD"))
    private static void play$observe(CallbackInfo info) {
        if (GuardRun.address != null && !on && level != null && level == Minecraft.getInstance().level) GuardRun.idleTicks++;
    }

    @Inject(method = "copy", at = @At("HEAD"))
    private static void play$copy(CallbackInfo info) { GuardRun.copies++; }

    @Inject(method = "start", at = @At("HEAD"))
    private static void play$begin(CallbackInfo info) { Probe.begin(Probe.MAP); }

    @Inject(method = "start", at = @At("RETURN"))
    private static void play$end(CallbackInfo info) { Probe.end(Probe.MAP); }
}
