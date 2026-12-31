package odyssey.platform.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import odyssey.platform.Gpu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
    @Inject(method = "setCurrentPipelineCache", at = @At("TAIL"), require = 0)
    private static void odyssey$swapped(PipelineCache cache, CallbackInfoReturnable<PipelineCache> info) { Gpu.swapped(); }
}
