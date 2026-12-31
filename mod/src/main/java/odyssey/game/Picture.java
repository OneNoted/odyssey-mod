package odyssey.game;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import odyssey.platform.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class Picture extends TrackingItemStackRenderState {
    private final List<LayerRenderState> layers = new ArrayList<>(1);
    private final List<Pose> poses;
    private final Vector3f middle = new Vector3f();
    private final Quaternionf turn = new Quaternionf();
    private final boolean large;
    private final float size;
    private AABB frame;

    Picture(ItemStack stack, boolean large) {
        this.large = large;
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(this, stack, ItemDisplayContext.GUI, mc.level, null, 0);
        poses = layers.stream().map(Pose::new).toList();
        AABB box = super.getModelBoundingBox();
        size = isEmpty() ? 1 : (float) Math.max(box.getXsize(), box.getYsize());
        if (!isEmpty()) middle.set((box.minX + box.maxX) / 2, (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2);
        if (large || size <= 1.01f) return;
        appendModelIdentityElement("fits its cell");
        for (Pose pose : poses) pose.set(1 / size, turn, middle);
    }

    @Override
    public LayerRenderState newLayer() {
        LayerRenderState layer = super.newLayer();
        layers.add(layer);
        return layer;
    }

    boolean sane() { return !isEmpty() && size < 2.5f; }

    void stand(int w, int h, float dots, float yaw, float pitch) {
        if (frame == null || frame.getXsize() * 16 != w || frame.getYsize() * 16 != h) frame = new AABB(-w / 32.0, -h / 32.0, -1, w / 32.0, h / 32.0, 1);
        turn.rotationX(pitch).rotateY(yaw);
        for (Pose pose : poses) pose.set(dots / 16 / size, turn, middle);
    }

    @Override
    public AABB getModelBoundingBox() { return frame == null ? super.getModelBoundingBox() : frame; }

    @Override
    public boolean isOversizedInGui() { return large; }

    @Override
    public boolean isAnimated() { return large || super.isAnimated(); }

    @Override
    public boolean usesBlockLight() { return !large && super.usesBlockLight(); }

    @Override
    public Object getModelIdentity() { return large ? Picture.class : super.getModelIdentity(); }
}
