package odyssey.platform;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.map.Tiles;
import odyssey.ui.Chart;
import odyssey.ui.Quads;

public final class Gpu {
    public static final int SURFACES = 3, PASSES = 4, CLOUDS = 3;
    private static final RenderPipeline[] LAYERS = IntStream.range(0, SURFACES * Quads.LAYERS).mapToObj(i -> pipeline("layer" + i, -1)).toArray(RenderPipeline[]::new);
    private static final RenderPipeline[] BLUR = IntStream.range(0, PASSES).mapToObj(i -> pipeline("blur" + i, i)).toArray(RenderPipeline[]::new);
    private static final int[] COUNTS = new int[SURFACES * Quads.LAYERS];
    private static final boolean[] CHARTS = new boolean[SURFACES * Quads.LAYERS];
    private static GpuBufferSlice chart;
    private static GpuTextureView atlas;
    private static final GpuTextureView[] TARGETS = new GpuTextureView[3];
    private static final GpuBufferSlice[] FRAMES = new GpuBufferSlice[SURFACES], QUADS = new GpuBufferSlice[SURFACES];
    private static RenderPipeline current;
    private static int width, height;
    private static GpuTextureView faces;
    private static boolean draws;
    public static long sent;
    static GpuTextureView sheet;

    private Gpu() {}

    private static RenderPipeline pipeline(String name, int blur) {
        Identifier shader = Identifier.fromNamespaceAndPath(Brand.ID, "ui");
        RenderPipeline.Builder out = RenderPipeline.builder().withLocation(shader.withSuffix("/" + name)).withVertexShader(shader).withFragmentShader(shader)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withSampler("Sampler0");
        if (blur == CLOUDS) out.withUniform("UiFrame", UniformType.UNIFORM_BUFFER);
        if (blur >= 0) return out.withShaderDefine("BLUR", blur).withoutBlend().withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
        return out.withSampler("Sampler1").withSampler("Sampler2").withSampler("Sampler3").withSampler("Sampler4").withSampler("Sampler5").withUniform("UiFrame", UniformType.UNIFORM_BUFFER).withUniform("UiQuads", UniformType.TEXEL_BUFFER, TextureFormat.RGBA8)
            .withBlend(BlendFunction.TRANSLUCENT).withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS).build();
    }

    public static String missing() { return draws ? null : "draw call"; }

    public static boolean compile(int blur, int layer) { return RenderSystem.getDevice().precompilePipeline(layer < 0 ? BLUR[blur] : LAYERS[layer]).isValid(); }

    public static RenderPipeline next(RenderPipeline pipeline) { return current = pipeline; }

    public static int count(RenderPass pass) {
        draws = current != null;
        for (int i = 0; i < LAYERS.length; i++) {
            if (current != LAYERS[i]) continue;
            GpuBufferSlice frame = FRAMES[i / Quads.LAYERS], quads = CHARTS[i] ? chart : QUADS[i / Quads.LAYERS];
            if (frame == null || quads == null || TARGETS[1] == null) return 0;
            try {
                pass.bindTexture("Sampler4", faces == null ? TARGETS[1] : faces, sampler());
                pass.setUniform("UiFrame", frame);
                pass.setUniform("UiQuads", quads);
                pass.bindTexture("Sampler3", items(), sampler());
                pass.bindTexture("Sampler5", TARGETS[0], sampler());
                return COUNTS[i];
            } catch (RuntimeException refused) {
                Health.refused(refused);
                return 0;
            }
        }
        return -1;
    }

    static RenderPipeline pipeline(int layer) { return LAYERS[layer]; }

    public static Layer layer(int index, int first, int count, Object left, Object right, boolean charted) {
        COUNTS[index] = count;
        CHARTS[index] = charted;
        if (charted) prepare();
        GpuTextureView blur = TARGETS[1], a = left == null ? blur : (GpuTextureView) left, b = right == null ? blur : (GpuTextureView) right;
        GpuSampler sampler = sampler();
        return new Layer(index, first, new TextureSetup(a, b, charted ? atlas : blur, sampler, sampler, sampler), new ScreenRectangle(0, 0, width, height));
    }

    public static void faces(Object view) { faces = (GpuTextureView) view; }

    private static GpuTextureView items() { return sheet == null ? TARGETS[1] : sheet; }
    private static GpuSampler sampler() { return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR); }

    public static void resize(int w, int h) {
        if (w == width && h == height && TARGETS[0] != null) return;
        release();
        width = w;
        height = h;
        int small = Math.max(1, w * 135 / h);
        TARGETS[0] = target(Math.max(1, w / 4), Math.max(1, h / 4));
        TARGETS[1] = target(small, 135);
        TARGETS[2] = target(small, 135);
    }

    private static GpuTextureView target(int w, int h) {
        GpuDevice device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
        return device.createTextureView(device.createTexture("UI blur", usage, TextureFormat.RGBA8, w, h, 1, 1));
    }

    public static void pass(int kind, int from, int to) {
        GpuTextureView source = from < 0 ? Minecraft.getInstance().getMainRenderTarget().getColorTextureView() : TARGETS[from];
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "UI blur", TARGETS[to], OptionalInt.empty())) {
            pass.setPipeline(BLUR[kind]);
            pass.bindTexture("Sampler0", source, sampler());
            if (kind == CLOUDS) pass.setUniform("UiFrame", FRAMES[0]);
            pass.draw(0, 3);
        }
    }

    public static void frame(int surface, ByteBuffer data) {
        if (FRAMES[surface] == null) FRAMES[surface] = buffer("UI frame", GpuBuffer.USAGE_UNIFORM, 32);
        write(FRAMES[surface], data);
    }

    public static void quads(int surface, ByteBuffer data) {
        if (QUADS[surface] == null) QUADS[surface] = buffer("UI quads", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, Quads.MAX * Quads.BYTES);
        if (data.hasRemaining()) write(QUADS[surface].slice(0, data.remaining()), data);
    }

    public static void prepare() {
        if (chart == null) chart = buffer("UI chart", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, Chart.MAX * Quads.BYTES);
        if (atlas != null) return;
        GpuDevice device = RenderSystem.getDevice();
        atlas = device.createTextureView(device.createTexture("UI map", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, Tiles.WIDE, Tiles.TALL, 1, 1));
    }

    public static void chart(int from, ByteBuffer data) { write(chart.slice(from, data.remaining()), data); }

    public static void tile(ByteBuffer pixels, int x, int y, int side) {
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(atlas.texture(), pixels, NativeImage.Format.RGBA, 0, 0, x, y, side, side);
    }

    public static void rest() {
        if (chart != null) chart.buffer().close();
        if (atlas != null) {
            atlas.close();
            atlas.texture().close();
        }
        chart = null;
        atlas = null;
    }

    private static GpuBufferSlice buffer(String label, int usage, long size) {
        return RenderSystem.getDevice().createBuffer(() -> label, usage | GpuBuffer.USAGE_COPY_DST, size).slice();
    }

    private static void write(GpuBufferSlice target, ByteBuffer data) {
        sent += data.remaining();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target, data);
    }

    public static void prove(ByteBuffer settled, ByteBuffer corners, Layer layer, IntConsumer pixels) {
        GpuDevice device = RenderSystem.getDevice();
        CommandEncoder encoder = device.createCommandEncoder();
        GpuTexture texture = TARGETS[2].texture();
        int w = texture.getWidth(0), h = texture.getHeight(0);
        GpuBuffer frames = device.createBuffer(() -> "UI proof", GpuBuffer.USAGE_UNIFORM, settled), vertices = device.createBuffer(() -> "UI proof", GpuBuffer.USAGE_VERTEX, corners);
        GpuBuffer copy = device.createBuffer(() -> "UI proof", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, (long) w * h * 4);
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer index = indices.getBuffer(6);
        encoder.clearColorTexture(texture, 0);
        try (RenderPass pass = encoder.createRenderPass(() -> "UI proof", TARGETS[2], OptionalInt.empty())) {
            pass.setPipeline(LAYERS[0]);
            pass.bindTexture("Sampler0", layer.textureSetup().texure0(), sampler());
            pass.bindTexture("Sampler1", layer.textureSetup().texure1(), sampler());
            pass.bindTexture("Sampler2", layer.textureSetup().texure2(), sampler());
            pass.bindTexture("Sampler4", faces == null ? TARGETS[1] : faces, sampler());
            pass.bindTexture("Sampler3", items(), sampler());
            pass.bindTexture("Sampler5", TARGETS[0], sampler());
            pass.setUniform("UiFrame", frames);
            pass.setUniform("UiQuads", QUADS[0]);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(index, indices.type());
            pass.drawIndexed(0, 0, 6, COUNTS[0]);
        }
        encoder.copyTextureToBuffer(texture, copy, 0, () -> {
            int seen = 0;
            try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(copy, true, false)) {
                for (int i = 0; i < w * h && seen == 0; i++) seen = view.data().get(i * 4 + 3);
            }
            for (GpuBuffer done : new GpuBuffer[] {frames, vertices, copy}) done.close();
            pixels.accept(seen);
        }, 0);
    }

    public static boolean known(TextRenderable glyph) { return glyph.guiPipeline() == RenderPipelines.GUI_TEXT || gray(glyph); }
    public static boolean gray(TextRenderable glyph) { return glyph.guiPipeline() == RenderPipelines.GUI_TEXT_INTENSITY; }
    public static boolean closed(Object page) { return ((GpuTextureView) page).isClosed(); }

    public static void close() {
        for (GpuBufferSlice[] all : new GpuBufferSlice[][] {FRAMES, QUADS}) for (int i = 0; i < SURFACES; i++) {
            if (all[i] != null) all[i].buffer().close();
            all[i] = null;
        }
        rest();
        release();
    }

    private static void release() {
        for (int i = 0; i < TARGETS.length; i++) {
            if (TARGETS[i] == null) continue;
            TARGETS[i].close();
            TARGETS[i].texture().close();
            TARGETS[i] = null;
        }
    }
}
