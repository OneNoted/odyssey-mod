package odyssey.platform;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import odyssey.Brand;
import odyssey.game.Sky;
import odyssey.level.Show;

public final class SkyGpu {
    public static final int GAS = 0, BODY = 1, SKY = 2, SHARDS = 3, DIM = 4, LAY = 5, PASSES = 6, COPY = 6;
    private static final int WORLD = 0, DEPTH = 1, SMALL = 2, SIDE = 3, HALF = 4;
    private static final List<List<String>> INPUTS = List.of(List.of(), List.of(), List.of("World", "Depth", "Gas", "BodyTex"), List.of(), List.of("Gas", "BodyTex"), List.of("World", "Depth", "Gas", "BodyTex"));
    private static final GpuTextureView[] TARGETS = new GpuTextureView[5];
    private static final GpuBufferSlice[] BUFFERS = new GpuBufferSlice[4];
    private static GpuTextureView shelf;

    private static final class Pipelines {
        static final RenderPipeline[] ALL = IntStream.range(0, PASSES).mapToObj(SkyGpu::pipeline).toArray(RenderPipeline[]::new);
    }

    private SkyGpu() {}

    private static RenderPipeline pipeline(int pass) {
        RenderPipeline.Builder out = RenderPipeline.builder().withLocation(id("sky/pass" + pass)).withVertexShader(id("ui")).withFragmentShader(id("sky")).withShaderDefine("BLUR", 0).withShaderDefine("PASS", pass)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withoutBlend().withUniform("SkyNow", UniformType.UNIFORM_BUFFER).withUniform("SkyLook", UniformType.UNIFORM_BUFFER);
        for (String input : INPUTS.get(pass)) out.withSampler(input);
        return out.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES).build();
    }

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(Brand.ID, path); }

    public static void listen() {
        WorldRenderEvents.END_MAIN.register(level -> {
            if (Sky.playing() && TARGETS[DEPTH] != null) copy(main().getDepthTexture(), DEPTH);
        });
    }

    public static boolean compile(int pass) {
        if (RenderSystem.getDevice().precompilePipeline(Pipelines.ALL[pass]).isValid()) return true;
        throw new IllegalStateException("Pass " + pass + " did not compile");
    }

    public static boolean aside() { return false; }
    public static boolean forget() { return true; }

    public static void open(Show show, int width, int height, int step, int shrink) {
        close();
        TARGETS[WORLD] = target(width, height, TextureFormat.RGBA8);
        TARGETS[DEPTH] = target(width, height, TextureFormat.DEPTH32);
        TARGETS[SMALL] = target(width / shrink / step, height / shrink / step, TextureFormat.RGBA8);
        TARGETS[SIDE] = target(show.sideWidth(), show.sideHeight(), TextureFormat.RGBA8);
        if (shrink > 1) TARGETS[HALF] = target(width / shrink, height / shrink, TextureFormat.RGBA8);
    }

    private static RenderTarget main() { return Minecraft.getInstance().getMainRenderTarget(); }

    private static GpuTextureView target(int width, int height, TextureFormat format) {
        GpuDevice device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC;
        return device.createTextureView(device.createTexture("Sky", usage, format, Math.max(1, width), Math.max(1, height), 1, 1));
    }

    public static void copy() { copy(main().getColorTexture(), WORLD); }

    private static void copy(GpuTexture from, int to) {
        GpuTexture target = TARGETS[to].texture();
        if (from.getWidth(0) == target.getWidth(0) && from.getHeight(0) == target.getHeight(0)) RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from, target, 0, 0, 0, 0, 0, target.getWidth(0), target.getHeight(0));
    }

    public static void write(boolean shelf, boolean look, ByteBuffer data) {
        int i = (shelf ? 2 : 0) + (look ? 1 : 0);
        if (BUFFERS[i] == null) BUFFERS[i] = RenderSystem.getDevice().createBuffer(() -> "Sky", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, look ? Show.LOOK : Show.NOW).slice();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(BUFFERS[i].slice(0, data.remaining()), data);
    }

    public static void pass(int kind) { draw(kind, kind == GAS ? TARGETS[SMALL] : kind == BODY || kind == SHARDS ? TARGETS[SIDE] : kind == DIM ? TARGETS[HALF] : main().getColorTextureView(), 0); }

    public static void shelve() { draw(BODY, shelf(), 2); }

    private static void draw(int kind, GpuTextureView to, int buffers) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky", to, OptionalInt.empty())) {
            pass.setPipeline(Pipelines.ALL[kind]);
            pass.setUniform("SkyNow", BUFFERS[buffers]);
            pass.setUniform("SkyLook", BUFFERS[buffers + 1]);
            for (String input : INPUTS.get(kind)) pass.bindTexture(input, input(input, kind), RenderSystem.getSamplerCache().getClampToEdge(input.equals("Gas") && kind != LAY ? FilterMode.LINEAR : FilterMode.NEAREST));
            pass.draw(0, 3);
        }
    }

    private static GpuTextureView input(String name, int kind) {
        return switch (name) {
            case "World" -> TARGETS[WORLD];
            case "Depth" -> TARGETS[DEPTH];
            case "BodyTex" -> TARGETS[SIDE];
            default -> TARGETS[kind == LAY ? HALF : SMALL];
        };
    }

    public static GpuTextureView shelf() {
        if (shelf != null) return shelf;
        shelf = target(Show.SHELF_WIDTH, Show.SHELF_HEIGHT, TextureFormat.RGBA8);
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(shelf.texture(), 0);
        return shelf;
    }

    public static void close() {
        for (int i = 0; i < TARGETS.length; i++) TARGETS[i] = close(TARGETS[i]);
    }

    public static void closeShelf() { shelf = close(shelf); }

    private static GpuTextureView close(GpuTextureView view) {
        if (view == null) return null;
        view.close();
        view.texture().close();
        return null;
    }

    public static void quit() {
        close();
        closeShelf();
        for (int i = 0; i < BUFFERS.length; i++) {
            if (BUFFERS[i] != null) BUFFERS[i].buffer().close();
            BUFFERS[i] = null;
        }
    }
}
