package odyssey.platform;

import net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import odyssey.platform.mixin.ItemLayerMixin;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class Pose {
    private static final float DEGREES = (float) (Math.PI / 180);
    private final LayerRenderState layer;
    private final ItemTransform rest;

    public Pose(LayerRenderState layer) {
        this.layer = layer;
        rest = (Object) layer instanceof ItemLayerMixin known ? known.odyssey$pose() : null;
    }

    public void set(float scale, Quaternionf turn, Vector3fc middle) {
        if (rest == null) return;
        Matrix3f m = new Quaternionf(turn).mul(new Quaternionf().rotationXYZ(rest.rotation().x() * DEGREES, rest.rotation().y() * DEGREES, rest.rotation().z() * DEGREES)).get(new Matrix3f());
        layer.setItemTransform(new ItemTransform(angles(m).div(DEGREES), new Vector3f(rest.translation()).sub(middle).rotate(turn).mul(scale), new Vector3f(rest.scale()).mul(scale)));
    }

    private static Vector3f angles(Matrix3f m) {
        float y = (float) Math.asin(Math.clamp(m.m20, -1, 1));
        if (Math.abs(m.m20) > .99999f) return new Vector3f((float) Math.atan2(m.m12, m.m11), y, 0);
        return new Vector3f((float) Math.atan2(-m.m21, m.m22), y, (float) Math.atan2(-m.m10, m.m00));
    }
}
