package odyssey.play.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import odyssey.play.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class GuiRendererProbeMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void play$begin(CallbackInfo info) { Probe.gui(true); }

    @Inject(method = "render", at = @At("RETURN"))
    private void play$end(CallbackInfo info) { Probe.gui(false); }
}
