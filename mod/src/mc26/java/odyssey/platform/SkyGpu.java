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
import com.mojang.renderpearl.api.pipeline.BlendFunction;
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
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import odyssey.Brand;
import odyssey.level.Fall;
import odyssey.level.Peaks;
import odyssey.level.Show;
import org.joml.Vector4f;

public final class SkyGpu {
    public static final int GAS = 0, BODY = 1, SKY = 2, DIM = 3, LAY = 4, CLOUDS = 5, SPECKS = 6, FALL = 7, PASSES = 8;
    private static final int SMALL = 0, SIDE = 1, HALF = 2, HAZE = 3, DUST = 4, LIT = 5;
    private static final List<List<String>> INPUTS = List.of(List.of(), List.of("Peaks"), List.of("Gas", "Body"), List.of("Gas", "Body"), List.of("Gas"), List.of(), List.of(), List.of("Gas", "Body"));
    private static final GpuTextureView[] TARGETS = new GpuTextureView[6], NONE = {};
    private static final GpuBufferSlice[] BUFFERS = new GpuBufferSlice[5];
    private static final CompiledRenderPipeline[] MADE = new CompiledRenderPipeline[PASSES];
    private static CompletableFuture<CompiledRenderPipeline.Pending> coming;
    private static GpuTextureView shelf, peaks;
    private static int[] lit;

    private static final class Pipelines {
        static final RenderPipeline[] ALL = IntStream.range(0, PASSES).mapToObj(SkyGpu::pipeline).toArray(RenderPipeline[]::new);
    }

    private SkyGpu() {}

    private static RenderPipeline pipeline(int pass) {
        BindGroupLayout.Builder inputs = BindGroupLayout.builder();
        for (String block : blocks(pass)) inputs.withUniform(block, UniformType.UNIFORM_BUFFER);
        for (String input : INPUTS.get(pass)) inputs.withUniform(input, UniformType.COMBINED_IMAGE_SAMPLER);
        return RenderPipeline.builder().withLocation(id("sky/pass" + pass)).withVertexShader(id("ui")).withFragmentShader(id("sky")).withShaderDefine("MODERN").withShaderDefine("BLUR", 0).withShaderDefine("PASS", pass)
            .withBindGroupLayout(inputs.build()).withColorTargetState(pass == SKY || pass == LAY ? new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA) : ColorTargetState.DEFAULT).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    }

    private static List<String> blocks(int pass) { return pass < CLOUDS ? List.of("SkyNow", "SkyLook") : List.of("Fall"); }
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(Brand.ID, path); }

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

    public static void open(int width, int height, int step, int shrink) {
        close();
        TARGETS[SMALL] = target(width / shrink / step, height / shrink / step, GpuFormat.RGBA8_UNORM);
        TARGETS[SIDE] = target(Peaks.SIDE, Peaks.HIGHEST, GpuFormat.RGBA8_UNORM);
        if (shrink > 1) TARGETS[HALF] = target(width / shrink, height / shrink, GpuFormat.RGBA8_UNORM);
    }

    private static RenderTarget main() { return Minecraft.getInstance().gameRenderer.mainRenderTarget(); }

    private static GpuTextureView target(int width, int height, GpuFormat format) {
        GpuDevice device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC;
        return device.createTextureView(device.createTexture("Sky", usage, format, Math.max(1, width), Math.max(1, height), 1, 1));
    }

    public static void fall(ByteBuffer data, int[] area, int width, int height, int dot, int step) {
        if (area[2] <= 0 || area[3] <= 0) return;
        int hazeWide = width / step, hazeTall = height / step, dustWide = Math.ceilDiv(width, dot), dustTall = Math.ceilDiv(height, dot);
        if (TARGETS[HAZE] == null || TARGETS[HAZE].getWidth(0) != hazeWide || TARGETS[HAZE].getHeight(0) != hazeTall || TARGETS[LIT].getWidth(0) != width || TARGETS[LIT].getHeight(0) != height || TARGETS[DUST].getWidth(0) != dustWide || TARGETS[DUST].getHeight(0) != dustTall) {
            closeFall();
            TARGETS[HAZE] = target(hazeWide, hazeTall, GpuFormat.RGBA8_UNORM);
            TARGETS[DUST] = target(dustWide, dustTall, GpuFormat.RGBA8_UNORM);
            TARGETS[LIT] = target(width, height, GpuFormat.RGBA8_UNORM);
        }
        if (BUFFERS[4] == null) BUFFERS[4] = RenderSystem.getDevice().createBuffer(() -> "Fall", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Fall.SIZE).slice();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(BUFFERS[4], data);
        int[][] rooms = {within(area, height, step, hazeWide, hazeTall), within(area, height, dot, dustWide, dustTall), within(area, height, 1, width, height)};
        for (int i = 0; i < 3; i++) {
            Stopwatch.begin(CLOUDS + i);
            draw(CLOUDS + i, TARGETS[HAZE + i], 4, rooms[i]);
            Stopwatch.end();
        }
        lit = area;
    }

    public static GpuTextureView lit() { return lit == null ? null : TARGETS[LIT]; }
    public static int[] area() { return lit; }

    private static int[] within(int[] area, int height, int size, int wide, int tall) {
        int left = Math.max(0, area[0] / size - 1), low = Math.max(0, (height - area[1] - area[3]) / size - 1);
        return new int[] {left, low, Math.min(wide - left, area[2] / size + 3), Math.min(tall - low, area[3] / size + 3)};
    }

    public static void closeFall() {
        lit = null;
        for (int i = HAZE; i <= LIT; i++) TARGETS[i] = close(TARGETS[i]);
    }

    public static void write(boolean shelf, boolean look, ByteBuffer data) {
        int i = (shelf ? 2 : 0) + (look ? 1 : 0);
        if (BUFFERS[i] == null) BUFFERS[i] = RenderSystem.getDevice().createBuffer(() -> "Sky", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, look ? Show.LOOK : Show.NOW).slice();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(BUFFERS[i].slice(0, data.remaining()), data);
    }

    public static void pass(int kind) { draw(kind, kind == GAS ? TARGETS[SMALL] : kind == BODY ? TARGETS[SIDE] : kind == DIM ? TARGETS[HALF] : main().getColorTextureView(), 0, null); }

    public static void shelve() { draw(BODY, shelf(), 2, null); }

    private static void draw(int kind, GpuTextureView to, int buffers, int[] area) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky", RenderPassLayouts.COLOR_ONLY, to, NONE)) {
            pass.setPipeline(MADE[kind]);
            for (int i = 0; i < blocks(kind).size(); i++) pass.setUniform(blocks(kind).get(i), BUFFERS[buffers + i]);
            if (area != null) pass.enableScissor(area[0], area[1], area[2], area[3]);
            for (String input : INPUTS.get(kind)) pass.setUniform(input, input(input, kind), RenderSystem.getSamplerCache().getClampToEdge(input.equals("Gas") && kind != LAY ? FilterMode.LINEAR : FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
    }

    private static GpuTextureView input(String name, int kind) {
        return switch (name) {
            case "Peaks" -> peaks;
            case "Body" -> TARGETS[kind == FALL ? DUST : SIDE];
            default -> TARGETS[kind == LAY ? HALF : kind == FALL ? HAZE : SMALL];
        };
    }

    public static boolean peaked() { return peaks != null; }

    public static void peaks(ByteBuffer pixels) {
        peaks = close(peaks);
        peaks = target(Peaks.WIDE, Peaks.TALL, GpuFormat.RGBA8_UNORM);
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(peaks.texture(), pixels, 0, 0, 0, 0, Peaks.WIDE, Peaks.TALL);
    }

    public static GpuTextureView shelf() {
        if (shelf != null) return shelf;
        shelf = target(Show.SHELF_WIDTH, Show.SHELF_HEIGHT, GpuFormat.RGBA8_UNORM);
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(shelf.texture(), new Vector4f());
        return shelf;
    }

    public static void close() {
        for (int i = 0; i <= HALF; i++) TARGETS[i] = close(TARGETS[i]);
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
        closeFall();
        peaks = close(peaks);
        for (int i = 0; i < BUFFERS.length; i++) {
            if (BUFFERS[i] != null) BUFFERS[i].buffer().close();
            BUFFERS[i] = null;
        }
    }
}
