package odyssey.play.mixin;

import odyssey.game.Stage;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Stage.class, remap = false)
abstract class StageMixin {
    @Inject(method = {"draw", "upload"}, at = @At("HEAD"))
    private void play$begin(CallbackInfo info) { Probe.begin(Probe.OURS); }

    @Inject(method = {"draw", "upload"}, at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.end(Probe.OURS); }

    @Inject(method = "paint", at = @At("HEAD"))
    private void play$paint(CallbackInfo info) { Probe.refuse("painting"); }

    @Inject(method = "rebuild", at = @At("HEAD"))
    private void play$rebuild(CallbackInfo info) { Probe.rebuilt++; }

    @Inject(method = "upload", at = @At(value = "INVOKE", target = "Lodyssey/platform/Gpu;quads(ILjava/nio/ByteBuffer;)V"))
    private void play$pieces(CallbackInfo info) { Probe.refuse("pieces"); }

    @Inject(method = "upload", at = @At(value = "INVOKE", target = "Lodyssey/platform/Gpu;frame(ILjava/nio/ByteBuffer;)V"))
    private void play$refuse(CallbackInfo info) { Probe.refuse("sending"); }

    @Inject(method = "tray", at = @At("HEAD"), cancellable = true)
    private void play$plain(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<odyssey.ui.Tray> info) { if (Probe.plainItems) info.setReturnValue(null); }

    @Inject(method = "warm", at = @At("HEAD"))
    private static void play$warm(CallbackInfo info) { Probe.begin(Probe.WARM); }

    @Inject(method = "warm", at = @At("RETURN"))
    private static void play$warmed(CallbackInfo info) { Probe.end(Probe.WARM); }
}
