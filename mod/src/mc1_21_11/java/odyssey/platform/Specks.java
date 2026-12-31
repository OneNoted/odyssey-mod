package odyssey.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import odyssey.level.Dots;
import org.joml.Matrix3x2f;

public record Specks(Dots dots, Matrix3x2f pose, ScreenRectangle bounds) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer out) {
        for (int i = 0; i < dots.count(); i++) {
            int x = dots.get(i, 0), y = dots.get(i, 1), right = x + dots.get(i, 2), bottom = y + dots.get(i, 3), color = dots.get(i, 4);
            out.addVertexWith2DPose(pose, x, y).setColor(color);
            out.addVertexWith2DPose(pose, x, bottom).setColor(color);
            out.addVertexWith2DPose(pose, right, bottom).setColor(color);
            out.addVertexWith2DPose(pose, right, y).setColor(color);
        }
    }

    @Override
    public RenderPipeline pipeline() { return RenderPipelines.GUI; }

    @Override
    public TextureSetup textureSetup() { return TextureSetup.noTexture(); }

    @Override
    public ScreenRectangle scissorArea() { return null; }
}
