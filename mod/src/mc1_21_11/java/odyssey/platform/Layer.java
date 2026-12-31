package odyssey.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import odyssey.game.Stage;
import odyssey.ui.Quads;

public record Layer(int index, int first, TextureSetup textureSetup, ScreenRectangle bounds) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        if (index % Quads.LAYERS == 0) Stage.at(index / Quads.LAYERS).upload();
        for (int i = 0; i < 4; i++) out.addVertex(i / 2, (i + 1) / 2 % 2, 0).setColor(first >> 8, first & 255, 0, 255);
    }

    @Override
    public RenderPipeline pipeline() { return Gpu.pipeline(index); }

    @Override
    public ScreenRectangle scissorArea() { return null; }
}
