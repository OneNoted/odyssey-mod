package odyssey.platform.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsMixin {
    @Accessor("hoveredTextStyle")
    net.minecraft.network.chat.Style odyssey$hovered();

    @Accessor("guiRenderState")
    GuiRenderState odyssey$state();

    @Accessor("deferredTooltip")
    Runnable odyssey$tooltip();

    @Accessor("deferredTooltip")
    void odyssey$tooltip(Runnable draw);
}
