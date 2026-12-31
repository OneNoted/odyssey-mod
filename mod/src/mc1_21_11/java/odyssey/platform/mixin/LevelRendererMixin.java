package odyssey.platform.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import odyssey.game.Sky;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("TAIL"), require = 0)
    private void odyssey$drawn(CallbackInfo info, @Local(argsOnly = true) Camera camera, @Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
        if (Sky.playing()) Sky.frame(camera.yRot(), camera.xRot(), 1 / projection.m11());
    }
}
