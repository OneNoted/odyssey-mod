package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import net.minecraft.client.gui.render.GuiRenderer;
import odyssey.platform.Gpu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @ModifyArg(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"), require = 0)
    private RenderPipeline odyssey$pipeline(RenderPipeline pipeline) { return Gpu.next(pipeline); }

    @WrapWithCondition(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"), require = 0)
    private boolean odyssey$draw(RenderPass pass, int base, int first, int indices, int instances) {
        int count = Gpu.count(pass);
        if (count > 0) pass.drawIndexed(base, first, indices, count);
        return count < 0;
    }
}
