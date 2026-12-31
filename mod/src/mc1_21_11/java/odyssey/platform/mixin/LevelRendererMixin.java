package odyssey.platform.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import odyssey.game.Sky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("TAIL"), require = 0)
    private void odyssey$drawn(CallbackInfo info) {
        Sky.frame();
    }
}
