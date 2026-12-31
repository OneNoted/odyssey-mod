package odyssey.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import odyssey.Brand;
import odyssey.game.Sky;
import odyssey.level.Show;
import org.joml.Vector4f;

public final class SkyGpu {
    public static final int GAS = 0, BODY = 1, SKY = 2, SHARDS = 3, DIM = 4, LAY = 5, PASSES = 6, COPY = 6;
    private static final int WORLD = 0, CLOUDS = 1, SMALL = 2, SIDE = 3, HALF = 4;
    private static final List<List<String>> INPUTS = List.of(List.of(), List.of(), List.of("World", "Depth", "Gas", "BodyTex", "Clouds"), List.of(), List.of("Gas", "BodyTex"), List.of("World", "Depth", "Gas", "BodyTex", "Clouds"));
    private static final GpuTextureView[] TARGETS = new GpuTextureView[5], NONE = {};
    private static final GpuBufferSlice[] BUFFERS = new GpuBufferSlice[4];
    private static final CompiledRenderPipeline[] MADE = new CompiledRenderPipeline[PASSES];
    private static CompletableFuture<CompiledRenderPipeline.Pending> coming;
    private static GpuTextureView shelf;

    private static final class Pipelines {
        static final RenderPipeline[] ALL = IntStream.range(0, PASSES).mapToObj(SkyGpu::pipeline).toArray(RenderPipeline[]::new);
    }

    private SkyGpu() {}

    private static RenderPipeline pipeline(int pass) {
        BindGroupLayout.Builder inputs = BindGroupLayout.builder().withUniform("SkyNow", UniformType.UNIFORM_BUFFER).withUniform("SkyLook", UniformType.UNIFORM_BUFFER);
        for (String input : INPUTS.get(pass)) inputs.withUniform(input, UniformType.COMBINED_IMAGE_SAMPLER);
        return RenderPipeline.builder().withLocation(id("sky/pass" + pass)).withVertexShader(id("ui")).withFragmentShader(id("sky")).withShaderDefine("MODERN").withShaderDefine("BLUR", 0).withShaderDefine("PASS", pass)
            .withBindGroupLayout(inputs.build()).withColorTargetState(ColorTargetState.DEFAULT).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    }

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(Brand.ID, path); }

    public static void listen() {
        LevelRenderEvents.AFTER_RENDER_PASS.register(level -> drawn(level.levelState().cameraRenderState, false));
    }

    public static void drawn(CameraRenderState camera, boolean last) {
        if (Sky.playing() && Sky.last() == last) Sky.frame(camera.yRot, camera.xRot, 1 / camera.projectionMatrix.m11());
    }

    public static boolean compile(int pass) {
        if (coming == null) coming = CompletableFuture.supplyAsync(() -> RenderSystem.getPipelineBuilder().compilePipeline(Pipelines.ALL[pass], RenderPassLayouts.COLOR_ONLY.subpass(0), SOURCE), Util.backgroundExecutor());
        if (!coming.isDone()) return false;
        CompiledRenderPipeline made = coming.join().finishCompile();
        coming = null;
        if (made == null) throw new IllegalStateException("Pass " + pass + " did not compile");
        MADE[pass] = made;
        return true;
    }

    public static boolean aside() { return RenderSystem.getDevice().getDeviceInfo().backendName().toLowerCase(java.util.Locale.ROOT).contains("vulkan"); }
    public static boolean forget() { return false; }

    private static void drop() {
        coming = null;
        for (int i = 0; i < PASSES; i++) {
            if (MADE[i] != null) MADE[i].close();
            MADE[i] = null;
        }
    }

    private static final ShaderSource SOURCE = new ShaderSource() {
        @Override
        public String getShader(Identifier name, ShaderType type) {
            Identifier file = name.withPath("shaders/" + name.getPath() + (type == ShaderType.VERTEX ? ".vsh" : ".fsh"));
            try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
                return in.readAllAsString();
            } catch (IOException missing) {
                throw new UncheckedIOException(missing);
            }
        }

        @Override
        public CachedIncludeSource getInclude(Identifier name) { return null; }

        @Override
        public void close() {}
    };

    public static void open(Show show, int width, int height, int step, int shrink) {
        close();
        TARGETS[WORLD] = target(width, height, GpuFormat.RGBA8_UNORM);
        TARGETS[CLOUDS] = target(width, height, main().getDepthTexture().getFormat());
        TARGETS[SMALL] = target(width / shrink / step, height / shrink / step, GpuFormat.RGBA8_UNORM);
        TARGETS[SIDE] = target(show.sideWidth(), show.sideHeight(), GpuFormat.RGBA8_UNORM);
        if (shrink > 1) TARGETS[HALF] = target(width / shrink, height / shrink, GpuFormat.RGBA8_UNORM);
    }

    private static RenderTarget main() { return Minecraft.getInstance().gameRenderer.mainRenderTarget(); }

    private static GpuTextureView target(int width, int height, GpuFormat format) {
        GpuDevice device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC;
        return device.createTextureView(device.createTexture("Sky", usage, format, Math.max(1, width), Math.max(1, height), 1, 1));
    }

    public static void copy() {
        Minecraft game = Minecraft.getInstance();
        LevelRenderer level = game.levelRenderer;
        OptionsRenderState options = game.gameRenderer.gameRenderState().optionsRenderState;
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky clouds", RenderPassLayouts.COLOR_DEPTH, TARGETS[WORLD], Optional.of(new Vector4f()), TARGETS[CLOUDS], OptionalDouble.of(0))) {
            if (!Sky.last() && options.cloudStatus != CloudStatus.OFF && !options.improvedTransparency) level.cloudRenderer().render(options.cloudStatus, pass);
        }
        RenderTarget main = main();
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), TARGETS[WORLD].texture(), 0, 0, 0, 0, 0, main.width, main.height);
    }

    public static void write(boolean shelf, boolean look, ByteBuffer data) {
        int i = (shelf ? 2 : 0) + (look ? 1 : 0);
        if (BUFFERS[i] == null) BUFFERS[i] = RenderSystem.getDevice().createBuffer(() -> "Sky", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, look ? Show.LOOK : Show.NOW).slice();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(BUFFERS[i].slice(0, data.remaining()), data);
    }

    public static void pass(int kind) { draw(kind, kind == GAS ? TARGETS[SMALL] : kind == BODY || kind == SHARDS ? TARGETS[SIDE] : kind == DIM ? TARGETS[HALF] : main().getColorTextureView(), 0); }

    public static void shelve() { draw(BODY, shelf(), 2); }

    private static void draw(int kind, GpuTextureView to, int buffers) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky", RenderPassLayouts.COLOR_ONLY, to, NONE)) {
            pass.setPipeline(MADE[kind]);
            pass.setUniform("SkyNow", BUFFERS[buffers]);
            pass.setUniform("SkyLook", BUFFERS[buffers + 1]);
            for (String input : INPUTS.get(kind)) pass.setUniform(input, input(input, kind), RenderSystem.getSamplerCache().getClampToEdge(input.equals("Gas") && kind != LAY ? FilterMode.LINEAR : FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
    }

    private static GpuTextureView input(String name, int kind) {
        return switch (name) {
            case "World" -> TARGETS[WORLD];
            case "Depth" -> main().getDepthTextureView();
            case "Clouds" -> TARGETS[CLOUDS];
            case "BodyTex" -> TARGETS[SIDE];
            default -> TARGETS[kind == LAY ? HALF : SMALL];
        };
    }

    public static GpuTextureView shelf() {
        if (shelf != null) return shelf;
        shelf = target(Show.SHELF_WIDTH, Show.SHELF_HEIGHT, GpuFormat.RGBA8_UNORM);
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(shelf.texture(), new Vector4f());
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
        drop();
        close();
        closeShelf();
        for (int i = 0; i < BUFFERS.length; i++) {
            if (BUFFERS[i] != null) BUFFERS[i].buffer().close();
            BUFFERS[i] = null;
        }
    }
}
