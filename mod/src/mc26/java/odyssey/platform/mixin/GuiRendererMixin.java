package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.gui.render.GuiRenderer;
import odyssey.platform.Gpu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @WrapWithCondition(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"), require = 0)
    private boolean odyssey$draw(RenderPass pass, int indices, int instances, int first, int base, int from, @Local RenderPipeline pipeline) {
        int count = Gpu.count(pass, pipeline);
        if (count > 0) pass.drawIndexed(indices, count, first, base, from);
        return count < 0;
    }
}
