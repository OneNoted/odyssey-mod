package odyssey.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.game.Health;
import odyssey.map.Tiles;
import odyssey.ui.Chart;
import odyssey.ui.Quads;
import org.joml.Vector4f;

public final class Gpu {
    public static final int SURFACES = 3, PASSES = 4, CLOUDS = 3;
    private static final GuiPipeline[] LAYERS = IntStream.range(0, SURFACES * Quads.LAYERS).mapToObj(i -> GuiPipeline.of(() -> pipeline("layer" + i, -1))).toArray(GuiPipeline[]::new);
    private static final RenderPipeline[] BLUR = IntStream.range(0, PASSES).mapToObj(i -> pipeline("blur" + i, i)).toArray(RenderPipeline[]::new);
    private static final int[] COUNTS = new int[SURFACES * Quads.LAYERS];
    private static final boolean[] CHARTS = new boolean[SURFACES * Quads.LAYERS];
    private static GpuBufferSlice chart;
    private static GpuTextureView atlas;
    private static final GpuTextureView[] TARGETS = new GpuTextureView[3], NONE = {};
    private static final GpuBufferSlice[] FRAMES = new GpuBufferSlice[SURFACES], QUADS = new GpuBufferSlice[SURFACES];
    private static int width, height;
    private static GpuTextureView faces;
    private static boolean draws, swaps;
    public static long sent;
    static GpuTextureView sheet;

    private Gpu() {}

    private static RenderPipeline pipeline(String name, int blur) {
        Identifier shader = Identifier.fromNamespaceAndPath(Brand.ID, "ui");
        BindGroupLayout.Builder inputs = BindGroupLayout.builder().withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER);
        RenderPipeline.Builder out = RenderPipeline.builder().withLocation(shader.withSuffix("/" + name)).withVertexShader(shader).withFragmentShader(shader).withShaderDefine("MODERN");
        if (blur == CLOUDS) inputs.withUniform("UiFrame", UniformType.UNIFORM_BUFFER);
        if (blur >= 0) return out.withShaderDefine("BLUR", blur).withBindGroupLayout(inputs.build()).withColorTargetState(ColorTargetState.DEFAULT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
        inputs.withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("Sampler5", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("UiFrame", UniformType.UNIFORM_BUFFER).withUniform("UiQuads", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT);
        return out.withBindGroupLayout(inputs.build()).withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.QUADS).withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).build();
    }

    public static String missing() { return !draws ? "draw call" : !swaps ? "shader cache" : null; }

    public static void swapped() {
        swaps = true;
        Health.recheck();
    }

    public static boolean compile(int blur, int layer) {
        RenderPipeline pipeline = layer < 0 ? BLUR[blur] : LAYERS[layer].pipeline();
        return RenderSystem.getCompiledPipelineNullable(pipeline, RenderPassLayouts.COLOR_ONLY.subpass(0)) != null;
    }

    public static int count(RenderPass pass, RenderPipeline pipeline) {
        draws = true;
        for (int i = 0; i < LAYERS.length; i++) {
            if (pipeline != LAYERS[i].pipeline()) continue;
            GpuBufferSlice frame = FRAMES[i / Quads.LAYERS], quads = CHARTS[i] ? chart : QUADS[i / Quads.LAYERS];
            if (frame == null || quads == null || TARGETS[1] == null) return 0;
            try {
                pass.setUniform("Sampler4", faces == null ? TARGETS[1] : faces, sampler());
                pass.setUniform("UiFrame", frame);
                pass.setUniform("UiQuads", quads);
                pass.setUniform("Sampler3", items(), sampler());
                pass.setUniform("Sampler5", TARGETS[0], sampler());
                return COUNTS[i];
            } catch (RuntimeException refused) {
                Health.refused(refused);
                return 0;
            }
        }
        return -1;
    }

    static GuiPipeline pipeline(int layer) { return LAYERS[layer]; }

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
        return device.createTextureView(device.createTexture("UI blur", usage, GpuFormat.RGBA8_UNORM, w, h, 1, 1));
    }

    public static void pass(int kind, int from, int to) {
        GpuTextureView source = from < 0 ? Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView() : TARGETS[from];
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "UI blur", RenderPassLayouts.COLOR_ONLY, TARGETS[to], NONE)) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(BLUR[kind], pass.activeSubpass()));
            pass.setUniform("Sampler0", source, sampler());
            if (kind == CLOUDS) pass.setUniform("UiFrame", FRAMES[0]);
            pass.draw(3, 1, 0, 0);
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
        atlas = device.createTextureView(device.createTexture("UI map", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, Tiles.WIDE, Tiles.TALL, 1, 1));
    }

    public static void chart(int from, ByteBuffer data) { write(chart.slice(from, data.remaining()), data); }

    public static void tile(ByteBuffer pixels, int x, int y, int side) {
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(atlas.texture(), pixels, 0, 0, x, y, side, side);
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
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer index = indices.getBuffer(6);
        encoder.clearColorTexture(texture, new Vector4f(0, 0, 0, 0));
        try (RenderPass pass = encoder.createRenderPass(() -> "UI proof", RenderPassLayouts.COLOR_ONLY, TARGETS[2], NONE)) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(LAYERS[0].pipeline(), pass.activeSubpass()));
            pass.setUniform("Sampler0", layer.textureSetup().texure0(), sampler());
            pass.setUniform("Sampler1", layer.textureSetup().texure1(), sampler());
            pass.setUniform("Sampler2", layer.textureSetup().texure2(), sampler());
            pass.setUniform("Sampler4", faces == null ? TARGETS[1] : faces, sampler());
            pass.setUniform("Sampler3", items(), sampler());
            pass.setUniform("Sampler5", TARGETS[0], sampler());
            pass.setUniform("UiFrame", frames);
            pass.setUniform("UiQuads", QUADS[0]);
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(index, indices.type());
            pass.drawIndexed(6, COUNTS[0], 0, 0, 0);
        }
        encoder.copyTextureToBuffer(texture, copy, 0, 0);
        RenderSystem.queueFencedTask(() -> {
            int seen = 0;
            try (GpuBufferSlice.MappedView view = copy.map(true, false)) {
                for (int i = 0; i < w * h && seen == 0; i++) seen = view.data().get(i * 4 + 3);
            }
            for (GpuBuffer done : new GpuBuffer[] {frames, vertices, copy}) done.close();
            pixels.accept(seen);
        });
    }

    public static boolean known(TextRenderable glyph) { return glyph.guiPipeline() == GuiPipeline.TEXT || gray(glyph); }
    public static boolean gray(TextRenderable glyph) { return glyph.guiPipeline() == GuiPipeline.TEXT_GRAYSCALE; }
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
