package odyssey.platform.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import odyssey.platform.SkyGpu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void odyssey$drawn(CallbackInfo info, @Local(argsOnly = true) CameraRenderState camera) { SkyGpu.drawn(camera, true); }
}
