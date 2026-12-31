package odyssey.platform;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector4f;

public final class Sheet {
    public static final int BATCH = 8;
    private static final int BRIGHT = 15728880;
    private final int across, cell;
    private final GpuTexture sheet, strip, depth;
    private final GpuTextureView view, stripView, depthView;
    private final SubmitNodeStorage nodes = new SubmitNodeStorage();
    private final PoseStack pose = new PoseStack();
    private final Projection flat = new Projection();
    private final ProjectionMatrixBuffer matrix = new ProjectionMatrixBuffer("sheet");

    public Sheet(int across, int cell) {
        this.across = across;
        this.cell = cell;
        GpuDevice device = RenderSystem.getDevice();
        int drawn = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
        sheet = device.createTexture("UI sheet", drawn | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, across * cell, across * cell, 1, 1);
        strip = device.createTexture("UI strip", drawn, GpuFormat.RGBA8_UNORM, 2 * BATCH * cell, cell, 1, 1);
        depth = device.createTexture("UI strip depth", drawn, GpuFormat.D32_FLOAT, 2 * BATCH * cell, cell, 1, 1);
        view = device.createTextureView(sheet);
        stripView = device.createTextureView(strip);
        depthView = device.createTextureView(depth);
        Gpu.sheet = view;
    }

    public void draw(ItemStackRenderState[] items, int[] cells, int count) {
        boolean clear = true;
        for (boolean block : new boolean[] {false, true}) {
            int drawn = 0;
            for (int i = 0; i < count; i++) {
                if (items[i].usesBlockLight() != block) continue;
                drawn++;
                pose.pushPose();
                pose.translate((2 * i + 1) * cell, cell / 2f, 0);
                pose.scale(cell, -cell, cell);
                items[i].submit(pose, nodes, BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                pose.popPose();
            }
            if (drawn == 0) continue;
            pass(block, clear);
            clear = false;
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        for (int i = 0; i < count; i++) encoder.copyTextureToTexture(strip, sheet, 0, cells[i] % across * cell, cells[i] / across * cell, 2 * i * cell + cell / 2, 0, cell, cell);
    }

    private void pass(boolean block, boolean clear) {
        Minecraft mc = Minecraft.getInstance();
        flat.setupOrtho(-1000, 1000, 2 * BATCH * cell, cell, true);
        RenderSystem.setProjectionMatrix(matrix.getBuffer(flat), ProjectionType.ORTHOGRAPHIC);
        mc.gameRenderer.lighting().setupFor(block ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
        try (FeatureRenderDispatcher.PreparedFrame frame = mc.gameRenderer.featureRenderDispatcher().prepareFrame(nodes);
             RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "UI strip", RenderPassLayouts.COLOR_DEPTH, stripView,
                 clear ? Optional.of(new Vector4f(0)) : Optional.empty(), depthView, clear ? OptionalDouble.of(0) : OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            FeatureRenderDispatcher.renderAllFeatures(pass, frame);
        }
    }

    public void close() {
        if (Gpu.sheet == view) Gpu.sheet = null;
        for (GpuTextureView one : new GpuTextureView[] {view, stripView, depthView}) one.close();
        for (GpuTexture one : new GpuTexture[] {sheet, strip, depth}) one.close();
        matrix.close();
    }
}
