package odyssey.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import odyssey.level.Dots;
import odyssey.platform.mixin.GuiGraphicsMixin;
import org.joml.Matrix3x2f;

public final class Canvas {
    private GuiGraphics graphics;
    private ScreenRectangle clip;

    public Canvas on(GuiGraphics graphics) {
        this.graphics = graphics;
        return this;
    }

    public static HudElement hud(Canvas canvas, Consumer<Canvas> draw) { return (graphics, delta) -> draw.accept(canvas.on(graphics)); }

    public net.minecraft.network.chat.Style hovered() { return reaches() ? ((GuiGraphicsMixin) graphics).odyssey$hovered() : null; }
    public void image(net.minecraft.resources.Identifier id, int x, int y, int w, int h) { graphics.blit(id, x, y, x + w, y + h, 0, 1, 0, 1); }
    public void image(net.minecraft.resources.Identifier id, int x, int y, int w, int h, float u, float v, float du, float dv) {
        graphics.blit(id, x, y, x + w, y + h, u, u + du, v, v + dv);
    }
    public List<int[]> seen() {
        List<int[]> out = new ArrayList<>();
        if (!reaches()) return out;
        Consumer<ScreenRectangle> keep = box -> {
            if (box != null) out.add(new int[] {box.left(), box.top(), box.right(), box.bottom()});
        };
        GuiRenderState state = ((GuiGraphicsMixin) graphics).odyssey$state();
        state.forEachElement(one -> keep.accept(one.bounds()), GuiRenderState.TraverseRange.ALL);
        state.forEachItem(one -> keep.accept(one.bounds()));
        state.forEachText(one -> keep.accept(one.bounds()));
        return out;
    }

    public boolean reaches() { return (Object) graphics instanceof GuiGraphicsMixin; }
    public void layer(Layer layer) { ((GuiGraphicsMixin) graphics).odyssey$state().submitGuiElement(layer); }
    public void dots(Dots dots, int size) {
        if (dots.isEmpty()) return;
        Matrix3x2f pose = new Matrix3x2f(graphics.pose()).scale(size);
        ((GuiGraphicsMixin) graphics).odyssey$state().submitGuiElement(new Specks(dots, pose, new ScreenRectangle(dots.left(), dots.top(), dots.right() - dots.left(), dots.bottom() - dots.top()).transformMaxBounds(pose)));
    }

    public void begin(int scale) { graphics.pose().pushMatrix().scale(1f / scale); }
    public void end() { graphics.pose().popMatrix(); }
    public void clip(int x0, int y0, int x1, int y1) {
        graphics.enableScissor(x0, y0, x1, y1);
        clip = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformAxisAligned(graphics.pose());
    }
    public void unclip() { graphics.disableScissor(); }
    public void fill(int x0, int y0, int x1, int y1, int color) { graphics.fill(x0, y0, x1, y1, color); }

    public void item(TrackingItemStackRenderState item, int x, int y, float px, float py, float scale) {
        Matrix3x2f pose = new Matrix3x2f(graphics.pose()).translate(px, py).scale(scale);
        ((GuiGraphicsMixin) graphics).odyssey$state().submitItem(new GuiItemRenderState("icon", pose, item, x, y, clip));
    }

    public void tooltip(ItemStack stack, int x, int y) {
        Runnable before = reaches() ? ((GuiGraphicsMixin) graphics).odyssey$tooltip() : null;
        graphics.setTooltipForNextFrame(Minecraft.getInstance().font, stack, x, y);
        if (!reaches()) return;
        Runnable now = ((GuiGraphicsMixin) graphics).odyssey$tooltip();
        if (now != null && now != before) ((GuiGraphicsMixin) graphics).odyssey$tooltip(Tight.around(graphics.pose(), now));
    }

    public void stack(ItemStack stack, float x, float y, float scale) {
        graphics.pose().pushMatrix().translate(x, y).scale(scale);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popMatrix();
    }

    public void text(Component text, int x, int y, int scale, int color) {
        graphics.pose().pushMatrix().translate(x, y).scale(scale);
        graphics.drawString(Minecraft.getInstance().font, text, 0, 0, color, false);
        graphics.pose().popMatrix();
    }
}
