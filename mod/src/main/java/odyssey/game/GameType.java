package odyssey.game;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.network.chat.Component;
import odyssey.platform.Gpu;
import odyssey.platform.SkyGpu;
import odyssey.ui.Quads;
import odyssey.ui.Type;
import org.joml.Matrix4f;

final class GameType implements Type {
    private record Glyph(float x0, float y0, float x1, float y1, int u0, int v0, int u1, int v1, int page, boolean gray) {}

    private static final class Shape {
        final List<Glyph> glyphs = new ArrayList<>();
        int width;
        boolean drawn, whole = true;
    }

    private final Map<String, Shape> shapes = new HashMap<>();
    private final Object[] pages = new Object[Quads.LAYERS * 2];

    void clear() {
        shapes.clear();
        Arrays.fill(pages, null);
    }

    Object page(int i) { return i == Quads.SHELF ? SkyGpu.shelf() : i == Quads.PICTURE ? Pictures.page() : pages[i]; }

    boolean stale() {
        for (Object page : pages) if (page != null && Gpu.closed(page)) return true;
        return false;
    }

    private int find(TextRenderable glyph) {
        for (int i = 0; i < Quads.PICTURE && Gpu.known(glyph); i++) {
            if (pages[i] == null) pages[i] = glyph.textureView();
            if (pages[i] == glyph.textureView()) return i;
        }
        return -1;
    }

    static Component component(String text, boolean bold) { return bold ? Component.literal(text).withStyle(style -> style.withBold(true)) : Component.literal(text); }

    private Shape find(String text, boolean bold) {
        if (shapes.size() > 2000) shapes.clear();
        return shapes.computeIfAbsent(bold ? "\0" + text : text, key -> {
            Shape shape = new Shape();
            shape.width = Minecraft.getInstance().font.width(component(text, bold));
            return shape;
        });
    }

    @Override
    public int width(String text, boolean bold) { return find(text, bold).width; }

    @Override
    public boolean shape(String text, boolean bold, Glyphs out) {
        Shape shape = find(text, bold);
        if (!shape.drawn) {
            shape.drawn = true;
            Minecraft.getInstance().font.prepareText(component(text, bold).getVisualOrderText(), 0, 0, -1, false, false, 0).visit(new Font.GlyphVisitor() {
                @Override
                public void acceptGlyph(TextRenderable.Styled glyph) {
                    int page = find(glyph);
                    shape.whole &= page >= 0;
                    if (page >= 0) glyph.render(new Matrix4f(), new Recorder(shape.glyphs, page, Gpu.gray(glyph), glyph.textureView().getWidth(0), glyph.textureView().getHeight(0)), 0, true);
                }
            });
        }
        if (shape.whole) for (Glyph g : shape.glyphs) out.glyph(g.x0, g.y0, g.x1, g.y1, g.u0, g.v0, g.u1, g.v1, g.page, g.gray);
        return shape.whole;
    }

    private static final class Recorder implements VertexConsumer {
        private final List<Glyph> out;
        private final int page, w, h;
        private final boolean gray;
        private final float[] v = new float[16];
        private int n = -1;

        Recorder(List<Glyph> out, int page, boolean gray, int w, int h) {
            this.out = out;
            this.page = page;
            this.gray = gray;
            this.w = w;
            this.h = h;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            n = (n + 1) % 4;
            v[n * 4] = x;
            v[n * 4 + 1] = y;
            return this;
        }

        @Override
        public VertexConsumer setUv(float x, float y) {
            v[n * 4 + 2] = x * w;
            v[n * 4 + 3] = y * h;
            if (n == 3) out.add(new Glyph(v[0], v[1], v[8], v[9], Math.round(v[2]), Math.round(v[3]), Math.round(v[10]), Math.round(v[11]), page, gray));
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override
        public VertexConsumer setColor(int argb) { return this; }
        @Override
        public VertexConsumer setUv1(int x, int y) { return this; }
        @Override
        public VertexConsumer setUv2(int x, int y) { return this; }
        @Override
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
        @Override
        public VertexConsumer setLineWidth(float width) { return this; }
        public VertexConsumer setUv3(float x, float y) { return this; }
    }
}
