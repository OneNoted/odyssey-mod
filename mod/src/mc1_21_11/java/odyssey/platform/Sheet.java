package odyssey.platform;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CachedOrthoProjectionMatrixBuffer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

public final class Sheet {
    public static final int BATCH = 8;
    private static final int BRIGHT = 15728880;
    private final int across, cell, side;
    private final GpuTexture sheet, depth;
    private final GpuTextureView view, depthView;
    private final PoseStack pose = new PoseStack();
    private final CachedOrthoProjectionMatrixBuffer matrix = new CachedOrthoProjectionMatrixBuffer("sheet", -1000, 1000, true);

    public Sheet(int across, int cell) {
        this.across = across;
        this.cell = cell;
        side = across * cell;
        GpuDevice device = RenderSystem.getDevice();
        int drawn = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST;
        sheet = device.createTexture("UI sheet", drawn | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, side, side, 1, 1);
        depth = device.createTexture("UI sheet depth", drawn, TextureFormat.DEPTH32, side, side, 1, 1);
        view = device.createTextureView(sheet);
        depthView = device.createTextureView(depth);
        Gpu.sheet = view;
    }

    public void draw(ItemStackRenderState[] items, int[] cells, int count) {
        GpuTextureView color = RenderSystem.outputColorTextureOverride, deep = RenderSystem.outputDepthTextureOverride;
        RenderSystem.outputColorTextureOverride = view;
        RenderSystem.outputDepthTextureOverride = depthView;
        RenderSystem.setProjectionMatrix(matrix.getBuffer(side, side), ProjectionType.ORTHOGRAPHIC);
        try {
            for (int i = 0; i < count; i++) one(items[i], cells[i] % across * cell, cells[i] / across * cell);
        } finally {
            RenderSystem.disableScissorForRenderTypeDraws();
            RenderSystem.outputColorTextureOverride = color;
            RenderSystem.outputDepthTextureOverride = deep;
        }
    }

    private void one(ItemStackRenderState item, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(sheet, 0, depth, 1, x, y, cell, cell);
        mc.gameRenderer.getLighting().setupFor(item.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
        RenderSystem.enableScissorForRenderTypeDraws(x, y, cell, cell);
        pose.pushPose();
        pose.translate(x + cell / 2f, side - y - cell / 2f, 0);
        pose.scale(cell, -cell, cell);
        item.submit(pose, mc.gameRenderer.getSubmitNodeStorage(), BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        mc.gameRenderer.getFeatureRenderDispatcher().renderAllFeatures();
        mc.renderBuffers().bufferSource().endBatch();
        pose.popPose();
    }

    public void close() {
        if (Gpu.sheet == view) Gpu.sheet = null;
        view.close();
        depthView.close();
        sheet.close();
        depth.close();
        matrix.close();
    }
}
